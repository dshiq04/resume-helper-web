package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.dto.AdminPermissionDTO;
import com.jobtrack.system.pojo.vo.AdminUserPageVO;
import com.jobtrack.system.pojo.vo.AdminUserVO;
import com.jobtrack.system.pojo.vo.PermissionVO;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 管理员 · 权限授权：把系统中的权限授予其他成员，或收回权限。
 */
@Tag(name = "管理后台-权限授权", description = """
        权限字典与成员授权：查看系统全部权限、查询某成员已拥有的权限、授予与收回权限。
        管理员接口按功能拆分为 ADMIN_CONSOLE / ADMIN_USERS / ADMIN_ONLINE / ADMIN_OPERATIONS /
        ADMIN_PERMISSIONS，只有超级管理员 ADMIN 与拥有 ADMIN_PERMISSIONS 的成员可以进入本组接口。

        登录时权限会被写入 Redis 会话，因此授权与收回都会让目标用户的旧登录态立即失效。""")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AdminPermissionController {

    private final AdminService adminService;

    @Operation(summary = "查询权限字典", operationId = "listPermissions", description = """
            返回 sys_permission 中登记的全部权限（编码、名称、说明），
            前端授权页据此渲染可勾选的权限卡片。""")
    @GetMapping("/permissions")
    public Result<List<PermissionVO>> permissions() {
        return Result.success(adminService.permissions());
    }

    @Operation(summary = "查询可授权成员列表", operationId = "listGrantableUsers", description = """
            授权页专用用户列表：只有权限授权权限也能查看可授权成员。
            默认一次取 200 条，支持关键字搜索，不复用用户管理权限。""")
    @GetMapping("/permissions/users")
    public Result<AdminUserPageVO> grantableUsers(
            @Parameter(description = "关键字：匹配用户名或显示名称")
            @RequestParam(required = false) String search,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，授权页默认一次拉取较多成员", example = "200")
            @RequestParam(defaultValue = "200") int pageSize) {
        return Result.success(adminService.listUsers(search, null, page, pageSize));
    }

    @Operation(summary = "查询成员已授权限", operationId = "getUserPermissions", description = """
            返回指定用户当前拥有的权限编码集合，例如 [USER, ADMIN_USERS]。
            用户表中的 role 只是兼容字段，真实判定以权限对应表为准。""")
    @GetMapping("/users/{userId}/permissions")
    public Result<List<String>> userPermissions(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String userId) {
        return Result.success(adminService.userPermissions(userId));
    }

    @Operation(summary = "授予成员权限", operationId = "grantPermission", description = """
            给指定成员授予一个权限（幂等）：写入 sys_user_permission 对应表并记录操作人，
            随后注销该成员的登录态，使其重新登录以加载新的权限快照（权限在登录时写入 Redis 会话）。
            授予 ADMIN 会成为超级管理员，可访问全部管理端接口。""")
    @PostMapping("/users/{userId}/permissions")
    public Result<AdminUserVO> grant(
            @Parameter(description = "被授权用户 ID", required = true)
            @PathVariable String userId,
            @Valid @RequestBody AdminPermissionDTO request) {
        return Result.success(adminService.grantPermission(
                SecurityUtils.currentUserId(), userId, request.getCode()));
    }

    @Operation(summary = "收回成员权限", operationId = "revokePermission", description = """
            收回指定成员的一个权限（幂等），并注销该用户的登录态，使其立即按新权限重新鉴权。
            保护规则：当该用户是某个管理员控制台类权限（ADMIN_CONSOLE / ADMIN_USERS /
            ADMIN_ONLINE / ADMIN_OPERATIONS / ADMIN_PERMISSIONS）的唯一持有者时拒绝收回，
            返回 400「系统至少需要保留一个管理员控制台账号」，避免把自己锁在后台之外。""")
    @DeleteMapping("/users/{userId}/permissions/{code}")
    public Result<AdminUserVO> revoke(
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable String userId,
            @Parameter(description = "权限编码，如 ADMIN_USERS", required = true,
                    example = "ADMIN_USERS")
            @PathVariable String code) {
        return Result.success(adminService.revokePermission(
                SecurityUtils.currentUserId(), userId, code));
    }
}
