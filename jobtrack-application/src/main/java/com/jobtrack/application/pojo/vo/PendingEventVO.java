package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.PendingEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 待处理事项视图：额外携带依据服务器时间推导的「状态」。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "待处理事项视图：仪表盘上的一条待定/笔试/面试日程，或由 job_fair 表转换的招聘会；"
        + "被仪表盘聚合、事项分页列表、事项详情与新增/修改接口返回（管理端查看用户数据同样复用）；"
        + "sourceType 区分来源，state 由服务端按当前时间推导")
public class PendingEventVO {

    /** 暂未开始：距起始时间超过 20 分钟。 */
    public static final String STATE_NOT_STARTED = "notStarted";
    /** 即将开始：起始时间在 20 分钟内。 */
    public static final String STATE_COMING_SOON = "comingSoon";
    /** 进行中：当前时间位于起止时间之间。 */
    public static final String STATE_ONGOING = "ongoing";
    /** 已结束：当前时间晚于终止时间。 */
    public static final String STATE_ENDED = "ended";

    /** 来源：pending_events 表中手工维护的待处理事项。 */
    public static final String SOURCE_PENDING_EVENT = "pendingEvent";
    /** 来源：job_fair 表中维护的招聘会。 */
    public static final String SOURCE_JOB_FAIR = "jobFair";

    @Schema(description = "事项编号（雪花算法字符串），修改、删除、查看详情接口都使用它；"
            + "来源为招聘会时即招聘会编号", accessMode = Schema.AccessMode.READ_ONLY,
            example = "1853216789901234567")
    private String id;

    /**
     * 记录来源：pendingEvent 手工事项 / jobFair 招聘会。
     * 招聘会条目只参与展示，修改、删除应回到招聘会管理页处理。
     */
    @Schema(description = "记录来源：pendingEvent 手工维护的待处理事项 / jobFair 招聘会；"
            + "招聘会条目只读，修改与删除请前往招聘会管理页",
            allowableValues = {"pendingEvent", "jobFair"}, accessMode = Schema.AccessMode.READ_ONLY,
            example = "jobFair")
    private String sourceType;

    @Schema(description = "事项关联的公司名称（招聘会条目为招聘会名称），新增时必填，最长 255 字符",
            example = "字节跳动")
    private String companyName;

    @Schema(description = "事项类型：pending 待定 / written 笔试 / interview 面试",
            allowableValues = {"pending", "written", "interview"}, example = "interview")
    private String eventType;

    /** 服务器时间推导的状态：notStarted / comingSoon / ongoing / ended。 */
    @Schema(description = "服务端按当前时间推导的事项状态：notStarted 暂未开始（起止时间缺失，"
            + "或距开始超过 20 分钟）/ comingSoon 即将开始（距开始 20 分钟以内）/ ongoing 进行中"
            + "（当前时间位于起止时间之间）/ ended 已结束（当前时间晚于终止时间）",
            allowableValues = {"notStarted", "comingSoon", "ongoing", "ended"},
            accessMode = Schema.AccessMode.READ_ONLY, example = "comingSoon")
    private String state;

    @Schema(description = "起始时间，服务器时区的 ISO-8601 字符串（不带时区后缀），未设置时为 null",
            example = "2026-12-10T14:30")
    private String startAt;

    @Schema(description = "终止时间，服务器时区的 ISO-8601 字符串（不带时区后缀），必须晚于起始时间",
            example = "2026-12-10T16:00")
    private String endAt;

