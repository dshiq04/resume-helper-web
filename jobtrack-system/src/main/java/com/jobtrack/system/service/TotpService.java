package com.jobtrack.system.service;

/**
 * TOTP（RFC 6238）核心能力：生成密钥、校验动态验证码、生成 otpauth 链接。
 *
 * <p>生成的密钥与验证码兼容 Google Authenticator、Microsoft Authenticator、
 * 1Password 等标准 TOTP 应用。二维码由前端 Ant Design QRCode 组件渲染。</p>
 */
public interface TotpService {

    /** 生成一个新的 Base32 密钥。 */
    String generateSecret();

    /**
     * 校验动态验证码。允许前后各一个时间窗口，吸收客户端时钟误差。
     *
     * @param secret Base32 明文密钥
     * @param code   用户输入的 6 位验证码
     */
    boolean verify(String secret, String code);

    /**
     * 校验动态验证码并返回命中的时间步（time-step）。
     * 未命中返回 -1；调用方可用时间步做一次性消费，防止同一验证码在有效期内重复登录。
     */
    long matchedTimeStep(String secret, String code);

    /** 生成标准 otpauth://totp/... 链接，供前端二维码与手动录入使用。 */
    String otpauthUrl(String issuer, String account, String secret);
}
