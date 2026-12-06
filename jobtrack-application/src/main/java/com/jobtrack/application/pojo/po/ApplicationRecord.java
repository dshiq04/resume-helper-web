package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一条投递记录。
 *
 * <p>必填字段只有公司名称与投递链接，其余信息按需填写；
 * 因此表中大部分列都允许为空，界面也不会把它们标成必填项。</p>
 *
 * <p>选填字段声明 updateStrategy = ALWAYS：编辑投递时用户清空某个字段
 * （请求中为 null / 空字符串）必须真正写回 NULL。MyBatis-Plus 默认的
 * NOT_NULL 策略会跳过 null 字段，导致清空操作被静默丢弃。</p>
 */
@Data
@TableName("applications")
@Schema(description = "投递记录：一条求职投递台账，对应 applications 表。"
        + "只有公司名称与投递链接必填，其余字段可为空；同时作为投递详情、列表与导入导出的返回模型")
public class ApplicationRecord {

    @Schema(description = "投递记录 ID（雪花算法字符串），后续修改、删除、生成分享链接都使用它",
            example = "1853216789901234567")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 前端生成的唯一请求标识，数据库唯一索引用于防止重复提交。 */
    @JsonIgnore
    @TableField("request_id")
    private String requestId;

    @Schema(description = "投递类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
            allowableValues = {"spring", "autumn", "internship", "social"}, example = "autumn")
    private String category;

    @Schema(description = "公司名称，必填，最长 255 字符", example = "字节跳动")
    private String companyName;

    @Schema(description = "投递链接，必填，最长 2048 字符；浏览器扩展收录时即为当前招聘页地址",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    private String link;

    @Schema(description = "岗位名称，选填，最长 255 字符；清空时写回 NULL", example = "后端开发工程师")
    @TableField(value = "job_title", updateStrategy = FieldStrategy.ALWAYS)
    private String position;

    @Schema(description = "当前投递状态：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            example = "interview")
    private String status;

    /** 投递所属年度，用于跨年度查看春招/秋招记录。 */
    @Schema(description = "投递所属年度，用于跨年度归档与筛选春招/秋招记录", example = "2027")
    @TableField("apply_year")
    @JsonProperty("year")
    private Integer applyYear;

    @Schema(description = "投递渠道，选填，最长 64 字符（官网、内推、宣讲会等）", example = "内推")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String channel;

    @Schema(description = "工作城市，选填，最长 128 字符", example = "上海")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String city;

    @Schema(description = "薪资范围，选填，最长 128 字符，文本形式保存", example = "25k-35k·15 薪")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String salary;

    @Schema(description = "联系人，选填，最长 128 字符", example = "王女士")
    @TableField(value = "contact_name", updateStrategy = FieldStrategy.ALWAYS)
    private String contact;

    @Schema(description = "联系方式，选填，最长 255 字符（邮箱、手机号或微信）", example = "hr@example.com")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String contactInfo;

    @Schema(description = "工作方式，选填，最长 32 字符（onsite / 远程 / 混合等界面值）", example = "onsite")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String workMode;

    @Schema(description = "优先级，选填，最长 16 字符，用于列表排序与筛选", example = "high")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String priority;

    @Schema(description = "当前面试轮次，选填", example = "2")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer interviewRound;

    @Schema(description = "下次跟进时间，服务器时区的 ISO-8601；到期后会在仪表盘生成待处理事项",
            example = "2026-12-10T14:30:00")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime nextActionAt;

    @Schema(description = "备注，选填，最长 2000 字符", example = "三面负责人偏算法，需准备系统设计")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String notes;

    @Schema(description = "是否置顶，置顶记录在列表中优先展示", example = "false")
    private Boolean pinned;

    @Schema(description = "投递时间（首次投递/导入时指定的时间），服务器时区的 ISO-8601",
            example = "2026-09-15T10:00:00")
    private LocalDateTime appliedAt;

    @Schema(description = "创建时间，由 MyBatis-Plus 自动填充", example = "2026-09-15T10:00:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新", example = "2026-12-01T08:20:00",
            accessMode = Schema.AccessMode.READ_ONLY)
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 当前状态已持续天数，查询后计算，不落库。 */
    @Schema(description = "当前状态已持续天数：查询后按投递时间线计算，不落库", example = "5")
    @TableField(exist = false)
    private Integer statusDays;

    /** 停留在初筛的天数，仅当前状态为初筛时有值。 */
    @Schema(description = "停留在初筛的天数，仅当前状态为 screening 时有值，用于「初筛卡住」提醒",
            example = "7")
    @TableField(exist = false)
    private Integer screeningDays;
}
