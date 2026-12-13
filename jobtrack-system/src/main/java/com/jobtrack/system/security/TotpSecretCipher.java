package com.jobtrack.system.security;

import com.jobtrack.system.config.AppProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * TOTP 密钥落库加密（AES-256-GCM），密钥由 app.storage.secret 派生。
 *
 * <p>保存格式为 Base64(12 字节 IV + 密文 + GCM Tag)。TOTP 密钥等价于密码，
 * 即使数据库泄漏也不能直接拿到可用于生成动态验证码的明文。</p>
 */
@Component
public class TotpSecretCipher {

    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public TotpSecretCipher(AppProperties properties) {
        try {
            // 与文件加密使用不同的派生前缀，避免同一主密钥直接复用。
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(("jobtrack-totp:" + properties.getStorage().getSecret())
                            .getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(digest, "AES");
        } catch (Exception exception) {
            throw new IllegalStateException("无法初始化二次验证密钥", exception);
        }
    }

    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] output = new byte[IV_LENGTH + encrypted.length];
            System.arraycopy(iv, 0, output, 0, IV_LENGTH);
            System.arraycopy(encrypted, 0, output, IV_LENGTH, encrypted.length);
            return Base64.getEncoder().encodeToString(output);
        } catch (Exception exception) {
            throw new IllegalStateException("二次验证密钥加密失败", exception);
        }
    }

    public String decrypt(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(payload);
            if (bytes.length <= IV_LENGTH) {
                throw new IllegalStateException("密文内容不完整");
            }
            byte[] iv = Arrays.copyOfRange(bytes, 0, IV_LENGTH);
            byte[] encrypted = Arrays.copyOfRange(bytes, IV_LENGTH, bytes.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("二次验证密钥解密失败", exception);
        }
    }
}
