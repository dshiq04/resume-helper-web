package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "启用 / 禁用授权应用请求")
public class OAuthClientAppEnabledDTO {
    @Schema(description = "是否启用", example = "true")
    private Boolean enabled;
}
