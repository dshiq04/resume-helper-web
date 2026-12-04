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
 * 新增投递。只有公司名称与投递链接必填，其余字段都是可选项。
 */
@Data
@Schema(description = "新增投递：POST /api/applications 的请求体，管理员代建投递与 Excel 导入也复用该模型；"
        + "只有投递类型、公司名称、投递链接、状态、年度必填，其余字段选填")
public class ApplicationDTO {

    @Schema(description = "投递类型，必填：spring 春招 / autumn 秋招 / internship 实习 / social 社招，"
            + "服务端统一转小写后校验取值",
            allowableValues = {"spring", "autumn", "internship", "social"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "autumn")
    @NotBlank(message = "请选择投递类型")
    @Pattern(regexp = DomainConstants.CATEGORY_PATTERN, message = "投递类型不存在")
    private String category;

    @Schema(description = "公司名称，必填，去除首尾空格后不能为空，最长 255 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "字节跳动")
    @NotBlank(message = "请输入公司名称")
    @Size(max = 255, message = "公司名称不能超过 255 个字符")
    private String companyName;

    @Schema(description = "投递链接，必填，最长 2048 字符；服务端原样保存，不会自动补全 http/https 前缀",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    @NotBlank(message = "请输入投递链接")
    @Size(max = 2048, message = "投递链接不能超过 2048 个字符")
    private String link;

    @Schema(description = "投递所属年度，必填正整数；服务端拒绝 0 与负数，用于跨年度查看春招/秋招记录",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027")
    @NotNull(message = "请选择年度")
    @Positive(message = "年度必须为正整数")
    private Integer year;

    @Schema(description = "岗位名称，选填，最长 255 字符；留空按 NULL 保存", example = "后端开发工程师")
    @Size(max = 255, message = "岗位名称不能超过 255 个字符")
    private String position;

    @Schema(description = "新增时的投递状态，必填：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰；服务端固定先写入 pending 再记录该状态构成时间线",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "screening")
    @NotBlank(message = "请选择状态")
    @Pattern(regexp = DomainConstants.STATUS_PATTERN, message = "投递状态不存在")
    private String status;

    @Schema(description = "投递渠道，选填，最长 64 字符（官网、内推、宣讲会等），可用于列表筛选", example = "内推")
    @Size(max = 64, message = "投递渠道不能超过 64 个字符")
    private String channel;

    @Schema(description = "工作城市，选填，最长 128 字符", example = "上海")
    @Size(max = 128, message = "城市不能超过 128 个字符")
    private String city;

    @Schema(description = "薪资范围，选填，最长 128 字符，按文本原样保存", example = "25k-35k·15 薪")
    @Size(max = 128, message = "薪资范围不能超过 128 个字符")
    private String salary;

    @Schema(description = "联系人，选填，最长 128 字符", example = "王女士")
    @Size(max = 128, message = "联系人不能超过 128 个字符")
    private String contact;

    @Schema(description = "联系方式，选填，最长 255 字符（邮箱、手机号或微信）", example = "hr@example.com")
    @Size(max = 255, message = "联系方式不能超过 255 个字符")
    private String contactInfo;

    @Schema(description = "工作方式，选填，最长 32 字符（onsite / 远程 / 混合等界面值）", example = "onsite")
    @Size(max = 32, message = "工作方式不能超过 32 个字符")
    private String workMode;

    @Schema(description = "优先级，选填，最长 16 字符，用于列表排序与筛选", example = "high")
    @Size(max = 16, message = "优先级不能超过 16 个字符")
    private String priority;

    @Schema(description = "当前面试轮次，选填整数，原样保存", example = "2")
    private Integer interviewRound;

    /**
     * 字符串形式接收，由服务端用 FlexibleTimes 解析。
     * 这样既接受本地墙上时间，也接受带 Z / +08:00 的 ISO 时间并换算到服务器时区。
     */
    @Schema(description = "下次跟进时间，选填字符串：支持 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss 和带偏移的 ISO-8601，"
            + "由服务端统一换算到服务器时区；留空表示不设提醒，到期后仪表盘生成待处理事项",
            example = "2026-12-10T14:30:00")
    private String nextActionAt;

    @Schema(description = "备注，选填，最长 2000 字符", example = "三面负责人偏算法，需准备系统设计")
    @Size(max = 2000, message = "备注不能超过 2000 个字符")
    private String notes;

    @Schema(description = "是否置顶，选填；null 或 false 都按未置顶落库", example = "false")
    private Boolean pinned;

    /** 导入时指定投递时间，普通新增留空即可。 */
    @Schema(description = "投递时间，选填字符串，格式同 nextActionAt；留空时服务端取当前时间，"
            + "Excel 导入用该字段回填历史投递时间并在年度留空时据此补全",
            example = "2026-09-15T10:00:00")
    private String appliedAt;
}
