package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "OAuth 2.1 单点登录令牌校验：浏览器扩展提交 JWT 访问令牌换取账号与数据范围")
public class OAuthTokenValidateDTO {

    @Schema(description = "OAuth 2.1 访问令牌（JWT）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "令牌不能为空")
    private String token;
}
