package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Data
@Schema(description = "投递概览统计：GET /api/stats 响应，按时间区间或年度筛选（二者互斥，"
        + "年度按 apply_year 匹配）；含初筛停留等随当前时间变化的派生值，不做长缓存，每次实时计算")
public class StatsVO {

    @Schema(description = "筛选范围内的投递总数", accessMode = Schema.AccessMode.READ_ONLY, example = "42")
    private long total;

    @Schema(description = "已上传的简历文件数量，不受时间/年度筛选影响",
            accessMode = Schema.AccessMode.READ_ONLY, example = "8")
    private long resumes;

    @Schema(description = "按招聘类型计数，键固定为 spring 春招 / autumn 秋招 / internship 实习 / "
            + "social 社招，无数据补 0", accessMode = Schema.AccessMode.READ_ONLY,
            example = "{\"spring\":5,\"autumn\":20,\"internship\":12,\"social\":5}")
    private Map<String, Long> byCategory;

    @Schema(description = "按投递状态计数，键固定为 pending 待投递 / screening 初筛 / written 笔试 / "
            + "interview 面试 / offer Offer / rejected 淘汰，无数据补 0",
            accessMode = Schema.AccessMode.READ_ONLY,
            example = "{\"pending\":10,\"screening\":8,\"written\":5,\"interview\":9,\"offer\":4,\"rejected\":6}")
    private Map<String, Long> byStatus;

    @Schema(description = "类型 × 状态二级计数：外层键为招聘类型、内层键为投递状态，均全量补 0",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Map<String, Map<String, Long>> byCategoryStatus;

    @Schema(description = "按投递年度（apply_year）计数，键为年份字符串、按年份倒序；未填年度的记录不计入",
            accessMode = Schema.AccessMode.READ_ONLY, example = "{\"2027\":30,\"2026\":12}")
    private Map<String, Long> byYear;

    @Schema(description = "停留在初筛的记录统计，用于「初筛卡住」提醒",
            accessMode = Schema.AccessMode.READ_ONLY)
    private StuckScreening stuckScreening;

    /** 周投递目标与连续打卡（基于当前时间计算，随仪表盘一起展示）。 */
    @Schema(description = "周投递目标与连续打卡，按服务器当前时间计算（与 GET /api/stats/goal 同源）",
            accessMode = Schema.AccessMode.READ_ONLY)
    private GoalVO goal;

    @Data
    @Schema(description = "初筛停留统计：当前仍处于 screening 状态的投递数量与停留天数分布")
    public static class StuckScreening {

        @Schema(description = "当前状态为 screening（初筛）的投递数量",
                accessMode = Schema.AccessMode.READ_ONLY, example = "8")
        private long count;

        @Schema(description = "初筛平均停留天数（取整，无记录时为 0）；自最近一次进入初筛起算，"
                + "无时间线时按投递时间起算", accessMode = Schema.AccessMode.READ_ONLY, example = "6")
        private int averageDays;

        @Schema(description = "初筛最长停留天数", accessMode = Schema.AccessMode.READ_ONLY, example = "21")
        private int maxDays;
    }
}
