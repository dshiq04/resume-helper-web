package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.vo.AuthVO;
import com.jobtrack.system.pojo.vo.CaptchaVO;
import com.jobtrack.system.pojo.vo.FormKeyVO;
import com.jobtrack.system.pojo.vo.UserAgreementVO;
import com.jobtrack.system.pojo.dto.AgreementAcceptDTO;
import com.jobtrack.system.pojo.dto.ChangePasswordDTO;
import com.jobtrack.system.pojo.dto.EncryptedFormDTO;
import com.jobtrack.system.pojo.dto.ForgotPasswordResetDTO;
import com.jobtrack.system.pojo.dto.ForgotPasswordVerifyDTO;
import com.jobtrack.system.pojo.dto.LoginDTO;
import com.jobtrack.system.pojo.dto.LoginTotpDTO;
import com.jobtrack.system.pojo.vo.OnlineStatusVO;
import com.jobtrack.system.pojo.dto.ProfileDTO;
import com.jobtrack.system.pojo.dto.RegisterDTO;
import com.jobtrack.system.pojo.vo.UserVO;
import com.jobtrack.system.oauth.OAuthSsoService;
import com.jobtrack.system.security.FormCryptoService;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.AuthService;
import com.jobtrack.system.service.CaptchaService;
import com.jobtrack.system.service.UserAgreementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 登录、注册、会话与账号自助资料接口。
 */
