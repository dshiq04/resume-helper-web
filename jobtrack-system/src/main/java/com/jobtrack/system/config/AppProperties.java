package com.jobtrack.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * application-{profile}.yml 中 app 节点的绑定对象。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String dataDir = "./data";
    private String logDir = "./logs";
    /** 前端公开地址，用于启动日志中打印监控看板完整链接；留空时回退到 CORS 首个来源。 */
    private String frontendUrl = "";
    private boolean seedDemo = false;
    private Cors cors = new Cors();
    private Jwt jwt = new Jwt();
    private Storage storage = new Storage();
    private Admin admin = new Admin();
    private Rabbit rabbit = new Rabbit();
    private Cache cache = new Cache();
    private FormCrypto formCrypto = new FormCrypto();
    private OAuth oauth = new OAuth();

    public Path dataPath() {
        return Paths.get(dataDir).toAbsolutePath().normalize();
    }

    @Data
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("*"));
    }

    @Data
    public static class Jwt {
        private String secret = "jobtrack-local-dev-secret-change-me-0123456789abcdef";
        private int ttlHours = 72;
    }

    @Data
    public static class Storage {
        private String secret = "jobtrack-file-encryption-secret-change-me-0123456789";
        private int maxFileSizeMb = 50;
        /** s3 / local */
        private String type = "s3";
        private String endpoint = "http://127.0.0.1:9000";
        private String region = "us-east-1";
        private String bucket = "resume-helper";
        private String accessKey = "";
        private String secretKey = "";
        private boolean pathStyle = true;
        /** 自动为存储桶设置匿名只读策略，便于头像直接通过 URL 展示。 */
        private boolean publicRead = true;
        /** 对外访问根路径，例如 http://127.0.0.1:9000/resume-helper */
        private String publicBaseUrl = "http://127.0.0.1:9000/resume-helper";
    }

    @Data
    public static class Admin {
        private String username = "admin";
        private String password = "123456";
        private String displayName = "管理员";
        private String tenantName = "默认工作区";
    }

    @Data
    public static class Rabbit {
        private boolean enabled = true;
    }

    /** Redis 业务缓存配置。 */
    @Data
    public static class Cache {
        /** 缓存有效期，写操作仍会立即清理，TTL 仅作为兜底。 */
        private Duration ttl = Duration.ofHours(24);
    }

    /**
     * 登录 / 注册 / 修改密码等表单的传输加密配置。
     *
     * <p>前端使用 JSEncrypt 按 RSA 公钥分块加密表单 JSON，后端使用
     * Spring Security Crypto 的 RsaRawEncryptor 解密后再做参数校验。</p>
     */
    /**
     * OAuth 2.1 单点登录配置。
     *
     * <p>浏览器扩展作为公共客户端（Public Client），仅允许 Authorization Code + PKCE，
     * 不保存客户端密钥。默认 redirect_uri 与扩展 manifest 中的固定公钥（key）对应，
     * 也可以通过 app.oauth.redirect-uris 覆盖。</p>
     */
    @Data
    public static class OAuth {
        /** 浏览器扩展客户端 ID。 */
        private String clientId = "resumetrail-extension";
        /** 授权确认页展示的应用名称。 */
        private String clientName = "履途 ResumeTrail快速录入插件";
        /**
         * 允许的回调地址。默认值由扩展 manifest.key 推导出的固定扩展 ID 生成：
         * https://&lt;extension-id&gt;.chromiumapp.org/oauth2
         */
        private List<String> redirectUris = new ArrayList<>(List.of(
                "https://pgcghgncjnddbnelkgoocapapkcffocj.chromiumapp.org/oauth2"));
        /** 允许申请的数据范围（与左侧导航模块对应：仪表盘/投递台账/简历库/招聘会/投递分享/统计分析/回收站）。 */
        private List<String> scopes = new ArrayList<>(List.of(
                "dashboard", "applications", "resumes", "job_fairs",
                "shares", "statistics", "trash"));
        /** OAuth 流程使用的 React 前端地址；留空时回退 app.frontend-url，再回退请求来源。 */
        private String frontendUrl = "";
        /**
         * 开发 / 测试环境前端端口：留空时使用请求来源；配置后按当前请求主机名拼装前端地址，
         * 保证通过 localhost 或 127.0.0.1 访问时 OAuth 登录页与正常登录页处于同一来源，
         * 共享同一份 localStorage（jobtrack.token）。
         */
        private Integer frontendPort;
        /** 登录入口页面路径（React 路由）。 */
        private String loginPath = "/oauth/login";
        /** 授权确认页面路径（React 路由）。 */
        private String consentPath = "/oauth/consent";
        /** 授权码有效期。 */
        private Duration authorizationCodeTtl = Duration.ofMinutes(5);
        /** OAuth 2.1 访问令牌有效期（同时决定 Redis 中 OAuth 会话的失效时间）。 */
        private Duration accessTokenTtl = Duration.ofDays(7);
        /** JWT 签名 JWK（含私钥）持久化文件；为空时使用 {data-dir}/keys/oauth2-jwk.json。 */
        private String jwkFile = "";
    }

    @Data
    public static class FormCrypto {
        /** RSA 密钥长度，默认 2048 位。 */
        private int keySize = 2048;
        /** 可选的 PKCS#8 私钥 PEM 内容，配置后不再生成密钥文件。 */
        private String privateKey = "";
        /** 私钥文件路径；为空时使用 {data-dir}/keys/form-rsa-private.pem。 */
        private String keyFile = "";
    }
}
