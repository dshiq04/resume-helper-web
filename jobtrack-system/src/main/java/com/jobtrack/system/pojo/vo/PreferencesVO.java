package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "工作区偏好设置：读取 tenant_setting 表算出的界面偏好，"
        + "由 GET/PUT /api/system/preferences 返回，作用域为当前租户")
public class PreferencesVO {

    @Schema(description = "是否启用闲置自动锁定，来自配置项 preferences.idleLockEnabled，"
            + "未配置时服务端按 false 返回", example = "false", accessMode = Schema.AccessMode.READ_ONLY)
    private boolean idleLockEnabled;

    @Schema(description = "闲置多少分钟后自动锁定，来自 preferences.idleLockMinutes，"
            + "合法范围 1-240；未配置或越界时服务端回退为 15", example = "15",
            accessMode = Schema.AccessMode.READ_ONLY)
    private int idleLockMinutes;

    @Schema(description = "是否开启浏览器级系统通知，来自配置项 preferences.browserNotificationEnabled，"
            + "未配置时服务端按 false 返回", example = "false", accessMode = Schema.AccessMode.READ_ONLY)
    private boolean browserNotificationEnabled;
}
