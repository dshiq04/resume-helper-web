package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "登录第二步：密码校验通过后，用短期 mfaTicket 与 TOTP 动态验证码换取正式令牌")
public class LoginTotpDTO {

    @Schema(description = "第一步登录返回的短期验证票据，有效期 5 分钟", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "验证票据不能为空")
    private String ticket;

    @Schema(description = "认证器中显示的 6 位动态验证码", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "123456")
    @NotBlank(message = "请输入动态验证码")
    @Size(max = 16)
    private String code;
}
