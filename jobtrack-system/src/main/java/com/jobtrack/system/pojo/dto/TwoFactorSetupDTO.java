package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 生成二次验证密钥前的密码校验表单。
 *
 * <p>前端用 RSA 公钥加密后随 EncryptedFormDTO 提交，服务端解密后
 * 校验当前账号的登录密码，通过后才生成 TOTP 密钥与二维码。</p>
 */
@Data
@Schema(description = "生成二次验证密钥：POST /api/account/2fa/setup 解密 EncryptedFormDTO 密文后得到的业务对象，"
        + "校验当前账号登录密码通过后才生成密钥与二维码")
public class TwoFactorSetupDTO {

    @Schema(description = "当前账号的登录密码，必填；服务端与密码哈希比对，错误时拒绝生成密钥",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2025")
    @NotBlank(message = "请输入登录密码")
    @Size(max = 128, message = "登录密码过长")
    private String password;
}
