package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.PendingEvent;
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
public class PendingEventVO {

    /** 暂未开始：距起始时间超过 20 分钟。 */
    public static final String STATE_NOT_STARTED = "notStarted";
    /** 即将开始：起始时间在 20 分钟内。 */
    public static final String STATE_COMING_SOON = "comingSoon";
    /** 进行中：当前时间位于起止时间之间。 */
    public static final String STATE_ONGOING = "ongoing";
    /** 已结束：当前时间晚于终止时间。 */
    public static final String STATE_ENDED = "ended";

    private String id;

    private String companyName;

    private String eventType;

    /** 服务器时间推导的状态：notStarted / comingSoon / ongoing / ended。 */
    private String state;

    private String startAt;

    private String endAt;

    private String link;

    private String notes;

    /** 携带投递记录编号且类型为笔试/面试时，后端已同步修改投递状态，前端据此提示。 */
    private Boolean applicationSynced;

    /** 事项关联的投递记录编号（新增/修改时携带时写入 pending_events.application_id）。 */
    private String applicationId;

    public static PendingEventVO of(PendingEvent event, LocalDateTime now) {
        PendingEventVO vo = new PendingEventVO();
        vo.setId(event.getId());
        vo.setCompanyName(event.getCompanyName());
        vo.setEventType(event.getEventType());
        vo.setState(stateAt(now, event.getStartAt(), event.getEndAt()));
        vo.setStartAt(event.getStartAt() == null ? null : event.getStartAt().toString());
        vo.setEndAt(event.getEndAt() == null ? null : event.getEndAt().toString());
        vo.setLink(event.getLink());
        vo.setNotes(event.getNotes());
        vo.setApplicationId(event.getApplicationId());
        return vo;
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
