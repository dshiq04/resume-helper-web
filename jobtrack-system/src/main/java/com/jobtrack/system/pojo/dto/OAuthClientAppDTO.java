package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 创建 / 修改 OAuth 2.1 授权应用请求。
 */
@Data
@Schema(description = "创建或修改授权应用：业务 ID 即 OAuth client_id，名称数组支持多语言")
public class OAuthClientAppDTO {

    @Schema(description = "业务 ID / OAuth client_id，全局唯一，2-64 位字母数字及 _ . -",
            example = "resumetrail-aigc", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请输入业务 ID")
    @Size(max = 64, message = "业务 ID 不能超过 64 个字符")
    private String businessId;

    @Schema(description = "是否启用，默认 true", example = "true")
    private Boolean enabled = true;

    @Schema(description = "多语言名称数组，至少一项", requiredMode = Schema.RequiredMode.REQUIRED)
    @Valid
    @NotEmpty(message = "请至少填写一种语言的名称")
    private List<OAuthClientAppName> names = new ArrayList<>();

    @Schema(description = "允许的回调地址列表（可空，系统会自动加入当前部署域名的统一回调）")
    private List<String> redirectUris = new ArrayList<>();

    @Schema(description = "允许申请的授权范围列表（可空，默认使用系统配置范围）")
    private List<String> scopes = new ArrayList<>();

    @Schema(description = "排序值，越小越靠前", example = "0")
    private Integer sortOrder = 0;

}
