package com.jobtrack.application.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 仪表盘聚合视图：一个接口组装返回。
 *
 * <p>greeting 由服务器时间推导（morning / noon / evening），
 * 前端负责翻译；summary 与 calendar 来自 Spring Cache 缓存。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DashboardVO {

    /** 服务器当前时间（ISO-8601），前端一切时间判断以此为准。 */
    private String serverTime;

    /** 服务器时间推导的问候：morning / noon / evening。 */
    private String greeting;

    private String today;

    private SummaryPart summary;

    private List<PendingEventVO> pending;

    private CalendarMonthVO calendar;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryPart {

        /** 各招聘类型投递数量。 */
        private Map<String, Long> categoryCounts;

        /** 今天已投递的企业数量。 */
        private Long todayCount;
    }
}
