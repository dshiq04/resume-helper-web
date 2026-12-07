package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 周投递目标设置：0 表示未设置（清除目标）。
 */
@Data
@Schema(description = "周投递目标设置：PUT /api/stats/goal 的请求体，请求体可整体省略表示只查询当前打卡状态")
public class WeeklyGoalDTO {

    @Schema(description = "本周目标投递数，取值 0-500；0 表示清除目标，服务端按服务器时间的周一 00:00 起算完成数",
            example = "10")
    private Integer weeklyGoal;
}
