package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 投递整体更新：必填字段必须提供；选填字段为 null 或空字符串表示清空该字段。
 */
@Data
@Schema(description = "投递整体更新：PUT /api/application/{id} 的请求体。相比新增模型去掉了 appliedAt（投递时间不可改）；"
        + "必填字段必须重新提交，选填字段传 null 或空字符串表示清空并写回 NULL")
public class ApplicationUpdateDTO {

    @Schema(description = "投递类型，必填：spring 春招 / autumn 秋招 / internship 实习 / social 社招，"
            + "服务端统一转小写后校验取值",
            allowableValues = {"spring", "autumn", "internship", "social"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "autumn")
    @NotBlank(message = "请选择投递类型")
    @Pattern(regexp = DomainConstants.CATEGORY_PATTERN, message = "投递类型不存在")
    private String category;

    @Schema(description = "公司名称，必填，去除首尾空格后不能为空，最长 255 字符；整体更新时同样必须携带",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "字节跳动")
    @NotBlank(message = "请输入公司名称")
    @Size(max = 255, message = "公司名称不能超过 255 个字符")
    private String companyName;

    @Schema(description = "投递链接，必填，最长 2048 字符；整体更新提交后原样覆盖数据库中的旧链接",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    @NotBlank(message = "请输入投递链接")
    @Size(max = 2048, message = "投递链接不能超过 2048 个字符")
    private String link;

    @Schema(description = "投递年度，必填正整数；服务端拒绝 0 与负数",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027")
    @NotNull(message = "请选择年度")
    @Positive(message = "年度必须为正整数")
    private Integer year;

    @Schema(description = "岗位名称，选填，最长 255 字符；传 null 或空字符串表示清空（写回 NULL）",
            example = "后端开发工程师")
    @Size(max = 255, message = "岗位名称不能超过 255 个字符")
    private String position;

    @Schema(description = "修改后的投递状态，必填：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰；与库中原值不同时按当前时间更新时间线",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "interview")
    @NotBlank(message = "请选择状态")
    @Pattern(regexp = DomainConstants.STATUS_PATTERN, message = "投递状态不存在")
    private String status;

    @Schema(description = "投递渠道，选填，最长 64 字符；传 null 或空字符串表示清空", example = "内推")
    @Size(max = 64, message = "投递渠道不能超过 64 个字符")
    private String channel;

    @Schema(description = "工作城市，选填，最长 128 字符；传 null 或空字符串表示清空", example = "上海")
    @Size(max = 128, message = "城市不能超过 128 个字符")
    private String city;

    @Schema(description = "薪资范围，选填，最长 128 字符文本；传 null 或空字符串表示清空",
            example = "25k-35k·15 薪")
    @Size(max = 128, message = "薪资范围不能超过 128 个字符")
    private String salary;

    @Schema(description = "联系人，选填，最长 128 字符；传 null 或空字符串表示清空", example = "王女士")
    @Size(max = 128, message = "联系人不能超过 128 个字符")
    private String contact;

    @Schema(description = "联系方式，选填，最长 255 字符；传 null 或空字符串表示清空", example = "hr@example.com")
    @Size(max = 255, message = "联系方式不能超过 255 个字符")
    private String contactInfo;

    @Schema(description = "工作方式，选填，最长 32 字符；传 null 或空字符串表示清空", example = "onsite")
    @Size(max = 32, message = "工作方式不能超过 32 个字符")
    private String workMode;

    @Schema(description = "优先级，选填，最长 16 字符；传 null 或空字符串表示清空", example = "high")
    @Size(max = 16, message = "优先级不能超过 16 个字符")
    private String priority;

    @Schema(description = "当前面试轮次，选填整数；传 null 表示清空", example = "2")
    private Integer interviewRound;

    /** 字符串形式接收，由服务端统一换算到服务器时区。 */
    @Schema(description = "下次跟进时间，选填字符串：支持 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss 和带偏移的 ISO-8601，"
            + "服务端统一换算到服务器时区；传 null 或空字符串表示清空该提醒",
            example = "2026-12-10T14:30:00")
    private String nextActionAt;

    @Schema(description = "备注，选填，最长 2000 字符；传 null 或空字符串表示清空",
            example = "三面负责人偏算法，需准备系统设计")
    @Size(max = 2000, message = "备注不能超过 2000 个字符")
    private String notes;

    @Schema(description = "是否置顶：与其他选填字段不同，null 表示保持原置顶状态（兼容旧客户端不静默取消置顶），"
            + "只有显式提交 true / false 才覆盖",
            allowableValues = {"true", "false"}, example = "true")
    private Boolean pinned;
}
