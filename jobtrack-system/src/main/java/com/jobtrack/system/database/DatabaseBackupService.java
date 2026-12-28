package com.jobtrack.system.database;

import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 数据库逻辑备份与恢复。
 *
 * <p>不依赖 mysqldump / pg_dump 外部命令，直接通过 JDBC 元数据导出为标准 SQL
 * INSERT 脚本，上传后按 JDBC 脚本执行器恢复。备份包含当前库全部业务表，
 * 排除 Flyway 版本表。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseBackupService {

    private static final long MAX_RESTORE_BYTES = 200L * 1024 * 1024;
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DataSource dataSource;

    public byte[] exportSql() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            String vendor = metaData.getDatabaseProductName().toLowerCase(Locale.ROOT);
            boolean mysql = vendor.contains("mysql") || vendor.contains("mariadb");
            String quote = metaData.getIdentifierQuoteString();
            if (quote == null || quote.isBlank()) {
                quote = mysql ? "`" : "\"";
            }
            List<String> tables = tables(connection, metaData, mysql);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            write(output, "-- 履途 ResumeTrail 数据库备份\n");
            write(output, "-- 生成时间: " + LocalDateTime.now().format(DATE_TIME) + "\n");
            write(output, "-- 数据库: " + vendor + "\n\n");
            if (mysql) {
                write(output, "SET NAMES utf8mb4;\n");
                write(output, "SET FOREIGN_KEY_CHECKS=0;\n");
                // 禁用反斜杠转义，路径等文本按字面量原样恢复。
                write(output, "SET sql_mode='NO_BACKSLASH_ESCAPES';\n\n");
            } else {
                write(output, "SET session_replication_role = replica;\n\n");
            }
            // 先清空旧数据，保证恢复结果与备份一致。
            for (int index = tables.size() - 1; index >= 0; index--) {
                write(output, "DELETE FROM " + identifier(tables.get(index), quote) + ";\n");
            }
            write(output, "\n");
            for (String table : tables) {
                dumpTable(connection, output, table, quote, mysql);
            }
            if (mysql) {
                write(output, "\nSET FOREIGN_KEY_CHECKS=1;\n");
            } else {
                write(output, "\nSET session_replication_role = DEFAULT;\n");
            }
            return output.toByteArray();
        } catch (Exception exception) {
            log.error("数据库备份失败", exception);
            throw BusinessException.internal(ErrorCodes.EXPORT_FAILED, "数据库备份失败");
        }
    }

    public int restore(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.FILE_REQUIRED, "请选择要恢复的 SQL 文件");
        }
        if (file.getSize() > MAX_RESTORE_BYTES) {
            throw BusinessException.badRequest(ErrorCodes.FILE_TOO_LARGE,
                    "恢复文件不能超过 200 MB");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (Exception exception) {
            log.error("读取上传的恢复文件失败", exception);
            throw BusinessException.badRequest(ErrorCodes.FILE_UNREADABLE, "无法读取上传文件");
        }
        String text = new String(content, StandardCharsets.UTF_8);
        if (!text.contains("INSERT INTO") && !text.contains("DELETE FROM")) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_FILE_TYPE,
                    "文件不是履途导出的 SQL 备份");
        }
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new EncodedResource(new ByteArrayResource(content), StandardCharsets.UTF_8));
            return text.split(";").length;
        } catch (Exception exception) {
            log.error("数据库恢复失败", exception);
            throw BusinessException.internal(ErrorCodes.UPDATE_FAILED,
                    "数据库恢复失败：" + rootMessage(exception));
        }
    }

    private List<String> tables(Connection connection, DatabaseMetaData metaData, boolean mysql)
            throws SQLException {
        List<String> tables = new ArrayList<>();
        String catalog = mysql ? connection.getCatalog() : null;
        String schema = mysql ? null
                : (connection.getSchema() == null || connection.getSchema().isBlank()
                        ? "public" : connection.getSchema());
        try (ResultSet resultSet = metaData.getTables(catalog, schema, "%",
                new String[]{"TABLE"})) {
            while (resultSet.next()) {
                String name = resultSet.getString("TABLE_NAME");
                String tableSchema = resultSet.getString("TABLE_SCHEM");
                if (name == null || name.equalsIgnoreCase("flyway_schema_history")) {
                    continue;
                }
                if (!mysql && tableSchema != null
                        && (tableSchema.equalsIgnoreCase("information_schema")
                        || tableSchema.equalsIgnoreCase("pg_catalog"))) {
                    continue;
                }
                if (name.startsWith("pg_") || name.startsWith("sql_")) {
                    continue;
                }
                tables.add(name);
            }
        }
        return tables;
    }

    private void dumpTable(Connection connection, ByteArrayOutputStream output, String table,
                           String quote, boolean mysql) throws SQLException {
        String tableName = identifier(table, quote);
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT * FROM " + tableName)) {
            ResultSetMetaData metaData = resultSet.getMetaData();
            int columnCount = metaData.getColumnCount();
            StringBuilder prefix = new StringBuilder("INSERT INTO ").append(tableName).append(" (");
            for (int index = 1; index <= columnCount; index++) {
                if (index > 1) {
                    prefix.append(", ");
                }
                prefix.append(identifier(metaData.getColumnLabel(index), quote));
            }
            prefix.append(") VALUES (");
            while (resultSet.next()) {
                StringBuilder line = new StringBuilder(prefix);
                for (int index = 1; index <= columnCount; index++) {
                    if (index > 1) {
                        line.append(", ");
                    }
                    line.append(literal(resultSet.getObject(index), mysql));
                }
                line.append(");\n");
                write(output, line.toString());
            }
        }
        write(output, "\n");
    }

    private String literal(Object value, boolean mysql) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof byte[] bytes) {
            String hex = toHex(bytes);
            return mysql ? "X'" + hex + "'" : "decode('" + hex + "', 'hex')";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return quote(timestamp.toLocalDateTime().format(DATE_TIME));
        }
        if (value instanceof LocalDateTime dateTime) {
            return quote(dateTime.format(DATE_TIME));
        }
        if (value instanceof java.sql.Date date) {
            return quote(date.toLocalDate().format(DateTimeFormatter.ISO_DATE));
        }
        if (value instanceof LocalDate date) {
            return quote(date.format(DateTimeFormatter.ISO_DATE));
        }
        if (value instanceof java.sql.Time time) {
            return quote(time.toLocalTime().format(DateTimeFormatter.ISO_TIME));
        }
        if (value instanceof LocalTime time) {
            return quote(time.format(DateTimeFormatter.ISO_TIME));
        }
        return quote(String.valueOf(value));
    }

    private String quote(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    private String identifier(String value, String quote) {
        String escaped = value.replace(quote, quote + quote);
        return quote + escaped + quote;
    }

    private String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    private void write(ByteArrayOutputStream output, String text) {
        output.writeBytes(text.getBytes(StandardCharsets.UTF_8));
    }

    private String rootMessage(Throwable exception) {
        Throwable current = exception;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null
                ? current.getClass().getSimpleName() : current.getMessage();
    }
}