@Tag(name = "认证与会话", description = """
        账号体系的入口：登录状态探测、图形验证码、表单 RSA 公钥、登录注册、当前用户资料、
        用户协议签署、修改密码、忘记密码两步流程、在线状态与退出登录。

        敏感表单（登录、注册、修改密码、忘记密码）不提交明文：前端先用 `GET /api/auth/public-key`
        取公钥与分块大小，用 JSEncrypt 按块加密表单 JSON，请求体统一为 EncryptedFormDTO；
        服务端解密映射为对应 DTO 后再执行参数校验。

        其中 status、captcha、public-key、login、register、forgot-password/** 为 permitAll，
        其余接口需要携带登录 JWT（或具备 profile 数据范围的授权码）。""")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CaptchaService captchaService;
    private final UserAgreementService agreementService;
    private final FormCryptoService formCryptoService;
    private final OAuthSsoService oauthSsoService;

    @Operation(summary = "探测账号体系状态", operationId = "getAuthStatus", description = """
            页面启动时调用：账号体系始终启用，authenticated 表示当前 token 是否有效。
            无需登录即可访问，前端据此决定进入登录页还是直接恢复工作区。""")
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        return Result.success(Map.of("enabled", true, "authenticated", SecurityUtils.authenticated()));
    }

    @Operation(summary = "获取图形验证码", operationId = "getCaptcha", description = """
            生成一次性图形验证码，返回 captchaId 与 base64 图片；答案通过 Redisson 一次性存储，
            登录或注册时随表单回传。开启验证码必须同时启用 Redis，否则服务拒绝启动。""")
    @GetMapping("/captcha")
    public Result<CaptchaVO> captcha() {
        return Result.success(captchaService.generate());
    }

    @Operation(summary = "获取表单加密公钥", operationId = "getFormPublicKey", description = """
            登录页初始化时获取表单加密公钥。
            公钥可以公开；私钥只保存在服务端，用于解密登录、注册、修改密码表单。""")
    @GetMapping("/public-key")
    public Result<FormKeyVO> publicKey() {
        return Result.success(formCryptoService.publicKey());
    }

    @Operation(summary = "账号登录", operationId = "login", description = """
            提交 RSA 加密后的 LoginDTO 密文。服务端按块解密 → 参数校验 → 校验验证码、密码与账号状态
            （封禁、注销均拒绝），成功后由 Redisson 建立服务端会话并签发 JWT。
            账号开启二次验证时，本接口只校验密码并返回 5 分钟有效的 mfaTicket，不签发令牌；
            需要再调用 POST /api/auth/login/totp 提交 TOTP 验证码。
            登录态失效或密码错误分别返回 401 / 400，封禁账号返回 403。""")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "登录成功，返回 JWT 与会话信息；"
            + "开启二次验证时返回 mfaRequired 与 mfaTicket"))
    @PostMapping("/login")
    public Result<AuthVO> login(@Valid @RequestBody EncryptedFormDTO request) {
        LoginDTO login = formCryptoService.decrypt(request, LoginDTO.class);
        return Result.success(authService.login(login));
    }

    @Operation(summary = "登录第二步：TOTP 二次验证", operationId = "loginTotp", description = """
            用第一步登录返回的 mfaTicket 与认证器中的 6 位动态验证码换取正式 JWT。
            票据 5 分钟有效、成功使用一次后立即作废；动态验证码连续错误 5 次票据失效。
            两步全部通过后才建立服务端会话并下发令牌。""")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "二次验证通过，返回 JWT 与会话信息"))
    @PostMapping("/login/totp")
    public Result<AuthVO> loginTotp(@Valid @RequestBody LoginTotpDTO request) {
        return Result.success(authService.loginTotp(request));
    }

    @Operation(summary = "注册新账号", operationId = "register", description = """
            提交 RSA 加密后的 RegisterDTO 密文。一个账号即一个独立工作区（租户），
            用户名与邮箱/手机号全局唯一，密码用 BCrypt 哈希保存；
            注册成功后直接返回登录态，注册协议版本一并记录。""")
    @PostMapping("/register")
    public Result<AuthVO> register(@Valid @RequestBody EncryptedFormDTO request) {
        RegisterDTO register = formCryptoService.decrypt(request, RegisterDTO.class);
        return Result.success(authService.register(register));
    }

    @Operation(summary = "查询当前登录用户", operationId = "getCurrentUser", description = """
            返回当前 token 对应用户的账号信息（用户名、昵称、角色与权限），
            前端用于恢复会话与判断管理员入口是否可见。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.success(authService.me(SecurityUtils.current()));
    }

    @Operation(summary = "查询协议签署状态", operationId = "getUserAgreement", description = """
            当前账号的用户协议签署状态，登录后用于判断是否需要补签。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/agreement")
    public Result<UserAgreementVO> agreement() {
        return Result.success(agreementService.find(SecurityUtils.currentUserId()));
    }

    @Operation(summary = "签署用户协议", operationId = "acceptUserAgreement", description = """
            登录后补签用户协议，同时上传签署语言、时区、地点与来源 IP。
            来源 IP 由服务端从 X-Forwarded-For / X-Real-IP 解析，客户端无法伪造为文档参数。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/agreement")
    public Result<UserAgreementVO> acceptAgreement(
            @Valid @RequestBody AgreementAcceptDTO request,
            HttpServletRequest servletRequest) {
        return Result.success(agreementService.accept(SecurityUtils.current(), request,
                clientIp(servletRequest)));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    @Operation(summary = "修改基本资料", operationId = "updateProfile", description = """
            更新昵称与头像以外的基础资料（区别于 /api/account/profile 的完整档案）。
            仅作用于当前登录账号，不能指定其他用户。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PutMapping("/me")
    public Result<UserVO> updateProfile(@Valid @RequestBody ProfileDTO request) {
        return Result.success(authService.updateProfile(SecurityUtils.current(), request));
    }

    @Operation(summary = "修改登录密码", operationId = "changePassword", description = """
            提交 RSA 加密后的 ChangePasswordDTO（原密码 + 新密码）。校验通过后更新 BCrypt 哈希，
            并强制注销该账号的其余会话，需要重新登录。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/change-password")
    public Result<Map<String, Object>> changePassword(@Valid @RequestBody EncryptedFormDTO request) {
        ChangePasswordDTO change = formCryptoService.decrypt(request, ChangePasswordDTO.class);
        authService.changePassword(SecurityUtils.current(), change);
        return Result.success(Map.of("changed", true));
    }

    @Operation(summary = "忘记密码-身份校验", operationId = "forgotPasswordVerify", description = """
            忘记密码第一步：验证用户名与手机号/邮箱。
            两步之间不发放一次性凭证，服务端只做存在性与匹配性校验（账号被封禁或已注销直接拒绝），
            第二步需再次提交相同的用户名与联系方式。失败统一返回通用提示，避免账号枚举。""")
    @PostMapping("/forgot-password/verify")
    public Result<Map<String, Object>> forgotPasswordVerify(
            @Valid @RequestBody EncryptedFormDTO request) {
        ForgotPasswordVerifyDTO verify =
                formCryptoService.decrypt(request, ForgotPasswordVerifyDTO.class);
        authService.forgotPasswordVerify(verify);
        return Result.success(Map.of("verified", true));
    }

    @Operation(summary = "忘记密码-重置密码", operationId = "forgotPasswordReset", description = """
            忘记密码第二步：重置密码并注销全部旧令牌。
            需重新提交与第一步一致的用户名与联系方式；两次密码不一致或新密码不是 6-18 位返回 400。
            成功后先同步删除本机会话再异步广播，旧 JWT 与授权码立即失效。""")
    @PostMapping("/forgot-password/reset")
    public Result<Map<String, Object>> forgotPasswordReset(
            @Valid @RequestBody EncryptedFormDTO request) {
        ForgotPasswordResetDTO reset =
                formCryptoService.decrypt(request, ForgotPasswordResetDTO.class);
        authService.forgotPasswordReset(reset);
        return Result.success(Map.of("reset", true));
    }

    @Operation(summary = "查询本人在线状态", operationId = "getMyOnlineStatus", description = """
            返回当前账号的会话列表与在线情况（登录时间、来源、是否当前会话），
            供账号安全页展示「登录设备」。""")
    @SecurityRequirement(name = "bearer-jwt")
    @GetMapping("/online")
    public Result<OnlineStatusVO> online() {
        return Result.success(authService.online(SecurityUtils.current()));
    }

    @Operation(summary = "退出登录", operationId = "logout", description = """
            只注销当前会话：先同步删除服务端会话记录（Redis 或进程内），使该 JWT 立即失效，
            再异步广播清理其他实例的会话缓存，消息丢失也不会让旧令牌继续可用。
            同一账号的其他设备登录态不受影响。未携带有效 token 时由安全过滤器拦截返回 401。""")
    @SecurityRequirement(name = "bearer-jwt")
    @PostMapping("/logout")
    public Result<Map<String, Object>> logout(HttpServletRequest request, HttpServletResponse response) {
        AuthPrincipal principal = SecurityUtils.current();
        authService.logout(principal);
        // 网页端退出时同步作废该账号在浏览器扩展中的 OAuth 2.1 单点登录会话与令牌。
        oauthSsoService.revokeAllForUser(principal);
        // 同时清除 OAuth 2.1 授权服务器使用的浏览器 HttpSession 与 JSESSIONID，
        // 避免退出网页登录后仍保留 OAuth 2.1 授权会话 / 已保存的授权请求。
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // 会话已失效。
            }
        }
        Cookie cookie = new Cookie("JSESSIONID", "");
        cookie.setPath(request.getContextPath() == null || request.getContextPath().isEmpty()
                ? "/" : request.getContextPath());
        cookie.setMaxAge(0);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
        return Result.success(Map.of("loggedOut", true));
    }
}
