package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "登录表单：POST /api/auth/login 解密后的明文结构，不作为请求体 schema 出现；"
        + "服务端依次校验验证码、密码与账号状态，通过后签发 JWT 并建立服务端会话")
public class LoginDTO {

    @Schema(description = "登录用户名，必填；服务端去空格后查询未注销账号，已注销账号视同不存在",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "li_wei")
    @NotBlank(message = "请输入用户名")
    private String username;

    @Schema(description = "登录密码明文，必填；服务端用 BCrypt 与库中哈希比对，不匹配统一返回"
            + "「用户名或密码错误」，避免暴露账号是否存在",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请输入密码")
    private String password;

    @Schema(description = "验证码标识，选填，最长 64 字符；取 GET /api/auth/captcha 返回的 captchaId，"
            + "开启验证码功能时必填", example = "9f3c1b2a4d5e4f6a8b7c0d1e2f3a4b5c")
    @Size(max = 64)
    private String captchaId;

    @Schema(description = "验证码答案，选填，最长 16 字符；字符模式忽略大小写，算术模式填计算结果，"
            + "校验后立即失效不可重填", example = "7")
    @Size(max = 16)
    private String captchaCode;
}
