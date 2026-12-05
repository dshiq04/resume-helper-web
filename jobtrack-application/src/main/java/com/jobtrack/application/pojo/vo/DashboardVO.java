package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "仪表盘聚合视图：一个接口一次返回问候语、概览计数、待处理事项与日历月视图，"
        + "其中概览与日历取自缓存，时间派生值在返回前按服务器时间重算")
public class DashboardVO {

    /** 服务器当前时间（ISO-8601），前端一切时间判断以此为准。 */
    @Schema(description = "服务器当前时间，服务器时区的 ISO-8601；前端倒计时与事项状态一律以它为准，"
            + "不使用客户端本地时间",
            example = "2026-12-04T09:30:00", accessMode = Schema.AccessMode.READ_ONLY)
    private String serverTime;

    /** 服务器时间推导的问候：morning / noon / evening。 */
    @Schema(description = "按服务器小时数推导的问候语，前端负责翻译：morning 早上（05-11 点）"
            + " / noon 中午（12-17 点） / evening 晚上（其余时段）",
            allowableValues = {"morning", "noon", "evening"}, example = "morning",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String greeting;

    @Schema(description = "服务器今天的日期，格式 yyyy-MM-dd，用于判断概览缓存是否跨天",
            example = "2026-12-04", accessMode = Schema.AccessMode.READ_ONLY)
    private String today;

    @Schema(description = "投递概览计数，取自仪表盘缓存，投递写操作会清理该缓存",
            accessMode = Schema.AccessMode.READ_ONLY)
    private SummaryPart summary;

    @Schema(description = "待处理事项：类型在待定/笔试/面试内、且结束时间在最近 7 天内（未来事项全部保留），"
            + "同时合并 job_fair 表中的招聘会（sourceType=jobFair，归入「待定」），"
            + "按起始时间升序、最多 50 条；状态按服务器时间现算，不受缓存滞后影响",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<PendingEventVO> pending;

    @Schema(description = "日历月视图：month 参数指定月份，未传时为服务器当前月；"
            + "该参数只影响这里返回的月份，不影响待处理事项",
            accessMode = Schema.AccessMode.READ_ONLY)
    private CalendarMonthVO calendar;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "仪表盘概览计数：按招聘类型统计的投递总数与今日投递数")
    public static class SummaryPart {

        /** 各招聘类型投递数量。 */
        @Schema(description = "各招聘类型的投递记录数：键为 spring 春招 / autumn 秋招 / internship 实习 / "
                + "social 社招，按此顺序输出且四类恒有值（无记录时为 0）；"
                + "统计全量台账，不限时间范围、包含已淘汰记录",
                accessMode = Schema.AccessMode.READ_ONLY)
        private Map<String, Long> categoryCounts;

        /** 今天已投递的记录数量（按投递时间统计，不按企业去重）。 */
        @Schema(description = "今日投递数量：applied_at 落在服务器今天零点至次日零点之间的投递记录条数，"
                + "无记录时为 0", example = "3", accessMode = Schema.AccessMode.READ_ONLY)
        private Long todayCount;
    }
}
