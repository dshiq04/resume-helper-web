package com.jobtrack.application.pojo.vo;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 统计增强数据：渠道转化率、城市/岗位/薪资分布、周期指标、
 * 周投递目标与连续打卡、届别（年度 × 招聘类型）对比。
 */
@Data
public class EnhancedStatsVO {

    /** 渠道转化：哪个渠道投递 → 面试 → Offer 效率最高。 */
    private List<ChannelStat> channels;

    /** 城市 / 岗位 / 薪资分布（各取 Top 12）。 */
    private Map<String, Long> byCity;
    private Map<String, Long> byPosition;
    private Map<String, Long> bySalary;

    /** 周期指标：平均天数。 */
    private Cycle cycle;

    /** 周投递目标与连续打卡。 */
    private Goal goal;

    /** 届别对比：年度 × 招聘类型。 */
    private List<Cohort> cohorts;

    @Data
    public static class ChannelStat {
        private String channel;
        private long total;
        private long interviews;
        private long offers;
        private double interviewRate;
        private double offerRate;
        private double interviewToOfferRate;
    }

    @Data
    public static class Cycle {
        /** 投递 → 面试 平均天数。 */
        private double appliedToInterview;
        /** 投递 → Offer 平均天数。 */
        private double appliedToOffer;
        /** 面试 → Offer 平均天数。 */
        private double interviewToOffer;
    }

    @Data
    public static class Goal {
        /** 周投递目标（0 表示未设置）。 */
        private int weeklyTarget;
        /** 本周（周一起算）已投递数量。 */
        private long thisWeek;
        /** 本周完成率（未设置目标时为 0）。 */
        private double completionRate;
        /** 连续达标周数（streak）。 */
        private int streakWeeks;
    }

    @Data
    public static class Cohort {
        private int year;
        private String category;
        private long total;
        private long interviews;
        private long offers;
        private double interviewRate;
        private double offerRate;
    }
}
