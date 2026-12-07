package com.jobtrack.system.config;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 当前数据库连接信息（来自 application-{profile}.yml 中的 spring.datasource）。
 *
 * <p>只用于接口展示与连接测试，运行时不再写回配置文件；
 * 调整数据库请修改对应环境的 yml 后重启服务。</p>
 */
@Data
@Schema(description = "数据库连接信息：从 application-{profile}.yml 的 spring.datasource 解析出的只读视图，"
        + "供设置页「数据库连接」面板展示；运行期不可修改，更换数据库需改配置文件后重启")
public class DatabaseSettings {

    @Schema(description = "数据库类型，由 JDBC URL 前缀推断", allowableValues = {"mysql", "postgresql"},
            example = "mysql", accessMode = Schema.AccessMode.READ_ONLY)
    private String type = "mysql";

    @Schema(description = "主机地址，解析自 JDBC URL", example = "192.168.150.10",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String host = "127.0.0.1";

    @Schema(description = "端口，URL 中未带端口时按类型回落到默认值（mysql 3306 / postgresql 5432）",
            example = "3306", accessMode = Schema.AccessMode.READ_ONLY)
    private int port = 3306;

    @Schema(description = "数据库名", example = "jobtrack", accessMode = Schema.AccessMode.READ_ONLY)
    private String name = "jobtrack";

    @Schema(description = "连接用户名", example = "root", accessMode = Schema.AccessMode.READ_ONLY)
    private String username = "";

    @Schema(description = "连接密码：出于安全考虑不回传真实值，已配置时固定为 ******，未配置时为空串",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String password = "";

    @Schema(description = "JDBC URL 上除库名之外的连接参数原文",
            example = "useUnicode=true&characterEncoding=utf8&useSSL=false",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String params = "";

    @Schema(description = "HikariCP 最大连接数，取 spring.datasource.hikari.maximum-pool-size，默认 10",
            example = "10", accessMode = Schema.AccessMode.READ_ONLY)
    private int maxPoolSize = 10;

    /** 原始 JDBC URL。 */
    @Schema(description = "原始 JDBC URL", example = "jdbc:mysql://192.168.150.10:3306/jobtrack",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String url = "";

    @Schema(description = "JDBC 驱动类名", example = "com.mysql.cj.jdbc.Driver",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String driver = "";

    public DatabaseSettings copy() {
        DatabaseSettings copy = new DatabaseSettings();
        copy.setType(type);
        copy.setHost(host);
        copy.setPort(port);
        copy.setName(name);
        copy.setUsername(username);
        copy.setPassword(password);
        copy.setParams(params);
        copy.setMaxPoolSize(maxPoolSize);
        copy.setUrl(url);
        copy.setDriver(driver);
        return copy;
    }
}
