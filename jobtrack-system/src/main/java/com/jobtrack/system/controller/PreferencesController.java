package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.system.pojo.dto.PreferencesDTO;
import com.jobtrack.system.pojo.vo.PreferencesVO;
import com.jobtrack.system.service.SettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前账号的偏好设置（按租户存储于 tenant_setting）。
 */
@Tag(name = "系统偏好设置", description = """
        按账号（租户）保存的界面偏好，目前为「闲置自动锁定」开关与时长。
        读取与保存都作用于当前登录账号，不会跨账号生效；配置以键值对形式写入 tenant_setting，
        并经 Redis 缓存加速。""")
@RestController
@RequestMapping("/api/system/preferences")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class PreferencesController {

    private final SettingService settingService;

    @Operation(summary = "读取偏好设置", operationId = "getPreferences", description = """
            读取当前账号的偏好；未设置过时返回默认值（闲置锁定关闭、时长 15 分钟），
            超出 1-240 分钟范围的脏数据也会回落到 15 分钟。""")
    @GetMapping
    public Result<PreferencesVO> get() {
        return Result.success(settingService.preferences());
    }

    @Operation(summary = "保存偏好设置", operationId = "updatePreferences", description = """
            局部更新：字段为 null 表示不改动该项。闲置时长必须在 1-240 分钟之间，否则返回 400。
            保存后立即失效该租户的配置缓存，并回传规范化后的最新值。""")
    @PutMapping
    public Result<PreferencesVO> update(@Valid @RequestBody PreferencesDTO request) {
        return Result.success(settingService.update(request));
    }
}
