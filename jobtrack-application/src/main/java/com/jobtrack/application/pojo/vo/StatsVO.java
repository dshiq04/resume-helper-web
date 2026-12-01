package com.jobtrack.application.pojo.vo;

import lombok.Data;

import java.util.Map;

@Data
public class StatsVO {

    private long total;
    private long resumes;
    private Map<String, Long> byCategory;
    private Map<String, Long> byStatus;
    private Map<String, Map<String, Long>> byCategoryStatus;
    private Map<String, Long> byYear;
    private StuckScreening stuckScreening;
    /** 周投递目标与连续打卡（基于当前时间计算，随仪表盘一起展示）。 */
    private GoalVO goal;

    @Data
    public static class StuckScreening {
        private long count;
        private int averageDays;
        private int maxDays;
    }
}
