package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Schema(description = "登录态：登录或注册成功后一次性返回的 JWT、过期时间与账号信息，"
        + "对应 /api/auth/login、/api/auth/login/totp 与 /api/auth/register。"
        + "账号开启二次验证时，第一步登录只返回 mfaRequired 与短期 mfaTicket，不签发 JWT。")
public class AuthVO {

    @Schema(description = "签发的 JWT 访问令牌，后续请求放在 Authorization: Bearer 头中携带；"
            + "服务端同时以此建立服务端会话。需要二次验证时该字段为 null",
            example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String token;

    @Schema(description = "令牌与会话的过期时间，服务器时区的 ISO-8601，等于签发时间加上配置的 JWT 有效小时数；"
            + "需要二次验证时为 null", example = "2026-12-11T14:30:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime expiresAt;

    @Schema(description = "本次登录账号的基础信息（角色、权限、封禁状态等），"
            + "前端据此恢复会话并判断管理员入口是否可见；需要二次验证时为 null",
            accessMode = Schema.AccessMode.READ_ONLY)
    private UserVO user;

    @Schema(description = "是否需要继续完成 TOTP 二次验证；true 时 token 为空，"
            + "前端应展示动态验证码输入框", example = "false")
    private Boolean mfaRequired;

    @Schema(description = "第二步验证票据：仅用于 POST /api/auth/login/totp，有效期 5 分钟且只能成功使用一次",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String mfaTicket;

    @Schema(description = "第二步验证票据的过期时间", example = "2026-12-07T10:05:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime mfaExpiresAt;

    public AuthVO(String token, LocalDateTime expiresAt, UserVO user) {
        this.token = token;
        this.expiresAt = expiresAt;
        this.user = user;
    }
}
