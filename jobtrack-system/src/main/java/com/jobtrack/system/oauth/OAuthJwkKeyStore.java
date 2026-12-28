package com.jobtrack.system.oauth;

import com.jobtrack.system.config.AppProperties;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * OAuth 2.1 授权服务器 RSA 签名密钥持久化。
 *
 * <p>JWK（包含私钥）保存在真实密钥文件中，默认路径
 * {@code {data-dir}/keys/oauth2-jwk.json}，可通过
 * {@code app.oauth.jwk-file} 或环境变量 {@code OAUTH_JWK_FILE} 覆盖。
 * 服务重启时直接加载同一份密钥，已签发的访问令牌继续通过验签。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuthJwkKeyStore {

    private static final String KEY_ALGORITHM = "RSA";
    private static final int KEY_SIZE = 2048;

    private final AppProperties appProperties;

    private JWKSource<SecurityContext> primarySource;
    private JWKSource<SecurityContext> verificationSource;
    private JWKSet primaryJwkSet;

    /** 加载已有 JWK 文件；不存在时生成 RSA 密钥并以 JWK JSON 格式落盘。 */
    public synchronized JWKSource<SecurityContext> loadOrCreate() {
        if (primarySource != null) {
            return primarySource;
        }
        Path path = jwkFile();
        migrateLegacyKeyIfNecessary(path);
        try {
            RSAKey rsaKey;
            if (Files.exists(path)) {
                if (!Files.isRegularFile(path)) {
                    throw new IllegalStateException("OAuth 2.1 JWK 路径不是普通文件: " + path);
                }
                rsaKey = parseRsaKey(Files.readString(path, StandardCharsets.UTF_8), path);
                log.info("已加载 OAuth 2.1 JWK 签名密钥: {}", path);
            } else {
                rsaKey = generateRsaKey();
                // false 表示同时序列化私钥参数（d/p/q/dp/dq/qi），不能使用默认的公开 JWK 输出。
                persist(path, new JWKSet(rsaKey).toString(false));
                log.info("已生成 OAuth 2.1 JWK 签名密钥: {}", path);
            }
            primaryJwkSet = new JWKSet(rsaKey);
            primarySource = new ImmutableJWKSet<>(primaryJwkSet);
            return primarySource;
        } catch (IOException | ParseException exception) {
            throw new IllegalStateException("无法加载或保存 OAuth 2.1 JWK 密钥文件: " + path, exception);
        }
    }

    /**
     * 验签使用的密钥集合：主签名密钥 + 旧版本按进程工作目录生成的历史密钥。
     *
     * <p>历史版本把默认 {@code ./data} 解析到当前工作目录，从仓库根目录与模块目录启动时
     * 会各自生成一把密钥，切换启动方式后旧令牌就会验签失败。这里保留历史密钥用于验签，
     * 新令牌仍由主密钥签发，保证重启 / 切换启动目录后已签发的单点登录令牌继续有效。</p>
     */
    public synchronized JWKSource<SecurityContext> loadForVerification() {
        if (verificationSource != null) {
            return verificationSource;
        }
        loadOrCreate();
        List<JWK> keys = new ArrayList<>();
        Set<String> keyIds = new LinkedHashSet<>();
        for (JWK jwk : primaryJwkSet.getKeys()) {
            if (keyIds.add(jwk.getKeyID())) {
                keys.add(jwk);
            }
        }
        for (Path legacy : legacyJwkFiles()) {
            try {
                if (!Files.isRegularFile(legacy)) {
                    continue;
                }
                JWKSet legacySet = JWKSet.parse(Files.readString(legacy, StandardCharsets.UTF_8));
                for (JWK jwk : legacySet.getKeys()) {
                    if (!(jwk instanceof RSAKey rsaKey)
                            || rsaKey.getModulus() == null
                            || !StringUtils.hasText(rsaKey.getKeyID())) {
                        continue;
                    }
                    if (keyIds.add(rsaKey.getKeyID())) {
                        keys.add(rsaKey);
                        log.info("已加载历史 OAuth 2.1 JWK 验签密钥: {}", legacy);
                    }
                }
            } catch (Exception exception) {
                log.warn("忽略无法读取的历史 OAuth 2.1 JWK 密钥文件 {}: {}", legacy, exception.getMessage());
            }
        }
        verificationSource = new ImmutableJWKSet<>(new JWKSet(keys));
        return verificationSource;
    }

    private RSAKey parseRsaKey(String content, Path path) throws ParseException {
        if (!StringUtils.hasText(content)) {
            throw new IllegalStateException("OAuth 2.1 JWK 密钥文件为空: " + path);
        }
        JWKSet jwkSet = JWKSet.parse(content);
        for (JWK jwk : jwkSet.getKeys()) {
            if (jwk instanceof RSAKey rsaKey
                    && rsaKey.getPrivateExponent() != null
                    && rsaKey.getModulus() != null
                    && StringUtils.hasText(rsaKey.getKeyID())) {
                return rsaKey;
            }
        }
        throw new IllegalStateException(
                "OAuth 2.1 JWK 密钥文件不包含带私钥与 kid 的 RSA JWK: " + path);
    }

    private RSAKey generateRsaKey() {
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance(KEY_ALGORITHM);
            keyPairGenerator.initialize(KEY_SIZE, new SecureRandom());
            KeyPair keyPair = keyPairGenerator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey((RSAPrivateKey) keyPair.getPrivate())
                    .keyID(UUID.randomUUID().toString())
                    .build();
        } catch (Exception exception) {
            throw new IllegalStateException("生成 OAuth 2.1 RSA 密钥失败", exception);
        }
    }

    private void persist(Path path, String json) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, json, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE);
        restrictPermissions(temp);
        try {
            Files.move(temp, path,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        }
        restrictPermissions(path);
    }

    /** 密钥文件只允许当前用户读写；Windows 等不支持 POSIX 权限的平台上忽略。 */
    private void restrictPermissions(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // 非 POSIX 文件系统或权限不足时不影响启动。
        }
    }

    /** 旧版本按进程工作目录解析 ./data；升级到固定应用根目录后把旧密钥迁移到新位置。 */
    private void migrateLegacyKeyIfNecessary(Path target) {
        if (Files.exists(target) || !usingDefaultPath()) {
            return;
        }
        for (Path legacy : legacyJwkFiles()) {
            if (!Files.isRegularFile(legacy)) {
                continue;
            }
            try {
                String content = Files.readString(legacy, StandardCharsets.UTF_8);
                parseRsaKey(content, legacy);
                persist(target, content);
                log.info("已将历史 OAuth 2.1 JWK 签名密钥迁移到: {}", target);
                return;
            } catch (Exception exception) {
                log.warn("无法迁移历史 OAuth 2.1 JWK 密钥文件 {}: {}", legacy, exception.getMessage());
            }
        }
    }

    private List<Path> legacyJwkFiles() {
        if (!usingDefaultPath()) {
            return List.of();
        }
        Path primary = jwkFile();
        LinkedHashSet<Path> candidates = new LinkedHashSet<>();
        String rawDataDir = appProperties.getDataDir();
        if (StringUtils.hasText(rawDataDir)) {
            try {
                Path oldData = Path.of(rawDataDir.trim());
                if (!oldData.isAbsolute()) {
                    candidates.add(oldData.toAbsolutePath().normalize()
                            .resolve("keys").resolve("oauth2-jwk.json"));
                }
            } catch (Exception ignored) {
                // 非法配置路径不影响默认密钥加载。
            }
        }
        // 多模块仓库开发时，历史版本从仓库根目录启动会写到 {仓库根}/data/keys。
        Path home = appProperties.homePath();
        if (Files.isRegularFile(home.resolve("pom.xml")) && home.getParent() != null
                && Files.isRegularFile(home.getParent().resolve("pom.xml"))) {
            candidates.add(home.getParent().resolve("data").resolve("keys").resolve("oauth2-jwk.json"));
        }
        candidates.remove(primary);
        return new ArrayList<>(candidates);
    }

    private boolean usingDefaultPath() {
        return !StringUtils.hasText(appProperties.getOauth().getJwkFile());
    }

    private Path jwkFile() {
        String configured = appProperties.getOauth().getJwkFile();
        if (StringUtils.hasText(configured)) {
            return Path.of(configured.trim()).toAbsolutePath().normalize();
        }
        return appProperties.dataPath().resolve("keys").resolve("oauth2-jwk.json");
    }
}
