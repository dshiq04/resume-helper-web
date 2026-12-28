package com.jobtrack.system.config;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

/**
 * 数据库方言检测。
 *
 * <p>MySQL 的 ngram 全文解析器与 PostgreSQL 的 LIKE / pg_trgm 语法不同，
 * 业务查询据此选择分词全文检索或子串匹配。数据库产品只在首次调用时读取一次。</p>
 */
@Component
@RequiredArgsConstructor
public class DatabaseDialect {

    private final DataSource dataSource;

    private volatile Boolean mysql;

    public boolean isMySql() {
        Boolean cached = mysql;
        if (cached == null) {
            synchronized (this) {
                cached = mysql;
                if (cached == null) {
                    cached = detect();
                    mysql = cached;
                }
            }
        }
        return cached;
    }

    /**
     * 是否使用 MySQL ngram 全文检索：仅 MySQL / MariaDB 且关键字长度达到默认 2-gram 时启用，
     * 单字符关键字退化为 LIKE，避免 ngram 无法命中。
     */
    public boolean useFullText(String keyword) {
        return keyword != null && keyword.length() >= 2 && isMySql();
    }

    private boolean detect() {
        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            String normalized = product == null ? "" : product.toLowerCase(Locale.ROOT);
            return normalized.contains("mysql") || normalized.contains("mariadb");
        } catch (SQLException exception) {
            throw new IllegalStateException("无法识别数据库类型", exception);
        }
    }
}
