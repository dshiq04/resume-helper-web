package com.jobtrack.system.service;

import com.jobtrack.system.pojo.po.SysPermission;

import java.util.List;

/**
 * 用户权限：权限字典 + 用户权限对应表。
 * 登录时从这里查询权限并写入 Redis，用户表中的 role 仅作为兼容字段保留。
 */
public interface PermissionService {

    /** 管理员控制台兼容权限：拥有它可访问全部管理员接口。 */
    String ADMIN_CONSOLE = "ADMIN_CONSOLE";
    /** 用户管理权限：查看/修改所有用户、投递与简历。 */
    String ADMIN_USERS = "ADMIN_USERS";
    /** 在线用户权限：查看在线用户并踢出。 */
    String ADMIN_ONLINE = "ADMIN_ONLINE";
    /** 用户操作记录权限：查看全局与用户维度的操作日志。 */
    String ADMIN_OPERATIONS = "ADMIN_OPERATIONS";
    /** 权限授权权限：给成员授予或收回权限。 */
    String ADMIN_PERMISSIONS = "ADMIN_PERMISSIONS";
    /** 维护模式权限：开启/结束系统维护，维护期间普通账号无法登录与使用令牌。 */
    String ADMIN_MAINTENANCE = "ADMIN_MAINTENANCE";
    /** 通知管理权限：发布、修改、删除通知并查看已读 / 未读用户。 */
    String ADMIN_NOTIFICATIONS = "ADMIN_NOTIFICATIONS";
    /** 授权应用管理权限：维护 OAuth 2.1 单点登录接入应用。 */
    String ADMIN_OAUTH_APPS = "ADMIN_OAUTH_APPS";
    /** 测试员权限：维护期间仍可登录、使用授权码与令牌。 */
    String TESTER = "TESTER";

    /** 所有管理员控制台权限编码。 */
    static List<String> adminConsolePermissions() {
        return List.of(ADMIN_CONSOLE, ADMIN_USERS, ADMIN_ONLINE,
                ADMIN_OPERATIONS, ADMIN_PERMISSIONS, ADMIN_MAINTENANCE,
                ADMIN_NOTIFICATIONS, ADMIN_OAUTH_APPS);
    }

    /**
     * 维护模式豁免：管理员控制台权限（ADMIN / ADMIN_*）与测试员不受维护限制。
     * 权限编码为空或普通 USER 时返回 false。
     */
    static boolean maintenanceExempt(List<String> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            return false;
        }
        return permissions.stream().filter(code -> code != null && !code.isBlank())
                .map(code -> code.trim().toUpperCase(java.util.Locale.ROOT))
                .anyMatch(code -> "ADMIN".equals(code)
                        || code.startsWith("ADMIN_")
                        || TESTER.equals(code));
    }

    /** 用户拥有的全部权限编码，如 [USER] 或 [USER, ADMIN]。 */
    List<String> permissionsOf(String userId);

    /** 权限字典中的全部权限。 */
    List<SysPermission> listPermissions();

    /** 确保权限字典中存在指定权限，返回已存在或新建的权限。 */
    SysPermission ensurePermission(String code, String name, String description);

    /** 授予用户一个权限（幂等）。 */
    void grant(String userId, String code);

    /** 收回用户的一个权限（幂等）。 */
    void revoke(String userId, String code);

    /** 用户是否拥有指定权限。 */
    boolean has(String userId, String code);

    /** 用户是否拥有普通用户以外的权限。 */
    boolean hasElevated(String userId);

    /** 根据权限列表推导角色：只有 ADMIN 是超级管理员，细分控制台权限仍保持 USER 角色。 */
    static String roleOf(List<String> permissions) {
        if (permissions != null && permissions.stream().anyMatch("ADMIN"::equalsIgnoreCase)) {
            return "ADMIN";
        }
        return "USER";
    }
}
