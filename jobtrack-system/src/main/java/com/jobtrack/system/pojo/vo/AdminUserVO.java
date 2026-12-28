package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理端用户列表项：包含跨租户的基础信息、权限、在线状态与封禁信息。
 */
@Data
@Schema(description = "管理端用户列表项：跨租户展示一个账号的基础信息、权限、在线状态与封禁详情，"
        + "由用户列表、授权页用户列表以及改资料、改状态、重置密码、调整权限等管理接口的响应返回")
public class AdminUserVO {

    @Schema(description = "用户 ID（雪花算法字符串），管理端所有按用户维度的接口都以它作为路径参数",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "所属工作区（租户）ID，一个账号独占一个工作区",
            example = "1853216700000000001", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantId;

    @Schema(description = "登录用户名，全局唯一，3-32 位字母、数字、下划线、点和短横线；"
            + "已注销账号占用的用户名允许被重新注册", example = "li_wei",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "界面显示昵称，为空时服务端回退为用户名", example = "李伟",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "账号角色，服务端由权限列表推导：仅当拥有 ADMIN 权限时为 ADMIN，其余一律 USER；"
            + "细分的管理员控制台权限不改变角色", allowableValues = {"USER", "ADMIN"}, example = "USER",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String role;

    @Schema(description = "账号状态：NORMAL 正常 / CANCELLED 已注销 / BANNED 已封禁。"
            + "BANNED 由服务端按 sys_user_ban 中的有效封禁记录推导，库里只存前两种",
            allowableValues = {"NORMAL", "CANCELLED", "BANNED"}, example = "NORMAL",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String status;

    @Schema(description = "账号是否启用，取自 sys_user.enabled；为 false 时登录与授权码校验都会被拒绝",
            example = "true", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean enabled;

    @Schema(description = "是否已开启二次验证（TOTP）；管理员可关闭",
            example = "false", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean totpEnabled;

    @Schema(description = "所属工作区名称，取自 sys_tenant.name，查不到租户时为空字符串",
            example = "李伟 的工作区", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantName;

    @Schema(description = "头像访问地址，由服务端把存储 key 换算成可访问 URL；未设置头像时为 null",
            example = "/api/avatar/1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    @Schema(description = "已授予的权限编码列表，来自 sys_user_permission 关联表。内置：USER 普通用户 "
            + "/ ADMIN 管理员 / ADMIN_CONSOLE 管理员控制台 / ADMIN_USERS 用户管理 "
            + "/ ADMIN_ONLINE 在线用户 / ADMIN_OPERATIONS 用户操作记录 / ADMIN_PERMISSIONS 权限授权；"
            + "权限字典可扩展，实际取值可能超出该列表",
            allowableValues = {"USER", "ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS", "ADMIN_ONLINE",
                    "ADMIN_OPERATIONS", "ADMIN_PERMISSIONS"},
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> permissions;

    @Schema(description = "是否在线：服务端实时统计会话存储中的有效会话数，只要大于 0 即为 true；"
            + "Redis 退化为进程内存储时只能看到本实例的会话", example = "true",
            requiredMode = Schema.RequiredMode.REQUIRED, accessMode = Schema.AccessMode.READ_ONLY)
    private boolean online;

    @Schema(description = "有效会话数（按浏览器/设备计），0 表示当前不在线；与在线用户列表的口径一致",
            example = "2", requiredMode = Schema.RequiredMode.REQUIRED,
            accessMode = Schema.AccessMode.READ_ONLY)
    private int onlineSessions;

    @Schema(description = "封禁类型：PERMANENT 永久 / TEMPORARY 暂时；取自有效封禁记录，未被封禁时为 null",
            allowableValues = {"PERMANENT", "TEMPORARY"}, example = "TEMPORARY",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String banType;

    @Schema(description = "暂时封禁的解封时间，服务器时区的 ISO-8601；永久封禁或未封禁时为 null",
            example = "2027-01-15T00:00:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime banUntil;

    @Schema(description = "封禁生效时间，服务器时区的 ISO-8601；未封禁时为 null",
            example = "2026-12-01T09:30:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime bannedAt;

    @Schema(description = "封禁原因，管理员执行封禁时填写，最长 255 字符；未填写时为 null",
            example = "批量注册垃圾账号", accessMode = Schema.AccessMode.READ_ONLY)
    private String banReason;

    @Schema(description = "账号注册时间，由 MyBatis-Plus 插入时自动填充", example = "2026-03-18T21:05:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    @Schema(description = "账号资料最后修改时间，每次更新自动刷新", example = "2026-12-01T08:20:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;

    /** 最后一次操作时间（来自 user_operation_log）。 */
    @Schema(description = "最后一次写操作时间，服务端从 user_operation_log 聚合，服务器时区的 ISO-8601；"
            + "该用户没有任何操作记录时为 null", example = "2026-12-03T20:11:42",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime lastOperationAt;

    /** 最后一次成功登录时间。 */
    @Schema(description = "最后一次成功登录时间，取 LOGIN 类型操作记录的最新一条；从未登录过时为 null",
            example = "2026-12-03T09:02:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime lastLoginAt;
}
