package com.jobtrack.application.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 周投递目标与连续打卡（仪表盘与统计页共用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class GoalVO {

    /** 周投递目标（0 表示未设置）。 */
    private int weeklyTarget;

    /** 本周（周一起算）已投递数量。 */
    private long thisWeek;

    /** 本周完成率。 */
    private double completionRate;

    /** 连续达标周数。 */
    private int streakWeeks;
}
