package com.jobtrack.system.controller;

import com.jobtrack.system.service.AvatarService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 头像读取接口：无需登录，便于 &lt;img&gt; 直接展示。
 * 对象存储在 S3 或本地时都可用。
 */
@Tag(name = "头像资源", description = """
        按用户 ID 读取头像二进制流，供 <img> 标签直接使用，因此无需登录（SecurityConfig 中 permitAll）。
        无论对象存储在 S3 兼容存储还是本地 data 目录，响应形式一致。""")
@RestController
@RequestMapping("/api/avatar")
@RequiredArgsConstructor
public class AvatarController {

    private final AvatarService avatarService;

    @Operation(summary = "读取用户头像", operationId = "getAvatar", description = """
            直接返回图片字节流，不包裹统一响应结构；Content-Type 由存储的真实格式决定
            （image/png、image/jpeg、image/webp、image/gif），并带 max-age=600 的公共缓存。
            分享页评论与投递集列表都用它渲染评论者头像，避免暴露用户 ID 以外的信息。""")
    @ApiResponse(responseCode = "200", description = "头像二进制流")
    @GetMapping("/{userId}")
    public void avatar(
            @Parameter(description = "用户 ID", required = true)
            @PathVariable String userId, HttpServletResponse response) throws IOException {
        AvatarService.AvatarData data = avatarService.read(userId);
        response.setContentType(data.contentType());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=600, public");
        response.setContentLength(data.data().length);
        response.getOutputStream().write(data.data());
    }
}
