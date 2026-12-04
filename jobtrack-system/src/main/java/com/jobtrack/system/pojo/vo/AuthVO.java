package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "登录态：登录或注册成功后一次性返回的 JWT、过期时间与账号信息，"
        + "对应 /api/auth/login 与 /api/auth/register")
public class AuthVO {

    @Schema(description = "签发的 JWT 访问令牌，后续请求放在 Authorization: Bearer 头中携带；"
            + "服务端同时以此建立服务端会话", example = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String token;

    @Schema(description = "令牌与会话的过期时间，服务器时区的 ISO-8601，等于签发时间加上配置的 JWT 有效小时数",
            example = "2026-12-11T14:30:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime expiresAt;

    @Schema(description = "本次登录账号的基础信息（角色、权限、封禁状态等），"
            + "前端据此恢复会话并判断管理员入口是否可见", accessMode = Schema.AccessMode.READ_ONLY)
    private UserVO user;
}
