package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 周投递目标与连续打卡（仪表盘与统计页共用）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "周投递目标与连续打卡：仪表盘与统计页共用的进度模型，"
        + "由 /api/stats/goal 查询或更新后返回，各项数值按服务器时间实时计算")
public class GoalVO {

    /** 周投递目标（0 表示未设置）。 */
    @Schema(description = "周投递目标条数，取自租户设置 stats.weeklyGoal；取值 0-500，0 表示未设置目标",
            example = "5", accessMode = Schema.AccessMode.READ_ONLY)
    private int weeklyTarget;

    /** 本周（周一起算）已投递数量。 */
    @Schema(description = "本周已投递条数：按服务器时间周一零点起算，统计投递时间落在本周内的记录，"
            + "数据只回溯最近 52 周", example = "3", accessMode = Schema.AccessMode.READ_ONLY)
    private long thisWeek;

    /** 本周完成率。 */
    @Schema(description = "本周完成率百分数（保留 1 位小数，超额可大于 100）：本周已投递条数除以目标条数；"
            + "未设置目标时固定为 0", example = "60.0", accessMode = Schema.AccessMode.READ_ONLY)
    private double completionRate;

    /** 连续达标周数。 */
    @Schema(description = "连续达标周数：本周已达到目标先计 1 周，再从上一周往前逐周累加，最多回溯 52 周；"
            + "未设置目标或本周未达标时从上一周起算", example = "3", accessMode = Schema.AccessMode.READ_ONLY)
    private int streakWeeks;
}
