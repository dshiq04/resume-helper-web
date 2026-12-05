package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.PendingEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 日历单元格内的事项摘要：类型决定颜色，名称即事务内容。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "日历事项摘要：月视图单元格里展示的一条日程，只带颜色与标题所需的精简字段")
public class CalendarItemVO {

    @Schema(description = "待处理事项 ID，点开单日详情或编辑时使用", example = "1853216789901234572")
    private String id;

    @Schema(description = "企业名称，即单元格里的日程标题", example = "字节跳动")
    private String companyName;

    @Schema(description = "事项类型，决定单元格条目的颜色：pending 待定 / written 笔试 / interview 面试",
            allowableValues = {"pending", "written", "interview"}, example = "interview")
    private String eventType;

    @Schema(description = "记录来源：pendingEvent 手工事项 / jobFair 招聘会",
            allowableValues = {"pendingEvent", "jobFair"}, accessMode = Schema.AccessMode.READ_ONLY,
            example = "jobFair")
    private String sourceType;

    @Schema(description = "事项起始时间，服务器时区的 ISO-8601（秒为 0 时省略秒位）；"
            + "月视图按它的日期分组，没有起始时间的事项不会出现在日历中",
            example = "2026-12-10T14:30:00")
    private String startAt;

    @Schema(description = "事项终止时间，格式同起始时间；未填写时为空",
            example = "2026-12-10T16:00:00")
    private String endAt;

    public static CalendarItemVO of(PendingEvent event) {
        CalendarItemVO vo = new CalendarItemVO();
        vo.setId(event.getId());
        vo.setCompanyName(event.getCompanyName());
        vo.setEventType(event.getEventType());
        vo.setSourceType(PendingEventVO.SOURCE_PENDING_EVENT);
        vo.setStartAt(event.getStartAt() == null ? null : event.getStartAt().toString());
        vo.setEndAt(event.getEndAt() == null ? null : event.getEndAt().toString());
        return vo;
    }

    /** 招聘会进入日历时统一按「待定」颜色展示，并标记来源以便前端跳转招聘会详情。 */
    public static CalendarItemVO of(JobFair fair) {
        CalendarItemVO vo = new CalendarItemVO();
        vo.setId(fair.getId());
        vo.setCompanyName(fair.getName());
        vo.setEventType("pending");
        vo.setSourceType(PendingEventVO.SOURCE_JOB_FAIR);
        vo.setStartAt(fair.getStartAt() == null ? null : fair.getStartAt().toString());
        vo.setEndAt(fair.getEndAt() == null ? null : fair.getEndAt().toString());
        return vo;
    }

    public static CalendarItemVO of(LocalDateTime startAt, LocalDateTime endAt, PendingEvent event) {
        CalendarItemVO vo = of(event);
        if (vo.getStartAt() == null && startAt != null) {
            vo.setStartAt(startAt.toString());
        }
        if (vo.getEndAt() == null && endAt != null) {
            vo.setEndAt(endAt.toString());
        }
        return vo;
    }
}
