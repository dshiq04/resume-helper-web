package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "注册表单：POST /api/auth/register 解密后的明文结构，不作为请求体 schema 出现；"
        + "一个账号即一个独立工作区，用户名与手机号/邮箱全局唯一，须同意用户协议，注册成功直接返回登录态")
public class RegisterDTO {

    @Schema(description = "登录用户名，必填，3-32 位，仅限字母、数字、下划线、点和短横线；"
            + "未注销账号间唯一，系统保留的管理员用户名不可注册",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "li_wei")
    @NotBlank(message = "请输入用户名")
    @Pattern(regexp = "^[A-Za-z0-9_.-]{3,32}$",
            message = "用户名只能包含字母、数字、下划线、点和短横线，长度 3-32 位")
    private String username;

    @Schema(description = "登录密码明文，必填，长度 6-64 字符；服务端用 BCrypt 加盐哈希后入库，不保存明文",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 64, message = "密码长度需为 6-64 个字符")
    private String password;

    @Schema(description = "确认密码，必填，必须与 password 完全一致，否则报「两次输入的密码不一致」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ResumeTrail@2026")
    @NotBlank(message = "请再次输入密码")
    private String confirmPassword;

    @Schema(description = "界面显示昵称，必填，最长 64 字符；留空时服务端回退为用户名",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "李伟")
    @NotBlank(message = "请输入昵称")
    @Size(max = 64, message = "昵称不能超过 64 个字符")
    private String displayName;

    @Schema(description = "新建工作区名称，必填，最长 64 字符；留空时按「用户名 的工作区」自动生成",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "李伟 的工作区")
    @NotBlank(message = "请输入工作区名称")
    @Size(max = 64, message = "工作区名称不能超过 64 个字符")
    private String tenantName;

    @Schema(description = "验证码标识，选填，最长 64 字符；取 GET /api/auth/captcha 返回的 captchaId，"
            + "开启验证码功能时必填", example = "9f3c1b2a4d5e4f6a8b7c0d1e2f3a4b5c")
    @Size(max = 64)
    private String captchaId;

    @Schema(description = "验证码答案，选填，最长 16 字符；字符模式忽略大小写，算术模式填计算结果，"
            + "校验后立即失效", example = "7")
    @Size(max = 16)
    private String captchaCode;

    @Schema(description = "手机号国家区号，选填，最长 8 字符，如 +86；未带 + 号时自动补全，"
            + "与 phone 拼成完整号码入库", example = "+86")
    @Size(max = 8, message = "国家/地区号过长")
    private String countryCode;

    /**
     * 联系方式类型：phone 或 email。注册时手机号与邮箱二选一。
     */
    @Schema(description = "注册方式，选填：phone 只提交手机号（邮箱被忽略）/ email 只提交邮箱（手机号被忽略）；"
            + "两者至少要填一项，其他取值报「不支持的联系方式类型」",
            allowableValues = {"phone", "email"}, example = "phone")
    @Pattern(regexp = "^$|phone|email", message = "不支持的联系方式类型")
    private String contactType;

    @Schema(description = "手机号，contactType=phone 时必填，5-15 位数字；服务端去分隔符并与区号拼接后，"
            + "再按纯数字 6-15 位复验，且不能被未注销账号占用", example = "13800001234")
    @Pattern(regexp = "^$|\\d{5,15}$", message = "请输入正确的手机号")
    private String phone;

    @Schema(description = "邮箱，contactType=email 时必填，最长 128 字符；需符合邮箱格式，"
            + "且不能被未注销账号占用", example = "liwei@example.com")
    @Email(message = "请输入正确的邮箱地址")
    @Size(max = 128, message = "邮箱过长")
    private String email;

    @Schema(description = "是否已阅读并同意用户协议，必须为 true；false 或缺失时返回「请先阅读并同意用户协议」",
            requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"true"}, example = "true")
    @AssertTrue(message = "请先阅读并同意用户协议")
    private Boolean agreementAccepted;

    /** 注册时界面语言，用于记录用户协议的签署语言。 */
    @Schema(description = "注册时的界面语言，选填，用于记录用户协议的签署语言；非法值兜底为 zh-CN",
            allowableValues = {"zh-CN", "zh-TW", "en", "ja", "ko", "ru"}, example = "zh-CN")
    @Pattern(regexp = "^$|zh-CN|zh-TW|en|ja|ko|ru", message = "不支持的签署语言")
    private String agreementLanguage;

    /** 注册时浏览器时区，作为签署地点的兜底信息。 */
    @Schema(description = "注册时浏览器的 IANA 时区标识，选填，最长 64 字符；作为协议签署地点的兜底信息",
            example = "Asia/Shanghai")
    @Size(max = 64)
    private String agreementTimezone;

    @AssertTrue(message = "两次输入的密码不一致")
    @Schema(hidden = true)
    public boolean isPasswordConfirmed() {
        return password != null && password.equals(confirmPassword);
    }
}
