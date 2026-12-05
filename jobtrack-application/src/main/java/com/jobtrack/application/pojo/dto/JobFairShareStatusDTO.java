package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 开启 / 关闭招聘会公开链接。
 *
 * <p>requestId 由请求头 X-Request-Id 发送，用于防重复提交。</p>
 */
@Data
@Schema(description = "招聘会公开链接状态：PATCH /api/job-fairs/{id}/share/enabled 的请求体")
public class JobFairShareStatusDTO {

    @Schema(description = "链接是否启用：false 关闭链接，公开页立即失效；true 重新开启",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请选择链接状态")
    private Boolean enabled;
}
