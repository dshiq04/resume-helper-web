package com.jobtrack.system.controller;

import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.dto.AccessTokenCreateDTO;
import com.jobtrack.system.pojo.dto.AdminPasswordDTO;
import com.jobtrack.system.pojo.dto.AdminStatusDTO;
import com.jobtrack.system.pojo.dto.AdminUserUpdateDTO;
import com.jobtrack.system.pojo.dto.ContactUpdateDTO;
import com.jobtrack.system.pojo.dto.EncryptedFormDTO;
import com.jobtrack.system.pojo.dto.SsoSessionBatchDTO;
import com.jobtrack.system.pojo.dto.TokenStatusDTO;
import com.jobtrack.system.pojo.dto.UserProfileDTO;
import com.jobtrack.system.pojo.vo.AccessTokenLogPageVO;
import com.jobtrack.system.pojo.vo.AccessTokenVO;
import com.jobtrack.system.pojo.vo.AdminUserDetailVO;
import com.jobtrack.system.pojo.vo.AdminUserPageVO;
import com.jobtrack.system.pojo.vo.AdminUserVO;
import com.jobtrack.system.pojo.vo.OAuthSsoSessionVO;
import com.jobtrack.system.pojo.vo.UserAgreementVO;
import com.jobtrack.system.pojo.vo.UserProfileVO;
import com.jobtrack.system.security.FormCryptoService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 管理员 · 用户管理。所有接口跨租户，由 SecurityConfig 限制为管理员访问。
 */
