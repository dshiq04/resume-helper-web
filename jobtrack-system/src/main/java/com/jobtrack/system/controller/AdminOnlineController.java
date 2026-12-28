package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.vo.OnlineUserVO;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 管理员 · 在线用户：查看全部租户的在线会话并踢出指定用户。
 */
@Tag(name = "管理后台-在线用户", description = """
        跨租户的在线会话视图与强制下线能力。数据来自服务端会话存储
        （启用 Redis 时为 Redisson，否则为进程内），按用户名不区分大小写排序。
        需要 ADMIN / ADMIN_CONSOLE / ADMIN_ONLINE 角色。""")
@RestController
@RequestMapping("/api/admin/online")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AdminOnlineController {

    private final AdminService adminService;

    @Operation(summary = "查询在线用户列表", operationId = "listOnlineUsers", description = """
        返回全部租户当前在线的用户及其会话信息（登录时间、来源 IP、浏览器标识、所属工作区），
        用于在线用户看板；未启用 Redis 时只包含本实例的会话。""")
    @GetMapping
    public Result<List<OnlineUserVO>> online() {
        return Result.success(adminService.onlineUsers());
    }

    @Operation(summary = "强制用户下线", operationId = "kickOnlineUser", description = """
            踢出指定用户的所有会话：清理服务端会话与在线集合，使其 JWT 立即失效并跳回登录页。
            也支持管理员踢出自己以清理同一账号累积的多个在线会话；此时当前会话同样失效，需重新登录。
            响应中的 sessions 为被注销的会话数量；操作会被记录进用户操作日志。""")
    @PostMapping("/{userId}/kick")
    public Result<Map<String, Object>> kick(
            @Parameter(description = "被下线的用户 ID", required = true)
            @PathVariable String userId) {
        int sessions = adminService.kick(SecurityUtils.currentUserId(), userId);
        return Result.success(Map.of("kicked", true, "sessions", sessions));
    }
}
