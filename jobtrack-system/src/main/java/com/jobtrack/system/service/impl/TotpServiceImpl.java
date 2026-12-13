package com.jobtrack.system.service.impl;

import com.jobtrack.system.service.TotpService;
import com.warrenstrange.googleauth.GoogleAuthenticator;
import com.warrenstrange.googleauth.GoogleAuthenticatorConfig;
import com.warrenstrange.googleauth.GoogleAuthenticatorKey;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * GoogleAuth 实现的 TOTP 服务（SHA1 / 6 位 / 30 秒，Google Authenticator 默认参数）。
 */
@Service
public class TotpServiceImpl implements TotpService {

    private static final Pattern CODE_PATTERN = Pattern.compile("\\d{6}");
    private static final long TIME_STEP_MILLIS = 30_000L;

    private final GoogleAuthenticator authenticator;

    public TotpServiceImpl() {
        GoogleAuthenticatorConfig config = new GoogleAuthenticatorConfig
                .GoogleAuthenticatorConfigBuilder()
                .setCodeDigits(6)
                .setTimeStepSizeInMillis(TIME_STEP_MILLIS)
                // ±1 个时间窗口，兼顾客户端时钟误差与安全性。
                .setWindowSize(1)
                .build();
        this.authenticator = new GoogleAuthenticator(config);
    }

    @Override
    public String generateSecret() {
        GoogleAuthenticatorKey key = authenticator.createCredentials();
        return key.getKey();
    }

    @Override
    public boolean verify(String secret, String code) {
        return matchedTimeStep(secret, code) >= 0;
    }

    @Override
    public long matchedTimeStep(String secret, String code) {
        if (secret == null || secret.isBlank() || code == null) {
            return -1L;
        }
        String normalized = code.replaceAll("\\s", "");
        if (!CODE_PATTERN.matcher(normalized).matches()) {
            return -1L;
        }
        int submitted = Integer.parseInt(normalized);
        long currentStep = System.currentTimeMillis() / TIME_STEP_MILLIS;
        // 与 authorize 的 windowSize=1 保持一致：当前时间步前后各允许一个窗口。
        for (long step = currentStep - 1; step <= currentStep + 1; step++) {
            int expected = authenticator.getTotpPassword(secret, step * TIME_STEP_MILLIS);
            if (expected == submitted) {
                return step;
            }
        }
        return -1L;
    }

    @Override
    public String otpauthUrl(String issuer, String account, String secret) {
        String label = encode(issuer) + ":" + encode(account);
        return "otpauth://totp/" + label
                + "?secret=" + encode(secret)
                + "&issuer=" + encode(issuer)
                + "&algorithm=SHA1"
                + "&digits=6"
                + "&period=30";
    }

    private String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8)
                .replace("+", "%20");
    }
}
