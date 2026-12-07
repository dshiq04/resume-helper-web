package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户账号信息：一个账号的基础资料、权限与封禁状态，"
        + "由登录、注册、查询当前用户以及管理端改资料、改状态、调整权限等接口返回")
public class UserVO {

    @Schema(description = "用户 ID（雪花算法字符串），授权、封禁、操作记录都靠它关联账号",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "所属工作区（租户）ID；本系统一个账号独占一个工作区，业务数据都挂在该租户下",
            example = "1853216700000000001", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantId;

    @Schema(description = "登录用户名，全局唯一，3-32 位字母、数字、下划线、点和短横线；"
            + "已注销账号占用的用户名允许被重新注册", example = "li_wei",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String username;

    @Schema(description = "界面显示昵称，取自 sys_user.display_name，为空时服务端回退为用户名",
            example = "李伟", accessMode = Schema.AccessMode.READ_ONLY)
    private String displayName;

    @Schema(description = "账号角色，由权限列表推导：仅当拥有 ADMIN 权限时为 ADMIN，其余一律 USER；"
            + "ADMIN_CONSOLE 等细分控制台权限不会改变角色",
            allowableValues = {"USER", "ADMIN"}, example = "USER",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String role;

    /** 账号状态：NORMAL 正常 / CANCELLED 已注销 / BANNED 已封禁（来自封禁记录）。 */
    @Schema(description = "账号状态：NORMAL 正常 / CANCELLED 已注销 / BANNED 已封禁。"
            + "其中 BANNED 是服务端按 sys_user_ban 中的有效封禁记录推导的，库里只存前两种",
            allowableValues = {"NORMAL", "CANCELLED", "BANNED"}, example = "NORMAL",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String status;

    @Schema(description = "所属工作区名称，取自 sys_tenant.name，服务端查不到租户时返回空字符串",
            example = "李伟 的工作区", accessMode = Schema.AccessMode.READ_ONLY)
    private String tenantName;

    @Schema(description = "头像访问地址：优先返回对象存储的公共 URL，S3 未启用或对象缺失时回退为 "
            + "/api/avatar/{userId}，未设置头像时为 null",
            example = "/api/avatar/1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    /** 用户拥有的权限编码，如 USER / ADMIN / ADMIN_CONSOLE。 */
    @Schema(description = "已授予的权限编码列表，服务端从 sys_user_permission 关联表查询，"
            + "并在登录时写入会话快照。内置权限：USER 普通用户 / ADMIN 管理员 "
            + "/ ADMIN_CONSOLE 管理员控制台 / ADMIN_USERS 用户管理 / ADMIN_ONLINE 在线用户 "
            + "/ ADMIN_OPERATIONS 用户操作记录 / ADMIN_PERMISSIONS 权限授权；权限字典可扩展，"
            + "实际取值可能超出该列表",
            allowableValues = {"USER", "ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS", "ADMIN_ONLINE",
                    "ADMIN_OPERATIONS", "ADMIN_PERMISSIONS"},
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<String> permissions;

    @Schema(description = "账号是否启用，取自 sys_user.enabled；为 false 时登录返回 403，"
            + "授权码校验按 disabled 拒绝", example = "true", accessMode = Schema.AccessMode.READ_ONLY)
    private Boolean enabled;

    /** 封禁类型：PERMANENT 永久 / TEMPORARY 暂时。 */
    @Schema(description = "封禁类型：PERMANENT 永久 / TEMPORARY 暂时；仅当存在未过期的封禁记录时有值，"
            + "未被封禁时为 null", allowableValues = {"PERMANENT", "TEMPORARY"}, example = "TEMPORARY",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String banType;

    @Schema(description = "暂时封禁的解封时间，服务器时区的 ISO-8601；永久封禁或未封禁时为 null",
            example = "2027-01-15T00:00:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime banUntil;

    @Schema(description = "封禁生效时间，服务器时区的 ISO-8601；未封禁时为 null",
            example = "2026-12-01T09:30:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime bannedAt;

    @Schema(description = "封禁原因，管理员执行封禁时填写，最长 255 字符；未填写或未封禁时为 null",
            example = "批量注册垃圾账号", accessMode = Schema.AccessMode.READ_ONLY)
    private String banReason;

    @Schema(description = "账号注册时间，由 MyBatis-Plus 插入时自动填充",
            example = "2026-03-18T21:05:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime createdAt;

    public UserVO(String id, String tenantId, String username, String displayName,
                  String role, String status, String tenantName, String avatarUrl) {
        this(id, tenantId, username, displayName, role, status, tenantName, avatarUrl,
                null, null, null, null, null, null, null);
    }
}
