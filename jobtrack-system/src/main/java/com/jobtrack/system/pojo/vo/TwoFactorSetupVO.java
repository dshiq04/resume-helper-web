package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "二次验证设置信息：密钥与 otpauth 链接，前端用 Ant Design QRCode 渲染二维码")
public class TwoFactorSetupVO {

    @Schema(description = "Base32 TOTP 密钥，可手动输入认证器；请勿泄露给他人")
    private String secret;

    @Schema(description = "标准 otpauth://totp/... 链接，供认证器扫码识别")
    private String otpauthUrl;

    @Schema(description = "认证器中的账号标签（issuer:account）", example = "ResumeTrail:li_wei")
    private String account;
}
