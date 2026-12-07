package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "本人在线状态：GET /api/auth/online 的返回，用于账号安全页展示会话存储方式与在线人数")
public class OnlineStatusVO {

    /** redis 或 memory。 */
    @Schema(description = "会话存储类型：redis 表示在线会话存在 Redis；memory 表示退化为进程内存储"
            + "（Redis 未启用或故障重试期间），此时其他实例看不到该会话",
            allowableValues = {"redis", "memory"}, example = "redis",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String mode;

    @Schema(description = "当前工作区的在线用户数，服务端按有效会话去重统计，"
            + "同一账号开多个浏览器只计一次", example = "3",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private long onlineUsers;

    @Schema(description = "本人是否在线；该接口必须携带有效登录态，因此服务端固定返回 true",
            example = "true", requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.READ_ONLY)
    private boolean online;
}
