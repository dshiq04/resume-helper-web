package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 用户注销 · 最终确认请求：需要验证码。
 */
@Data
@Schema(description = "注销最终确认：POST /api/account/cancel/confirm 解密 EncryptedFormDTO 密文后得到的业务对象，"
        + "图形验证码、联系方式与密码全部通过后把账号状态改为已注销")
public class CancelConfirmDTO {

    @Schema(description = "图形验证码编号，与 captchaCode 配套；服务端未开启验证码功能（captcha.enabled=false）"
            + "时跳过校验，可不传", example = "c9f1c1c2e6f34a0f9f2b7c1d0e3a5b6c")
    private String captchaId;

    @Schema(description = "用户输入的一次性图形验证码，必填；验证码先于密码校验，避免绕过验证码反复猜测密码",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "7k4d")
    @NotBlank(message = "请输入验证码")
    private String captchaCode;

    /** phone / email，留空时按手机号或邮箱自动识别。 */
    @Schema(description = "验证方式，选填：phone 手机号 / email 邮箱；留空时服务端按内容格式自动识别后比对",
            allowableValues = {"phone", "email"}, example = "phone")
    private String contactType;

    @Schema(description = "注销账号保留的手机号或邮箱，必填，须与账号资料一致；账号两者都未保存时无法完成注销",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "13800001234")
    @NotBlank(message = "请输入手机号或邮箱")
    private String contact;

    @Schema(description = "登录密码，必填；随 EncryptedFormDTO 密文提交、服务端解密后校验，不回显",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "P@ssw0rd123")
    @NotBlank(message = "请输入密码")
    private String password;
}
