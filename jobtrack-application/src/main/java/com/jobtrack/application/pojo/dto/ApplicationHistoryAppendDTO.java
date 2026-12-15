package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 补录投递状态时间线请求。
 */
@Data
@Schema(description = "补录投递状态时间线：POST /api/application/{id}/history 与管理员端对应接口的请求体")
public class ApplicationHistoryAppendDTO {

    @Schema(description = "目标状态，必填", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "interview")
    @NotBlank(message = "目标状态不能为空")
    @Size(max = 32, message = "状态长度不能超过 32 个字符")
    private String status;

    @Schema(description = "到达该状态的时间，选填；留空取服务器当前时间",
            example = "2026-03-01 10:00:00")
    @Size(max = 64, message = "时间长度不能超过 64 个字符")
    private String changedAt;
}
