package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.PendingEvent;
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
public class CalendarItemVO {

    private String id;

    private String companyName;

    private String eventType;

    private String startAt;

    private String endAt;

    public static CalendarItemVO of(PendingEvent event) {
        CalendarItemVO vo = new CalendarItemVO();
        vo.setId(event.getId());
        vo.setCompanyName(event.getCompanyName());
        vo.setEventType(event.getEventType());
        vo.setStartAt(event.getStartAt() == null ? null : event.getStartAt().toString());
        vo.setEndAt(event.getEndAt() == null ? null : event.getEndAt().toString());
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
