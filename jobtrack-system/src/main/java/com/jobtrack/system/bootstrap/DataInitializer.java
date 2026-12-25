package com.jobtrack.system.bootstrap;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.system.config.AppProperties;
import com.jobtrack.system.pojo.po.SysTenant;
import com.jobtrack.system.pojo.po.SysUser;
import com.jobtrack.system.mapper.SysTenantMapper;
import com.jobtrack.system.mapper.SysUserMapper;
import com.jobtrack.system.service.PermissionService;
import com.jobtrack.system.service.OAuthClientAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 首次启动时创建默认工作区与 admin 账号（默认密码 123456）。
 * 已存在时不会覆盖用户改过的密码。
 */
@Slf4j
@Component
@Order(10)
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final AppProperties appProperties;
    private final SysTenantMapper tenantMapper;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final PermissionService permissionService;
    private final OAuthClientAppService oauthClientAppService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.Admin admin = appProperties.getAdmin();
        oauthClientAppService.ensureDefaultApps();

        SysTenant tenant = tenantMapper.selectOne(Wrappers.<SysTenant>lambdaQuery()
                .eq(SysTenant::getCode, "default"));
        if (tenant == null) {
            tenant = new SysTenant();
            tenant.setCode("default");
            tenant.setName(admin.getTenantName());
            tenantMapper.insert(tenant);
            log.info("已创建默认工作区: {}", tenant.getName());
        }

        String username = admin.getUsername();
        // 已注销的同名账号不计入存在性判断（用户名唯一性为逻辑判断）。
        Long existing = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .and(w -> w.isNull(SysUser::getStatus)
                        .or().ne(SysUser::getStatus, "CANCELLED")));
        // 权限字典：普通用户、管理员，以及独立的管理员控制台权限。
        permissionService.ensurePermission("USER", "普通用户", "默认权限");
        permissionService.ensurePermission("ADMIN", "管理员", "管理员权限");
        permissionService.ensurePermission(PermissionService.ADMIN_CONSOLE,
                "管理员控制台", "访问管理员控制台（兼容旧权限）");
        permissionService.ensurePermission(PermissionService.ADMIN_USERS,
                "用户管理", "查看与修改所有用户、投递与简历");
        permissionService.ensurePermission(PermissionService.ADMIN_ONLINE,
                "在线用户", "查看在线用户并踢出");
        permissionService.ensurePermission(PermissionService.ADMIN_OPERATIONS,
                "用户操作记录", "查看全局与用户维度的操作日志");
        permissionService.ensurePermission(PermissionService.ADMIN_PERMISSIONS,
                "权限授权", "给成员授予或收回权限");
        permissionService.ensurePermission(PermissionService.ADMIN_MAINTENANCE,
                "维护模式", "开启或结束系统维护，维护期间普通账号无法登录");
        permissionService.ensurePermission(PermissionService.ADMIN_NOTIFICATIONS,
                "通知管理", "发布、修改、删除通知并查看已读 / 未读用户");
        permissionService.ensurePermission(PermissionService.ADMIN_OAUTH_APPS,
                "授权应用管理", "维护 OAuth 2.1 单点登录授权应用与图标");
        permissionService.ensurePermission(PermissionService.TESTER,
                "测试员", "维护期间仍可正常登录并使用授权码与令牌");

        SysUser adminUser;
        if (existing == null || existing == 0) {
            adminUser = new SysUser();
            adminUser.setTenantId(tenant.getId());
            adminUser.setUsername(username);
            adminUser.setPasswordHash(passwordEncoder.encode(admin.getPassword()));
            adminUser.setDisplayName(admin.getDisplayName());
            adminUser.setRole("ADMIN");
            adminUser.setEnabled(true);
            userMapper.insert(adminUser);
            log.info("已创建默认账号: {} / {}", username, admin.getPassword());
            grantAdmin(adminUser.getId());
        } else {
            adminUser = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                    .eq(SysUser::getUsername, username)
                    .and(w -> w.isNull(SysUser::getStatus)
                            .or().ne(SysUser::getStatus, "CANCELLED"))
                    .orderByAsc(SysUser::getId)
                    .last("LIMIT 1"));
            // 安全约束：初始化器绝不把已有普通账号提升为管理员。
            // 如果配置的管理员用户名已被普通账号占用，直接启动失败并要求人工处理，
            // 避免注册同名账号后重启提权。
            if (adminUser != null && !"ADMIN".equalsIgnoreCase(adminUser.getRole())) {
                throw new IllegalStateException("配置的管理员用户名已被非管理员账号占用: "
                        + username + "，请更换 app.admin.username 或先人工处理该账号");
            }
            // 已存在的管理员账号只补齐控制台权限，不再修改其角色。
            if (adminUser != null) {
                grantAdmin(adminUser.getId());
            }
        }
    }

    private void grantAdmin(String userId) {
        permissionService.grant(userId, "ADMIN");
        for (String code : PermissionService.adminConsolePermissions()) {
            permissionService.grant(userId, code);
        }
    }
}
