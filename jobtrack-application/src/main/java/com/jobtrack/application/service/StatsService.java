package com.jobtrack.application.service;

import com.jobtrack.application.pojo.vo.DailyStatsVO;
import com.jobtrack.application.pojo.vo.EnhancedStatsVO;
import com.jobtrack.application.pojo.vo.FunnelVO;
import com.jobtrack.application.pojo.vo.GoalVO;
import com.jobtrack.application.pojo.vo.StatsVO;

/**
 * 投递统计。
 */
public interface StatsService {

    StatsVO stats(String from, String to, Integer year);

    DailyStatsVO daily(String from, String to, Integer year);

    FunnelVO funnel(String from, String to, Integer year);

    /** 统计增强：渠道转化、分布、周期指标、周目标与连续打卡、届别对比。 */
    EnhancedStatsVO enhanced(String from, String to, Integer year);

    /** 查询周投递目标；传入非空数字时先更新再返回。 */
    GoalVO weeklyGoal(Integer target);
}
