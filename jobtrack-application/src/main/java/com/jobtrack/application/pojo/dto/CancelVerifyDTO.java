package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 用户注销 · 身份验证请求：验证保留的手机号或邮箱与密码。
 */
@Data
@Schema(description = "注销身份验证：POST /api/account/cancel/verify 解密 EncryptedFormDTO 密文后得到的业务对象，"
        + "校验账号保留的手机号或邮箱与登录密码")
public class CancelVerifyDTO {

    /** phone / email，留空时按手机号或邮箱自动识别。 */
    @Schema(description = "验证方式，选填：phone 手机号 / email 邮箱；留空时服务端按内容格式自动识别后比对",
            allowableValues = {"phone", "email"}, example = "phone")
    private String contactType;

    @Schema(description = "待验证的手机号或邮箱，必填（去空格后不能为空），必须与账号资料中已保存的一致，"
            + "否则返回「手机号或邮箱与账号不符」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "13800001234")
    @NotBlank(message = "请输入手机号或邮箱")
    private String contact;

    @Schema(description = "登录密码，必填；前端用表单 RSA 公钥加密后随 EncryptedFormDTO 提交，"
            + "服务端解密再与密码哈希比对，不会出现在请求日志或响应中",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "P@ssw0rd123")
    @NotBlank(message = "请输入密码")
    private String password;
}
