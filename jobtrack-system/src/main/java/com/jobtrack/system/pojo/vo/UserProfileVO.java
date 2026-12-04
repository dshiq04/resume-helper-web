package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Schema(description = "个人资料：user_profile 表的展示模型，字段全部选填，"
        + "由账户设置的资料、联系方式、头像上传接口与管理端代成员维护资料的接口返回")
public class UserProfileVO {

    @Schema(description = "档案归属的用户 ID；用户从未填过资料时服务端只返回该字段，其余为空",
            example = "1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String userId;

    @Schema(description = "真实姓名，选填，最长 64 字符；签署用户协议时默认作为签署人姓名",
            example = "李伟", accessMode = Schema.AccessMode.READ_ONLY)
    private String realName;

    @Schema(description = "性别：male 男 / female 女 / other 其他，选填，最长 16 字符；清空时写回 NULL",
            allowableValues = {"male", "female", "other"}, example = "male",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String gender;

    @Schema(description = "出生日期，格式 yyyy-MM-dd，选填", example = "1999-07-15",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDate birthday;

    @Schema(description = "手机号，服务端保存为「国家区号+号码」的完整形式（如 +8613800138000）；"
            + "与其他账号重复时拒绝保存，改密和找回密码用它验证身份", example = "+8613800138000",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String phone;

    @Schema(description = "邮箱，全局唯一（已注销账号除外）；与手机号至少保留一项，"
            + "用于修改密码时验证身份", example = "liwei@example.com",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String email;

    @Schema(description = "所在城市，选填，最长 64 字符；签署协议时用作默认签署地点",
            example = "上海", accessMode = Schema.AccessMode.READ_ONLY)
    private String location;

    @Schema(description = "家乡/生源地，选填，最长 64 字符", example = "江苏南京",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String hometown;

    @Schema(description = "个人主页链接，选填，最长 255 字符", example = "https://liwei.dev",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String website;

    @Schema(description = "GitHub 主页或用户名，选填，最长 128 字符", example = "https://github.com/liwei",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String github;

    @Schema(description = "领英主页，选填，最长 128 字符", example = "https://www.linkedin.com/in/liwei",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String linkedin;

    @Schema(description = "微信号，选填，最长 64 字符", example = "liwei_dev",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String wechat;

    @Schema(description = "目标岗位，选填，最长 128 字符", example = "后端开发工程师",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String targetPosition;

    @Schema(description = "期望薪资，文本形式保存，选填，最长 64 字符", example = "25k-35k·15 薪",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String expectedSalary;

    @Schema(description = "期望工作方式：onsite 到岗 / hybrid 混合 / remote 远程，选填，最长 16 字符",
            allowableValues = {"onsite", "hybrid", "remote"}, example = "hybrid",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String workMode;

    @Schema(description = "当前求职状态：looking 求职中 / employed 在职 / student 在校生，"
            + "选填，最长 16 字符", allowableValues = {"looking", "employed", "student"},
            example = "looking", accessMode = Schema.AccessMode.READ_ONLY)
    private String jobStatus;

    @Schema(description = "最早到岗日期，格式 yyyy-MM-dd，选填", example = "2027-07-01",
            accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDate availableDate;

    @Schema(description = "毕业院校，选填，最长 128 字符", example = "南京大学",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String school;

    @Schema(description = "所学专业，选填，最长 128 字符", example = "软件工程",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String major;

    @Schema(description = "学历，界面自由文本（如 大专、本科、硕士），选填，最长 32 字符",
            example = "硕士", accessMode = Schema.AccessMode.READ_ONLY)
    private String degree;

    @Schema(description = "毕业年份，用于校招场景判断届别，选填", example = "2027",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Integer graduationYear;

    @Schema(description = "工作年限，单位年，选填", example = "2", accessMode = Schema.AccessMode.READ_ONLY)
    private Integer experienceYears;

    @Schema(description = "当前或最近所在公司，选填，最长 128 字符", example = "字节跳动",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String currentCompany;

    @Schema(description = "当前或最近职位，选填，最长 128 字符", example = "后端开发工程师",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String currentTitle;

    @Schema(description = "技能标签，自由文本（多个技能由用户自行用逗号或换行分隔），最长 1000 字符",
            example = "Java,Spring Boot,MySQL,Redis", accessMode = Schema.AccessMode.READ_ONLY)
    private String skills;

    @Schema(description = "语言能力，自由文本，选填，最长 255 字符", example = "英语 CET-6",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String languages;

    @Schema(description = "个人简介，自由文本，最长 2000 字符", example = "三年后端经验，主攻高并发服务治理",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String bio;

    @Schema(description = "头像访问地址：由服务端把存储 key 换算成对象存储公共 URL，"
            + "S3 不可用时回退为 /api/avatar/{userId}，未设置头像时为 null；只能通过头像上传接口修改",
            example = "/api/avatar/1853216789901234567", accessMode = Schema.AccessMode.READ_ONLY)
    private String avatarUrl;

    @Schema(description = "资料最后修改时间，由 MyBatis-Plus 每次更新自动刷新",
            example = "2026-12-01T08:20:00", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime updatedAt;
}
