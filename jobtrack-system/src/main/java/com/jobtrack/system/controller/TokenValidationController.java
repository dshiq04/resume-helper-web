package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.pojo.dto.TokenValidationDTO;
import com.jobtrack.system.pojo.vo.TokenValidationVO;
import com.jobtrack.system.service.AccessTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 供浏览器扩展 / 第三方工具调用的授权码校验接口，无需登录。
 * 每次调用都会写入 access_token_log。
 */
@Tag(name = "授权码校验", description = """
        浏览器扩展与第三方工具的接入入口：用账户中心签发的授权码换取用户身份与数据范围，无需登录态
        （SecurityConfig 中 permitAll）。每次调用都会写入 access_token_log，可在账户中心「调用日志」查看。

        为防止匿名刷表，按来源 IP 做限流：每分钟最多 60 次，超出返回 429。
        限流由全站 RateLimitFilter 统一处理，启用 Redis 时多实例共享计数。""")
@RestController
@RequestMapping("/api/tokens")
@RequiredArgsConstructor
public class TokenValidationController {

    private final AccessTokenService accessTokenService;

    @Operation(summary = "校验授权码", operationId = "validateAccessToken", description = """
            校验授权码是否可用，成功时返回用户信息、统一读写范围（readwrite）与可访问的数据范围（resources），
            扩展据此决定能调用哪些业务接口。来源 IP 依 X-Forwarded-For / X-Real-IP 解析，
            User-Agent 一并记入调用日志。

             HTTP 状态与 reason 对应：valid → 200；invalid（不存在或已删除）→ 401；
            expired（已过期）→ 410；disabled（已停用或账号状态异常）、banned（账号被封禁）→ 403；
            maintenance（系统维护中）→ 503；超过限流阈值 → 429。""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "授权码有效，返回用户与数据范围"),
            @ApiResponse(responseCode = "401", description = "授权码无效或已被删除",
                    content = @Content),
            @ApiResponse(responseCode = "403", description = "授权码已停用或账号被封禁",
                    content = @Content),
            @ApiResponse(responseCode = "410", description = "授权码已过期", content = @Content),
            @ApiResponse(responseCode = "503", description = "系统维护中（管理员与测试员除外）",
                    content = @Content),
            @ApiResponse(responseCode = "429", description = "单 IP 每分钟校验次数超过 60 次",
                    content = @Content)
    })
    @PostMapping("/validate")
    public Result<TokenValidationVO> validate(
            @Valid @RequestBody TokenValidationDTO request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        String ip = clientIp(httpRequest);
        TokenValidationVO result = accessTokenService.validate(request.getCode(),
                ip, httpRequest.getHeader("User-Agent"));
        if (result.isValid()) {
            return Result.success(result);
        }
        int status = switch (String.valueOf(result.getReason())) {
            case "expired" -> 410;
            case "disabled", "banned" -> 403;
            case "maintenance" -> 503;
            default -> 401;
        };
        response.setStatus(status);
        return Result.error(status, failureMessage(result));
    }

    private String failureMessage(TokenValidationVO result) {
        if (result.getMessage() != null && !result.getMessage().isBlank()) {
            return result.getMessage();
        }
        return switch (String.valueOf(result.getReason())) {
            case "expired" -> "授权码已过期";
            case "disabled" -> "授权码已停用或账号状态异常";
            case "banned" -> "该账号已被封禁";
            case "maintenance" -> "系统维护中，请稍后再试";
            default -> "授权码无效或已被删除";
        };
    }

    /** 解析来源 IP：优先反向代理传入的 X-Forwarded-For / X-Real-IP。 */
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
}
