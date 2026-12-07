package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 账号的扩展个人信息，与 sys_user 一对一。
 * 所有字段均为选填，由用户在「账户设置 → 个人资料」中维护。
 *
 * <p>updateStrategy = ALWAYS 允许用户把已填写的字段清空，
 * 否则 MyBatis-Plus 默认会忽略 null 字段，导致清空操作无效。</p>
 */
@Data
@TableName("user_profile")
@Schema(description = "个人资料：与 sys_user 一对一的扩展信息，对应 user_profile 表。"
        + "所有字段选填，由用户在账户设置中维护；保存时清空会写回 NULL，手机号与邮箱由联系方式接口单独维护")
public class UserProfile {

    @Schema(description = "资料记录 ID（雪花算法字符串）", example = "1853216789901234586")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "所属租户（工作区）ID，首次保存资料时由登录态写入",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234500")
    private String tenantId;

    @Schema(description = "所属用户 ID，关联 sys_user.id，唯一索引保证一人一条",
            example = "1853216789901234501")
    private String userId;

    @Schema(description = "真实姓名，选填，最长 64 字符；作为协议签署人的默认取值", example = "李伟")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String realName;

    /** male / female / other */
    @Schema(description = "性别，选填，最长 16 字符：male 男 / female 女 / other 其他，"
            + "空字符串视为清空",
            allowableValues = {"male", "female", "other"}, example = "male")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String gender;

    @Schema(description = "出生日期，格式 yyyy-MM-dd", example = "2002-06-01")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate birthday;

    @Schema(description = "手机号，含国家码前缀（如 +8613800000000），最长 32 字符；"
            + "只能通过保存联系方式接口修改，与邮箱至少保留一项用于找回密码验证",
            example = "+8613800001234")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String phone;

    @Schema(description = "邮箱，最长 128 字符；与手机号同由保存联系方式接口写入，"
            + "用于忘记密码时接收验证", example = "li_wei@example.com")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String email;

    @Schema(description = "所在城市，选填，最长 64 字符；作为协议签署地点的默认取值", example = "上海")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String location;

    @Schema(description = "家乡，选填，最长 64 字符", example = "苏州")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String hometown;

    @Schema(description = "个人主页或作品集链接，选填，最长 255 字符", example = "https://liwei.dev")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String website;

    @Schema(description = "GitHub 用户名或主页，选填，最长 128 字符", example = "liwei-dev")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String github;

    @Schema(description = "LinkedIn 主页，选填，最长 128 字符", example = "in/liwei")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String linkedin;

    @Schema(description = "微信号，选填，最长 64 字符", example = "liwei_2026")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String wechat;

    @Schema(description = "目标岗位，选填，最长 128 字符", example = "后端开发工程师")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String targetPosition;

    @Schema(description = "期望薪资，选填，最长 64 字符，文本形式保存", example = "25k-35k·15 薪")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String expectedSalary;

    /** onsite / hybrid / remote */
    @Schema(description = "期望工作方式，选填，最长 16 字符：onsite 驻场 / hybrid 混合 / remote 远程",
            allowableValues = {"onsite", "hybrid", "remote"}, example = "hybrid")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String workMode;

    /** looking / employed / student */
    @Schema(description = "求职状态，选填，最长 16 字符：looking 求职中 / employed 在职 "
            + "/ student 学生",
            allowableValues = {"looking", "employed", "student"}, example = "student")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String jobStatus;

    @Schema(description = "最早可到岗日期，格式 yyyy-MM-dd", example = "2027-07-01")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate availableDate;

    @Schema(description = "毕业院校，选填，最长 128 字符", example = "华东师范大学")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String school;

    @Schema(description = "专业，选填，最长 128 字符", example = "软件工程")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String major;

    @Schema(description = "学历，选填，最长 32 字符；服务端不校验取值，由界面填写，如本科、硕士",
            example = "本科")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String degree;

    @Schema(description = "毕业年份，例如 2027；用于推算应届届别", example = "2027")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer graduationYear;

    @Schema(description = "工作年限，单位年，整数", example = "2")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer experienceYears;

    @Schema(description = "当前公司，选填，最长 128 字符", example = "某某科技有限公司")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String currentCompany;

    @Schema(description = "当前职位，选填，最长 128 字符", example = "Java 开发工程师")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String currentTitle;

    @Schema(description = "技能描述，选填，最长 1000 字符的自由文本，服务端不解析其结构",
            example = "Java、Spring Boot、MySQL、Redis")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String skills;

    @Schema(description = "语言能力描述，选填，最长 255 字符的自由文本，服务端不解析其结构",
            example = "CET-6、可英文面试")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String languages;

    @Schema(description = "个人简介，选填，最长 2000 字符", example = "两年后端实习经验，熟悉分布式基础组件")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String bio;

    /** 头像地址，当前版本仅预留。 */
    @Schema(description = "头像在对象存储中的键（形如 avatars/{tenantId}/{userId}-{时间戳}.{扩展名}），"
            + "只能由上传头像接口写入；接口返回前会换算成可访问的头像地址，存储键本身不直接下发",
            example = "avatars/1853216789901234500/1853216789901234501-1764900000000.png",
            accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String avatarUrl;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-03-18T21:05:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次保存资料自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T08:20:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