@Tag(name = "管理后台-用户管理", description = """
        跨租户的用户台账：分页检索、详情、基础资料与联系方式代改、头像代传、重置密码、
        封禁/注销/恢复正常、删除用户，以及代管该用户的授权码与调用日志。

        访问需要 ADMIN 或 ADMIN_CONSOLE / ADMIN_USERS 角色；细分权限的授权与回收见「管理后台-权限授权」。
        这里的写操作都会让目标用户的既有登录态立即失效。""")
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AdminUserController {

    private final AdminService adminService;
    private final FormCryptoService formCryptoService;

    @Operation(summary = "分页查询用户", operationId = "listAdminUsers", description = """
            按用户名/显示名称/联系方式关键字与账号状态筛选，返回带工作区名称、权限编码、
            在线数与投递/简历数量的用户列表，用于用户管理首页。""")
    @GetMapping
    public Result<AdminUserPageVO> list(
            @Parameter(description = "关键字：匹配用户名、显示名称或联系方式")
            @RequestParam(required = false) String search,
            @Parameter(description = "账号状态：NORMAL 正常 / CANCELLED 已注销；封禁状态单独返回",
                    example = "NORMAL")
            @RequestParam(required = false) String status,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大受限流保护", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(adminService.listUsers(search, status, page, pageSize));
    }

    @Operation(summary = "查询用户详情", operationId = "getAdminUserDetail", description = """
            单个用户的完整档案：账号信息、工作区、权限、封禁状态、资料档案与用量统计，
            供用户详情页与编辑抽屉使用。""")
    @GetMapping("/{id}")
    public Result<AdminUserDetailVO> detail(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id) {
        return Result.success(adminService.detail(id));
    }

    @Operation(summary = "查询用户协议签署记录", operationId = "getAdminUserAgreement", description = """
            管理端查看用户协议签署记录与签署信息，用于展示与导出。
            包含签署版本号、语言、时区、地点与来源 IP。""")
    @GetMapping("/{id}/agreement")
    public Result<UserAgreementVO> agreement(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id) {
        return Result.success(adminService.userAgreement(id));
    }

    @Operation(summary = "修改用户基础资料", operationId = "updateAdminUser", description = """
            代用户修改用户名、显示名称与工作区名称。用户名需全局唯一，
            且只允许字母、数字、下划线、点与短横线，长度 3-32 位。""")
    @PutMapping("/{id}")
    public Result<AdminUserVO> update(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody AdminUserUpdateDTO request) {
        return Result.success(adminService.updateUser(id, request));
    }

    @Operation(summary = "代改用户资料档案", operationId = "saveAdminUserProfile", description = """
            与用户本人的 PUT /api/account/profile 等价的资料保存，区别是作用于指定用户，
            并会清理其资料缓存与头像引用。""")
    @PutMapping("/{id}/profile")
    public Result<UserProfileVO> saveProfile(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody UserProfileDTO request) {
        return Result.success(adminService.saveProfile(id, request));
    }

    @Operation(summary = "代改用户联系方式", operationId = "saveAdminUserContact", description = """
            管理员代用户保存手机号/邮箱，同样会做全局占用检查，被占用时返回 409。""")
    @PutMapping("/{id}/contact")
    public Result<UserProfileVO> saveContact(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody ContactUpdateDTO request) {
        return Result.success(adminService.saveContact(id, request));
    }

    @Operation(summary = "代用户上传头像", operationId = "uploadAdminUserAvatar", description = """
            multipart/form-data 上传头像到指定用户，限制 png / jpg / jpeg / webp / gif 且不超过 5 MB；
            替换成功后异步清理旧对象。""")
    @PostMapping("/{id}/avatar")
    public Result<UserProfileVO> uploadAvatar(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "头像图片文件，最大 5 MB", required = true)
            @RequestParam("file") MultipartFile file) {
        return Result.success(adminService.uploadAvatar(id, file));
    }

    @Operation(summary = "重置用户密码", operationId = "resetAdminUserPassword", description = """
            管理员重置密码与登录/改密一致，密码通过 RSA 加密传输，不出现明文请求体。
            请求体是 EncryptedFormDTO，解密后为 AdminPasswordDTO；成功后该用户全部登录令牌被注销。""")
    @PostMapping("/{id}/password")
    public Result<AdminUserVO> resetPassword(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody EncryptedFormDTO form) {
        AdminPasswordDTO request = formCryptoService.decrypt(form, AdminPasswordDTO.class);
        return Result.success(adminService.resetPassword(id, request));
    }

    @Operation(summary = "变更用户状态（封禁/注销/恢复）", operationId = "updateAdminUserStatus", description = """
            status = BANNED 时新增封禁记录（banType 支持 PERMANENT 默认 / TEMPORARY，
            暂时封禁必须给出未来的 banUntil），并把到期时间同步到 Redis 封禁集合；
            status = NORMAL / CANCELLED 时解除有效封禁。reason 会展示给被封禁用户。
            禁止对当前登录的管理员执行封禁或注销；任何变更都会让目标用户的旧登录态立即失效。""")
    @PutMapping("/{id}/status")
    public Result<AdminUserVO> updateStatus(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody AdminStatusDTO request) {
        return Result.success(adminService.updateStatus(SecurityUtils.currentUserId(), id, request));
    }

    @Operation(summary = "关闭用户二次验证", operationId = "disableAdminUserTwoFactor", description = """
            管理员强制关闭指定用户的 TOTP 二次验证：清空已保存的密钥与开启时间并关闭开关，
            用户下次登录只需用户名和密码。""")
    @PostMapping("/{id}/2fa/disable")
    public Result<AdminUserVO> disableTwoFactor(
            @Parameter(description = "用户 ID", required = true) @PathVariable String id) {
        return Result.success(adminService.disableTwoFactor(SecurityUtils.currentUserId(), id));
    }

    @Operation(summary = "分页查询用户单点登录会话", operationId = "listAdminUserSsoSessions", description = """
            管理员查看指定用户的全部 OAuth 2.1 单点登录会话（含在线、已退出与已过期），
            支持通过 page / pageSize 查询参数分页，并可按应用/客户端、授权范围与登录时间筛选。""")
    @GetMapping("/{id}/sso")
    public Result<PageResult<OAuthSsoSessionVO>> ssoSessions(
            @Parameter(description = "用户 ID", required = true) @PathVariable String id,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "应用 / 客户端 ID 筛选（可多选）")
            @RequestParam(required = false) List<String> clientIds,
            @Parameter(description = "授权范围筛选（可多选）")
            @RequestParam(required = false) List<String> scopes,
            @Parameter(description = "登录时间起（含）")
            @RequestParam(required = false) String from,
            @Parameter(description = "登录时间止（含）")
            @RequestParam(required = false) String to) {
        return Result.success(adminService.ssoSessions(id, page, pageSize,
                clientIds, scopes, from, to));
    }

    @Operation(summary = "退出用户单点登录会话", operationId = "logoutAdminUserSsoSession", description = """
            管理员退出指定用户的一条单点登录会话，效果与用户本人在单点登录管理中退出登录一致：
            写入已退出状态并清理 Redis 中的 OAuth 会话、登录会话及授权服务器授权记录。""")
    @PostMapping("/{id}/sso/{sessionId}/logout")
    public Result<Map<String, Object>> logoutSsoSession(
            @Parameter(description = "用户 ID", required = true) @PathVariable String id,
            @Parameter(description = "单点登录会话 ID", required = true) @PathVariable String sessionId) {
        adminService.logoutSsoSession(id, sessionId);
        return Result.success(Map.of("revoked", true));
    }

    @Operation(summary = "批量退出用户单点登录会话", operationId = "batchLogoutAdminUserSsoSessions", description = """
            管理员批量退出指定用户的单点登录会话，效果与用户本人在单点登录管理中逐条退出登录一致：
            写入已退出状态并清理 Redis 中的 OAuth 会话、登录会话及授权服务器授权记录；
            已退出或不属于目标用户的会话会被忽略，返回实际退出条数。""")
    @PostMapping("/{id}/sso/batch-logout")
    public Result<Map<String, Object>> batchLogoutSsoSessions(
            @Parameter(description = "用户 ID", required = true) @PathVariable String id,
            @Valid @RequestBody SsoSessionBatchDTO request) {
        int revoked = adminService.logoutSsoSessionsBatch(id, request.getIds());
        return Result.success(Map.of("revoked", revoked));
    }

    @Operation(summary = "批量删除用户单点登录会话", operationId = "batchDeleteAdminUserSsoSessions", description = """
            管理员批量删除指定用户的单点登录会话记录；若会话仍在线，会同时删除 Redis 中的
            OAuth 会话与登录会话，使对应令牌立即失效，返回实际删除条数。""")
    @PostMapping("/{id}/sso/batch-delete")
    public Result<Map<String, Object>> batchDeleteSsoSessions(
            @Parameter(description = "用户 ID", required = true) @PathVariable String id,
            @Valid @RequestBody SsoSessionBatchDTO request) {
        int deleted = adminService.deleteSsoSessionsBatch(id, request.getIds());
        return Result.success(Map.of("deleted", deleted));
    }

    @Operation(summary = "删除用户单点登录会话", operationId = "deleteAdminUserSsoSession", description = """
            管理员删除指定用户的一条单点登录会话记录；若会话仍在线，会同时删除 Redis 中的
            OAuth 会话与登录会话，使该令牌立即失效。""")
    @DeleteMapping("/{id}/sso/{sessionId}")
    public Result<Map<String, Object>> deleteSsoSession(
            @Parameter(description = "用户 ID", required = true) @PathVariable String id,
            @Parameter(description = "单点登录会话 ID", required = true) @PathVariable String sessionId) {
        adminService.deleteSsoSession(id, sessionId);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "删除用户", operationId = "deleteAdminUser", description = """
            硬删除指定用户及其整个工作区：级联清除投递记录、状态时间线、回收站、简历（含对象存储中的
            加密文件）、租户设置、协议存证、封禁记录、资料与授权码相关数据，操作不可恢复。
            拒绝删除当前登录的管理员，也拒绝删除最后一个具备管理员控制台权限的账号（返回 400）。
            执行前先清理授权码缓存、登录会话与封禁状态，确保旧令牌立即失效。""")
    @DeleteMapping("/{id}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id) {
        adminService.deleteUser(SecurityUtils.currentUserId(), id);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "查询用户的授权码列表", operationId = "listAdminUserTokens", description = """
            查看指定用户签发的全部授权码（明文脱敏），用于排查扩展接入问题。""")
    @GetMapping("/{id}/tokens")
    public Result<List<AccessTokenVO>> tokens(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id) {
        return Result.success(adminService.tokens(id));
    }

    @Operation(summary = "代用户签发授权码", operationId = "createAdminUserToken", description = """
            为指定用户创建授权码，规则与本人签发一致（rt_ 前缀、统一读写权限与数据范围）；
            完整明文只在响应中返回一次。""")
    @PostMapping("/{id}/tokens")
    public Result<AccessTokenVO> createToken(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Valid @RequestBody AccessTokenCreateDTO request) {
        return Result.success(adminService.createToken(id, request));
    }

    @Operation(summary = "启停用户授权码", operationId = "updateAdminUserTokenStatus", description = """
            管理员启停指定用户的授权码，停用后扩展调用 /api/tokens/validate 立即返回 403。""")
    @PutMapping("/{id}/tokens/{tokenId}/enabled")
    public Result<AccessTokenVO> updateTokenStatus(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "授权码记录 ID", required = true)
            @PathVariable String tokenId,
            @Valid @RequestBody TokenStatusDTO request) {
        return Result.success(adminService.setTokenEnabled(id, tokenId, request.getEnabled()));
    }

    @Operation(summary = "删除用户授权码", operationId = "deleteAdminUserToken", description = """
            逻辑删除指定用户的授权码并清理其缓存，数据库保留记录便于审计。""")
    @DeleteMapping("/{id}/tokens/{tokenId}")
    public Result<Map<String, Object>> deleteToken(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "授权码记录 ID", required = true)
            @PathVariable String tokenId) {
        adminService.deleteToken(id, tokenId);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "分页查询用户授权码日志", operationId = "listAdminUserTokenLogs", description = """
            查看指定用户的授权码调用记录，支持按名称与校验结果筛选，时间倒序分页。""")
    @GetMapping("/{id}/tokens/logs")
    public Result<AccessTokenLogPageVO> tokenLogs(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String id,
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数", example = "10")
            @RequestParam(defaultValue = "10") int pageSize,
            @Parameter(description = "授权码名称关键字，模糊匹配")
            @RequestParam(required = false) String name,
            @Parameter(description = "校验结果：valid / invalid / expired / disabled / banned",
                    example = "valid")
            @RequestParam(required = false) String result) {
        return Result.success(adminService.tokenLogs(id, page, pageSize, name, result));
    }
}
