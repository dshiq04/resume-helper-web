package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 个人资料保存请求，字段全部可选。
 */
@Data
@Schema(description = "个人资料保存：账户设置的完整档案请求体，对应 PUT /api/account/profile "
        + "与管理员的 /api/admin/users/{id}/profile；字段全部选填，传空即清空，不含手机号、邮箱与头像")
public class UserProfileDTO {

    @Schema(description = "真实姓名，选填，最长 64 字符；补签用户协议时作为签署人姓名", example = "李伟")
    @Size(max = 64)
    private String realName;

    @Schema(description = "性别，选填：male 男 / female 女 / other 其他；传空串表示清空",
            allowableValues = {"male", "female", "other"}, example = "male")
    @Size(max = 16)
    @Pattern(regexp = "^(male|female|other)?$", message = "性别取值不正确")
    private String gender;

    @Schema(description = "出生日期，选填，格式 yyyy-MM-dd", example = "1999-05-20")
    private LocalDate birthday;

    @Schema(description = "所在城市，选填，最长 64 字符；协议补签未填地点时以此兜底", example = "上海")
    @Size(max = 64)
    private String location;

    @Schema(description = "生源地或家乡，选填，最长 64 字符", example = "江苏南京")
    @Size(max = 64)
    private String hometown;

    @Schema(description = "个人主页，选填，最长 255 字符", example = "https://liwei.dev")
    @Size(max = 255)
    private String website;

    @Schema(description = "GitHub 用户名或主页，选填，最长 128 字符", example = "liwei-dev")
    @Size(max = 128)
    private String github;

    @Schema(description = "领英主页，选填，最长 128 字符", example = "https://www.linkedin.com/in/liwei")
    @Size(max = 128)
    private String linkedin;

    @Schema(description = "微信号，选填，最长 64 字符", example = "liwei_2026")
    @Size(max = 64)
    private String wechat;

    @Schema(description = "目标岗位，选填，最长 128 字符；仅在个人资料中保存与回显", example = "后端开发工程师")
    @Size(max = 128)
    private String targetPosition;

    @Schema(description = "期望薪资，选填，最长 64 字符，文本形式保存", example = "25k-35k·15 薪")
    @Size(max = 64)
    private String expectedSalary;

    @Schema(description = "期望工作方式，选填：onsite 坐班 / hybrid 混合 / remote 远程；传空串表示清空",
            allowableValues = {"onsite", "hybrid", "remote"}, example = "hybrid")
    @Size(max = 16)
    @Pattern(regexp = "^(onsite|hybrid|remote)?$", message = "工作方式取值不正确")
    private String workMode;

    @Schema(description = "当前求职状态，选填：looking 求职中 / employed 已入职 / student 在校生",
            allowableValues = {"looking", "employed", "student"}, example = "looking")
    @Size(max = 16)
    @Pattern(regexp = "^(looking|employed|student)?$", message = "求职状态取值不正确")
    private String jobStatus;

    @Schema(description = "最快到岗日期，选填，格式 yyyy-MM-dd", example = "2027-01-01")
    private LocalDate availableDate;

    @Schema(description = "毕业院校，选填，最长 128 字符", example = "东南大学")
    @Size(max = 128)
    private String school;

    @Schema(description = "所学专业，选填，最长 128 字符", example = "软件工程")
    @Size(max = 128)
    private String major;

    @Schema(description = "学历层次，选填，最长 32 字符，界面文本值不做枚举校验", example = "本科")
    @Size(max = 32)
    private String degree;

    @Schema(description = "毕业年份，选填，四位年份", example = "2027")
    private Integer graduationYear;

    @Schema(description = "工作年限，选填，单位为年", example = "2")
    private Integer experienceYears;

    @Schema(description = "当前公司，选填，最长 128 字符", example = "字节跳动")
    @Size(max = 128)
    private String currentCompany;

    @Schema(description = "当前职位，选填，最长 128 字符", example = "后端开发工程师")
    @Size(max = 128)
    private String currentTitle;

    @Schema(description = "技能标签，选填，最长 1000 字符，以文本形式保存", example = "Java,Spring Boot,MySQL")
    @Size(max = 1000)
    private String skills;

    @Schema(description = "语言能力，选填，最长 255 字符", example = "英语 CET-6、日语 N2")
    @Size(max = 255)
    private String languages;

    @Schema(description = "个人简介，选填，最长 2000 字符", example = "两年实习经验，主导过校园投递管理工具")
    @Size(max = 2000)
    private String bio;
}
