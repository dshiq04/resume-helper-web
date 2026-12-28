package com.jobtrack.system.controller;

import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;
import com.jobtrack.system.pojo.dto.OAuthClientAppDTO;
import com.jobtrack.system.pojo.dto.OAuthClientAppEnabledDTO;
import com.jobtrack.system.pojo.vo.OAuthClientAppVO;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.OAuthClientAppService;
import io.swagger.v3.oas.annotations.Operation;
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

import java.util.Map;

/**
 * 管理员 · 授权应用管理：管理接入 OAuth 2.1 单点登录的应用，图片加密保存到 S3。
 */
@Tag(name = "管理后台-授权应用管理", description = """
        管理 OAuth 2.1 单点登录授权应用：列表查询、新增、修改、启用 / 禁用、删除，
        以及上传 / 删除应用图片（AES-256-GCM 加密后保存到 S3 兼容对象存储）。
        访问需要 ADMIN / ADMIN_CONSOLE / ADMIN_OAUTH_APPS 权限。""")
@RestController
@RequestMapping("/api/admin/oauth-apps")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class AdminOAuthAppController {

    private final OAuthClientAppService appService;

    @Operation(summary = "分页查询授权应用", operationId = "listOAuthClientApps")
    @GetMapping
    public Result<PageResult<OAuthClientAppVO>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(appService.page(search, enabled, page, pageSize));
    }

    @Operation(summary = "查询授权应用详情", operationId = "getOAuthClientApp")
    @GetMapping("/{id}")
    public Result<OAuthClientAppVO> detail(@PathVariable String id) {
        return Result.success(appService.detail(id));
    }

    @Operation(summary = "新增授权应用", operationId = "createOAuthClientApp")
    @PostMapping
    public Result<OAuthClientAppVO> create(@Valid @RequestBody OAuthClientAppDTO request) {
        return Result.success(appService.create(request, SecurityUtils.current()));
    }

    @Operation(summary = "修改授权应用", operationId = "updateOAuthClientApp")
    @PutMapping("/{id}")
    public Result<OAuthClientAppVO> update(@PathVariable String id,
                                           @Valid @RequestBody OAuthClientAppDTO request) {
        return Result.success(appService.update(id, request, SecurityUtils.current()));
    }

    @Operation(summary = "启用或禁用授权应用", operationId = "setOAuthClientAppEnabled")
    @PutMapping("/{id}/enabled")
    public Result<OAuthClientAppVO> setEnabled(@PathVariable String id,
                                               @RequestBody OAuthClientAppEnabledDTO request) {
        return Result.success(appService.setEnabled(
                id, Boolean.TRUE.equals(request.getEnabled()), SecurityUtils.current()));
    }

    @Operation(summary = "删除授权应用", operationId = "deleteOAuthClientApp")
    @DeleteMapping("/{id}")
    public Result<Map<String, Object>> delete(@PathVariable String id) {
        appService.delete(id);
        return Result.success(Map.of("deleted", true));
    }

    @Operation(summary = "上传授权应用图片", operationId = "uploadOAuthClientAppImage",
            description = "支持 PNG / JPG / JPEG / WEBP / GIF，最大 5 MB；图片 AES-256-GCM 加密后保存到 S3。")
    @PostMapping("/{id}/image")
    public Result<OAuthClientAppVO> uploadImage(@PathVariable String id,
                                                @RequestParam("file") MultipartFile file) {
        return Result.success(appService.uploadImage(id, file, SecurityUtils.current()));
    }

    @Operation(summary = "删除授权应用图片", operationId = "deleteOAuthClientAppImage")
    @DeleteMapping("/{id}/image")
    public Result<OAuthClientAppVO> deleteImage(@PathVariable String id) {
        return Result.success(appService.deleteImage(id, SecurityUtils.current()));
    }
}
