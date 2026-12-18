package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 仪表盘待处理事项：待定 / 笔试 / 面试的一条日程。
 *
 * <p>必填字段为企业名称、类型、起始与终止时间、链接，备注可选；
 * 「状态」（暂未开始 / 即将开始 / 进行中 / 已结束）由服务器时间
 * 对照起止时间推导，不落库。</p>
 *
 * <p>防重复提交的请求标识由请求头 {@code X-Request-Id} 携带，
 * 统一记录在 {@code request_record} 表，业务表不再保存请求 ID 列。</p>
 */
@Data
@TableName("pending_events")
@Schema(description = "待处理事项：仪表盘上的一条待定 / 笔试 / 面试日程，对应 pending_events 表。"
        + "企业名称、类型、起止时间与链接必填，事项状态由服务器时间推导且不落库")
public class PendingEvent {

    @Schema(description = "事项 ID（雪花算法字符串），修改与删除事项时使用", example = "1853216789901234573")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "企业名称，必填，最长 255 字符", example = "字节跳动")
    private String companyName;

    /** 事项类型：pending 待定 / written 笔试 / interview 面试。 */
    @Schema(description = "事项类型：pending 待定 / written 笔试 / interview 面试；"
            + "为 written 或 interview 且关联投递时会同步推进投递状态",
            allowableValues = {"pending", "written", "interview"}, example = "interview")
    private String eventType;

    @Schema(description = "事项开始时间，必填，服务器时区的 ISO-8601；修改时清空会写回 NULL",
            example = "2026-12-10T14:00:00")
    @TableField(value = "start_at", updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime startAt;

    @Schema(description = "事项结束时间，必填且必须晚于开始时间，服务器时区的 ISO-8601",
            example = "2026-12-10T15:30:00")
    @TableField(value = "end_at", updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime endAt;

    @Schema(description = "日程链接，必填，最长 2048 字符（面试会议或笔试入口地址）",
            example = "https://example.com/interview/room/abc")
    private String link;

    @Schema(description = "备注，选填，最长 2000 字符；清空时写回 NULL", example = "三面负责人偏算法")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String notes;

    /** 关联的投递记录编号：公司搜索选中投递时写入，纯手工输入为空。 */
    @Schema(description = "关联的投递记录 ID：通过公司联想选中已有投递时写入，纯手工输入为空",
            example = "1853216789901234567")
    @TableField(value = "application_id", updateStrategy = FieldStrategy.ALWAYS)
    private String applicationId;

    /** 关联的投递记录（application_changes）编号：新增事项时写入，修改同步修改该记录，删除时删除该记录。 */
    @Schema(description = "关联的状态记录 ID（application_changes.id）：新增 / 修改事项同步状态时写入，"
            + "修改事项时同步修改该记录，删除事项时删除该记录", example = "1853216789901234568")
    @TableField(value = "application_change_id", updateStrategy = FieldStrategy.ALWAYS)
    private String applicationChangeId;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-02T20:10:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 依据服务器时间推导的事项状态，查询后计算，不落库。 */
    @Schema(description = "依据服务器时间推导的事项状态：notStarted 暂未开始 / comingSoon 即将开始"
            + "（起始前 20 分钟内）/ ongoing 进行中 / ended 已结束；不落库，对外由事项视图返回",
            allowableValues = {"notStarted", "comingSoon", "ongoing", "ended"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "comingSoon")
    @TableField(exist = false)
    private String state;
}
