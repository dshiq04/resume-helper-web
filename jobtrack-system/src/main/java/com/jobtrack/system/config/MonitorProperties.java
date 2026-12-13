package com.jobtrack.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 监控系统配置。
 *
 * <p>只有 {@code monitor.enabled=true} 时监控控制器才会注册，关闭时不会占用任何
 * 额外接口或后台任务。监控看板使用独立账号，与业务账号体系互不影响。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "monitor")
public class MonitorProperties {

    /** 是否启用监控系统；默认关闭。 */
    private boolean enabled = false;

    /** 监控看板初始账号。 */
    private String username = "admin";

    /** 监控看板初始密码。 */
    private String password = "123456";

    /** 监控登录令牌有效期。 */
    private Duration tokenTtl = Duration.ofHours(2);

    /** Spring Boot Admin 看板地址，主应用启动日志与 Client 注册共用。 */
    private String adminUrl = "http://localhost:18080/sba";

    /** 内嵌 SBA 看板的 context path。 */
    private String sbaPath = "/sba";

    /** 主应用注册到 SBA 时对外暴露的服务地址；留空由 SBA Client 自行推断。 */
    private String serviceUrl = "";
}
