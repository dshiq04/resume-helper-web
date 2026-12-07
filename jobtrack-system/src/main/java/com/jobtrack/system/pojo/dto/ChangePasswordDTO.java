package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "修改密码表单：POST /api/auth/change-password 解密后的明文结构，不作为请求体 schema 出现；"
        + "需同时验证原密码与账号预留的手机号/邮箱，成功后更新 BCrypt 哈希并注销该账号的其余会话")
public class ChangePasswordDTO {

    @Schema(description = "当前登录密码明文，必填；服务端用 BCrypt 比对，错误时返回 400「当前密码不正确」而非 401",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2025")
    @NotBlank(message = "请输入当前密码")
    private String currentPassword;

    @Schema(description = "新密码明文，必填，长度 6-64 字符；不能与当前密码相同，且需与 confirmPassword 一致",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 64, message = "新密码长度需为 6-64 个字符")
    private String newPassword;

    @Schema(description = "确认新密码，必填，必须与 newPassword 完全一致，否则报「两次输入的新密码不一致」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请再次输入新密码")
    private String confirmPassword;

    @Schema(description = "身份验证用的手机号或邮箱，最长 160 字符；需与账号已保存的联系方式匹配，"
            + "账号未设置任何联系方式时无法修改密码", example = "13800001234")
    @Size(max = 160, message = "手机号或邮箱过长")
    private String contact;

    /**
     * 联系方式类型：phone 或 email。旧客户端未传时按手机号/邮箱自动识别。
     */
    @Schema(description = "联系方式类型，选填：phone 手机号 / email 邮箱；留空时服务端按内容自动识别，"
            + "其他取值报「不支持的联系方式类型」", allowableValues = {"phone", "email"}, example = "phone")
    private String contactType;

    @AssertTrue(message = "两次输入的新密码不一致")
    @Schema(hidden = true)
    public boolean isPasswordConfirmed() {
        return newPassword != null && newPassword.equals(confirmPassword);
    }
}
