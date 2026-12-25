package com.jobtrack.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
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
        return resolveRelativeToHome(dataDir);
    }

    /**
     * 应用根目录：开发时是模块目录（jobtrack-web），打包运行时是 jar 所在目录（容器内为 /app）。
     *
     * <p>相对路径（例如默认的 {@code ./data}）始终相对该目录解析，避免从仓库根目录、
     * 模块目录或 IDE 启动时工作目录不同而读写到不同的数据目录 / 密钥文件。</p>
     */
    public Path homePath() {
        return applicationHome();
    }

    private Path resolveRelativeToHome(String configured) {
        if (configured == null || configured.isBlank()) {
            return applicationHome();
        }
        Path path = Paths.get(configured.trim());
        if (path.isAbsolute()) {
            return path.normalize();
        }
        return applicationHome().resolve(path).normalize();
    }

    private static Path applicationHome() {
        Path location = codeSourceLocation("com.jobtrack.JobTrackApplication");
        if (location == null) {
            location = codeSourceLocation(AppProperties.class.getName());
        }
        if (location == null) {
            return Paths.get("").toAbsolutePath().normalize();
        }
        return normalizeHome(location);
    }

    private static Path codeSourceLocation(String className) {
        try {
            Class<?> source = Class.forName(className, false, AppProperties.class.getClassLoader());
            URL url = source.getProtectionDomain() == null || source.getProtectionDomain().getCodeSource() == null
                    ? null : source.getProtectionDomain().getCodeSource().getLocation();
            if (url == null) {
                return null;
            }
            URI uri = url.toURI();
            if ("file".equalsIgnoreCase(uri.getScheme())) {
                return Paths.get(uri);
            }
            // Spring Boot 可执行 jar 中类位置的 URL 形如 jar:nested:/app/jobtrack.jar/!BOOT-INF/classes/!/
            // 或 jar:file:/app/jobtrack.jar!/BOOT-INF/classes!/，需要提取其中的 jar 路径。
            String text = url.toString();
            int jarEnd = text.toLowerCase().indexOf(".jar");
            if (jarEnd < 0) {
                return null;
            }
            String pathText = text.substring(0, jarEnd + 4);
            int marker = pathText.lastIndexOf("nested:");
            if (marker >= 0) {
                pathText = pathText.substring(marker + "nested:".length());
            } else if (pathText.startsWith("jar:")) {
                pathText = pathText.substring("jar:".length());
            }
            if (pathText.startsWith("file:")) {
                pathText = pathText.substring("file:".length());
            }
            // Windows 下嵌套 jar URL 形如 /E:/...，去掉盘符前的多余斜杠。
            if (pathText.length() > 3 && pathText.charAt(0) == '/'
                    && Character.isLetter(pathText.charAt(1)) && pathText.charAt(2) == ':') {
                pathText = pathText.substring(1);
            }
            return Paths.get(pathText);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Path normalizeHome(Path location) {
        Path path = location.toAbsolutePath().normalize();
        if (Files.isRegularFile(path)) {
            Path parent = path.getParent();
            if (parent == null) {
                return path;
            }
            // java -jar jobtrack-web/target/jobtrack.jar：仍以 Maven 模块目录作为应用根目录。
            if ("target".equals(fileName(parent)) && parent.getParent() != null
                    && Files.isRegularFile(parent.getParent().resolve("pom.xml"))) {
                return parent.getParent();
            }
            return parent;
        }
        Path parent = path.getParent();
        // IDE / Maven 以 target/classes（或 target/test-classes）运行：回到 Maven 模块目录。
        if (parent != null && "target".equals(fileName(parent))
                && ("classes".equals(fileName(path)) || "test-classes".equals(fileName(path)))) {
            Path module = parent.getParent();
            if (module != null && Files.isRegularFile(module.resolve("pom.xml"))) {
                return module;
            }
        }
        return path;
    }

    private static String fileName(Path path) {
        Path name = path.getFileName();
        return name == null ? "" : name.toString();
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
        /** 织梦机（AIGC）独立公共客户端 ID；它的 JWT aud 与该值一致，与扩展分开。 */
        private String aigcClientId = "resumetrail-aigc";
        /** 织梦机客户端在授权确认页展示的名称。 */
        private String aigcClientName = "履途 ResumeTrail 织梦机";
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
        /** OAuth 2.1 刷新令牌有效期。 */
        private Duration refreshTokenTtl = Duration.ofDays(30);
        /** 是否复用 refresh_token；false 表示每次刷新轮换新令牌（OAuth 2.1 推荐）。 */
        private boolean reuseRefreshTokens = false;
        /** JWT 签名 JWK（含私钥）持久化文件；为空时使用 {data-dir}/keys/oauth2-jwk.json。 */
        private String jwkFile = "";
        /**
         * 可选的多个 OAuth 2.1 客户端/资源接入配置；留空时使用上面的默认客户端字段
         * （浏览器扩展）。配置后按列表注册，统一登录/授权页会根据 client_id 动态展示客户端信息。
         */
        private List<Client> clients = new ArrayList<>();

        @Data
        public static class Client {
            /** 公共客户端 ID。 */
            private String clientId;
            /** 授权确认页展示的应用名称。 */
            private String clientName;
            /** 允许的回调地址。 */
            private List<String> redirectUris = new ArrayList<>();
            /** 允许申请的数据范围 / 资源范围。 */
            private List<String> scopes = new ArrayList<>();
            /** 是否强制 PKCE（OAuth 2.1 公共客户端默认必须）。 */
            private boolean requireProofKey = true;
            /** 是否需要用户确认授权。 */
            private boolean requireAuthorizationConsent = true;
        }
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
