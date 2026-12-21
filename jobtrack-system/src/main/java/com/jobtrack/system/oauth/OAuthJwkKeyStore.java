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

    /** 加载已有 JWK 文件；不存在时生成 RSA 密钥并以 JWK JSON 格式落盘。 */
    public JWKSource<SecurityContext> loadOrCreate() {
        Path path = jwkFile();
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
            return new ImmutableJWKSet<>(new JWKSet(rsaKey));
        } catch (IOException | ParseException exception) {
            throw new IllegalStateException("无法加载或保存 OAuth 2.1 JWK 密钥文件: " + path, exception);
        }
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

    private Path jwkFile() {
        String configured = appProperties.getOauth().getJwkFile();
        if (StringUtils.hasText(configured)) {
            return Path.of(configured.trim()).toAbsolutePath().normalize();
        }
        return appProperties.dataPath().resolve("keys").resolve("oauth2-jwk.json");
    }
}
