package com.jobtrack.application.pojo.dto;

import lombok.Data;

/**
 * 周投递目标设置：0 表示未设置（清除目标）。
 */
@Data
public class WeeklyGoalDTO {

    private Integer weeklyGoal;
}
