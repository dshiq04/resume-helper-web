package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 启用 / 禁用通知请求。 */
@Data
@Schema(description = "启用或禁用通知：PUT /api/admin/notifications/{id}/enabled 的请求体")
public class NotificationEnabledDTO {

    @Schema(description = "是否启用", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请指定启用状态")
    private Boolean enabled;
}
