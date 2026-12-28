package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
@Schema(description = "偏好设置保存：更新当前工作区的界面偏好，对应 PUT /api/system/preferences；"
        + "字段为空表示该项不修改，值写入租户设置表并写穿缓存；主题与语言由前端本地保存，不经过本模型")
public class PreferencesDTO {

    @Schema(description = "是否开启闲置自动锁定：true 超过闲置时长后自动登出 / false 关闭；"
            + "不传表示保持原值，默认关闭", example = "false")
    private Boolean idleLockEnabled;

    @Schema(description = "闲置锁定时长，单位分钟，取值 1-240，默认 15；超出范围报"
            + "「闲置时长需在 1-240 分钟之间」，不传表示保持原值", example = "15")
    @Min(value = 1, message = "闲置时长需在 1-240 分钟之间")
    @Max(value = 240, message = "闲置时长需在 1-240 分钟之间")
    private Integer idleLockMinutes;

    @Schema(description = "是否开启浏览器通知：true 收到新通知时展示浏览器级系统通知 / false 关闭；"
            + "不传表示保持原值，默认关闭", example = "false")
    private Boolean browserNotificationEnabled;
}