    @Schema(description = "投递/笔试/面试页面链接，新增时必填，最长 2048 字符",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
    private String link;

    @Schema(description = "备注，选填，最长 2000 字符，空白按 null 处理", example = "带好证件，提前 10 分钟到")
    private String notes;

    /** 携带投递记录编号且类型为笔试/面试时，后端已同步修改投递状态，前端据此提示。 */
    @Schema(description = "本次保存是否同步提升了对应投递的状态：仅新增/修改接口返回，"
            + "事项为笔试/面试且关联了投递编号、优先级高于投递当前状态时才为 true；查询接口为 null",
            accessMode = Schema.AccessMode.READ_ONLY, example = "true")
    private Boolean applicationSynced;

    /** 事项关联的投递记录编号（新增/修改时携带时写入 pending_events.application_id）。 */
    @Schema(description = "关联的投递记录编号：公司搜索联想选中时写入，纯手工输入公司为空；"
            + "笔试/面试事项携带该编号时后端会同步投递状态", example = "1853216789901234560")
    private String applicationId;

    /** 事项关联的状态记录编号（application_changes.id）。 */
    @Schema(description = "关联的状态记录编号（application_changes.id）：新增 / 修改事项同步写入，"
            + "修改事项时同步修改该记录，删除事项时删除该记录", example = "1853216789901234568")
    private String applicationChangeId;

    public static PendingEventVO of(PendingEvent event, LocalDateTime now) {
        PendingEventVO vo = new PendingEventVO();
        vo.setId(event.getId());
        vo.setSourceType(SOURCE_PENDING_EVENT);
        vo.setCompanyName(event.getCompanyName());
        vo.setEventType(event.getEventType());
        vo.setState(stateAt(now, event.getStartAt(), event.getEndAt()));
        vo.setStartAt(event.getStartAt() == null ? null : event.getStartAt().toString());
        vo.setEndAt(event.getEndAt() == null ? null : event.getEndAt().toString());
        vo.setLink(event.getLink());
        vo.setNotes(event.getNotes());
        vo.setApplicationId(event.getApplicationId());
        vo.setApplicationChangeId(event.getApplicationChangeId());
        return vo;
    }

    /**
     * 招聘会转成仪表盘待处理事项：统一归入「待定」页签，保留名称、起止时间与地点备注，
     * 并标记 sourceType=jobFair，前端点击时跳转招聘会详情而不是待处理事项详情。
     */
    public static PendingEventVO ofJobFair(JobFair fair, LocalDateTime now) {
        PendingEventVO vo = new PendingEventVO();
        vo.setId(fair.getId());
        vo.setSourceType(SOURCE_JOB_FAIR);
        vo.setCompanyName(fair.getName());
        vo.setEventType("pending");
        vo.setState(stateAt(now, fair.getStartAt(), fair.getEndAt()));
        vo.setStartAt(fair.getStartAt() == null ? null : fair.getStartAt().toString());
        vo.setEndAt(fair.getEndAt() == null ? null : fair.getEndAt().toString());
        vo.setLink("");
        vo.setNotes(buildJobFairNotes(fair));
        return vo;
    }

    /** 招聘会备注：地点在前，用户备注追加在后。 */
    private static String buildJobFairNotes(JobFair fair) {
        StringBuilder builder = new StringBuilder();
        append(builder, fair.getProvince());
        append(builder, fair.getCity());
        append(builder, fair.getDistrict());
        append(builder, fair.getAddress());
        if (fair.getRemarks() != null && !fair.getRemarks().isBlank()) {
            append(builder, fair.getRemarks().trim());
        }
        return builder.length() == 0 ? null : builder.toString();
    }

    private static void append(StringBuilder builder, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(' ');
        }
        builder.append(value.trim());
    }

    /**
     * 依据服务器时间推导事项状态：暂未开始 / 即将开始（起始前 20 分钟内）/
     * 进行中 / 已结束。
     */
    public static String stateAt(LocalDateTime now, LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt == null || endAt == null) {
            return STATE_NOT_STARTED;
        }
        if (now.isAfter(endAt)) {
            return STATE_ENDED;
        }
        if (!now.isBefore(startAt)) {
            return STATE_ONGOING;
        }
        Duration gap = Duration.between(now, startAt);
        return gap.compareTo(Duration.ofMinutes(20)) <= 0 ? STATE_COMING_SOON : STATE_NOT_STARTED;
    }
}
