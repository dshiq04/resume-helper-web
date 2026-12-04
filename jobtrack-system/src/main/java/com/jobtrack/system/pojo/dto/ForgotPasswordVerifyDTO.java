package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 忘记密码 · 第一步：验证用户名和手机号/邮箱。
 */
@Data
@Schema(description = "找回密码验证表单：POST /api/auth/forgot-password/verify 解密后的明文结构，"
        + "不作为请求体 schema 出现；只校验用户名与账号预留的手机号/邮箱是否匹配，不修改密码，封禁账号直接拒绝")
public class ForgotPasswordVerifyDTO {

    @Schema(description = "账号用户名，必填；服务端去空格后按未注销账号查询，不存在或已封禁时拒绝",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "li_wei")
    @NotBlank(message = "请输入用户名")
    private String username;

    /** phone / email，留空时按手机号或邮箱自动识别。 */
    @Schema(description = "联系方式类型，选填：phone 手机号 / email 邮箱；留空时服务端按内容自动识别",
            allowableValues = {"phone", "email"}, example = "phone")
    private String contactType;

    @Schema(description = "注册时保留的手机号或邮箱，必填；校验格式后与账号资料比对，不一致报「手机号或邮箱与账号不符」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "13800001234")
    @NotBlank(message = "请输入手机号或邮箱")
    private String contact;
}
