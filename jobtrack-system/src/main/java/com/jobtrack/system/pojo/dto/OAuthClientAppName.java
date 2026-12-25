package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 授权应用多语言名称项。 */
@Data
@Schema(description = "多语言名称项")
public class OAuthClientAppName {

    @Schema(description = "语言标识，如 zh-CN / zh-TW / en / ja / ko / ru",
            example = "zh-CN", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "语言标识不能为空")
    @Size(max = 16)
    private String locale;

    @Schema(description = "该语言下的应用名称", example = "履途 ResumeTrail 织梦机",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "应用名称不能为空")
    @Size(max = 128)
    private String name;
}
