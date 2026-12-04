package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.service.PublicConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 登录页可读的公共配置。
 */
@Tag(name = "公共配置", description = """
        前后端共享的选项字典与开关，登录页即可读取（permitAll），启用 Redis 时由缓存提供。
        目的是让前端不硬编码业务枚举，投递类型、状态、渠道、上传上限等全部以此接口为准。""")
@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
public class PublicConfigController {

    private final PublicConfigService publicConfigService;

    @Operation(summary = "读取公共配置", operationId = "getPublicConfig", description = """
            登录页即可读取的公共配置，启用 Redis 时由缓存提供。

            返回字段：categories 投递类型（spring / autumn / internship / social）、
            statuses 投递状态（pending / screening / written / interview / offer / rejected）、
            timelineStatuses 时间线展示顺序、channels 常用投递渠道、priorities 优先级
            （high / medium / low）、workModes 工作方式（onsite / hybrid / remote）、
            maxResumeSizeMb 简历单文件大小上限、registrationEnabled 是否开放注册、
            captchaEnabled 是否启用图形验证码、onlineMode 在线会话存储模式。
            整体结果缓存 10 分钟。""")
    @GetMapping
    public Result<Map<String, Object>> config() {
        return Result.success(publicConfigService.config());
    }
}
