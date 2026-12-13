package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 忘记密码 · 第二步：重置密码。
 */
@Data
@Schema(description = "找回密码重置表单：POST /api/auth/forgot-password/reset 解密后的明文结构，不作为请求体 schema "
        + "出现；重新校验用户名与联系方式后写入新的 BCrypt 哈希，并同步注销该账号的全部登录令牌")
public class ForgotPasswordResetDTO {

    @Schema(description = "账号用户名，必填；服务端去空格后按未注销账号查询，封禁账号拒绝自助重置",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "li_wei")
    @NotBlank(message = "请输入用户名")
    private String username;

    /** phone / email，留空时按手机号或邮箱自动识别。 */
    @Schema(description = "联系方式类型，选填：phone 手机号 / email 邮箱；留空时服务端按内容自动识别",
            allowableValues = {"phone", "email"}, example = "phone")
    private String contactType;

    @Schema(description = "注册时保留的手机号或邮箱，必填；需与账号资料匹配，未设置联系方式的账号无法自助找回",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "13800001234")
    @NotBlank(message = "请输入手机号或邮箱")
    private String contact;

    @Schema(description = "新密码明文，必填，长度 6-18 字符；需与 confirmPassword 一致，否则报「两次输入的密码不一致」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 18, message = "新密码长度需为 6-18 个字符")
    private String newPassword;

    @Schema(description = "确认新密码，必填，必须与 newPassword 完全一致",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请再次输入新密码")
    private String confirmPassword;
}
