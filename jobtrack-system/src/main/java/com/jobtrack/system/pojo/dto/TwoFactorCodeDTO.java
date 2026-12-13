package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "二次验证动态验证码：开启、关闭、测试 TOTP 时提交")
public class TwoFactorCodeDTO {

    @Schema(description = "认证器中显示的 6 位动态验证码", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "123456")
    @NotBlank(message = "请输入动态验证码")
    @Size(max = 16)
    private String code;
}
