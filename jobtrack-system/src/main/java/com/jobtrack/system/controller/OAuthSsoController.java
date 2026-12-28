package com.jobtrack.system.controller;

import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.oauth.OAuthSsoService;
import com.jobtrack.system.pojo.vo.OAuthSsoSessionVO;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 账户设置 · 单点登录管理：查看 OAuth 2.1 单点登录会话并退出。
 * 只允许网页登录态（SESSION_WEB）访问。
 */
@Tag(name = "单点登录管理", description = """
        查看当前账号通过 OAuth 2.1 单点登录到浏览器扩展的会话记录，并可退出指定会话。
        退出后服务端删除 Redis 中的 OAuth 会话 ID 与登录会话，对应访问令牌立即失效。""")
@RestController
@RequestMapping("/api/account/sso")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class OAuthSsoController {

    private final OAuthSsoService oauthSsoService;

    @Operation(summary = "分页查询在线单点登录会话", operationId = "listOAuthSsoSessions",
            description = "普通用户只能看到当前在线（NORMAL）的单点登录会话，已退出/过期等其他状态不返回；"
                    + "支持通过 page / pageSize 查询参数分页。")
    @GetMapping
    public Result<PageResult<OAuthSsoSessionVO>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        AuthPrincipal principal = SecurityUtils.current();
        return Result.success(oauthSsoService.listActiveForUser(principal.id(), page, pageSize));
    }

    @Operation(summary = "退出单点登录会话", operationId = "logoutOAuthSsoSession",
            description = "删除 OAuth 2.1 会话 ID 与登录会话，访问令牌立即失效。")
    @PostMapping("/{id}/logout")
    public Result<Map<String, Object>> logout(@PathVariable String id) {
        oauthSsoService.revoke(SecurityUtils.current(), id);
        return Result.success(Map.of("revoked", true));
    }
}
