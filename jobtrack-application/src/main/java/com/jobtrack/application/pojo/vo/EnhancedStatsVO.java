package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 统计增强数据：渠道转化率、城市/岗位/薪资分布、周期指标、
 * 周投递目标与连续打卡、届别（年度 × 招聘类型）对比。
 */
@Data
@Schema(description = "统计增强数据：一次返回渠道转化、城市/岗位/薪资分布、周期指标、"
        + "周目标打卡与届别对比；含周目标等随时间变化的派生值，因此不进入长 TTL 缓存")
public class EnhancedStatsVO {

    /** 渠道转化：哪个渠道投递 → 面试 → Offer 效率最高。 */
    @Schema(description = "渠道转化明细，最多覆盖筛选范围内的全部渠道值；"
            + "按面试率降序、Offer 率降序、投递数降序、渠道名升序排列，效率最高的渠道在前",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<ChannelStat> channels;

    /** 城市 / 岗位 / 薪资分布（各取 Top 12）。 */
    @Schema(description = "城市分布 Top 12：键为城市（去空格后的原值，为空时统一为「未知」），"
            + "值为投递条数；按条数降序、键升序排列，无数据时为空对象",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Map<String, Long> byCity;
    @Schema(description = "岗位分布 Top 12，键为岗位名称（为空时统一为「未知」），排序与口径同城市分布",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Map<String, Long> byPosition;
    @Schema(description = "薪资分布 Top 12，键为薪资文本（为空时统一为「未知」），排序与口径同城市分布",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Map<String, Long> bySalary;

    /** 周期指标：平均天数。 */
    @Schema(description = "投递周期指标：按真实时间线（首次到达该阶段的时间）计算的平均天数",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Cycle cycle;

    /** 周投递目标与连续打卡。 */
    @Schema(description = "周投递目标与连续打卡，口径与 /api/stats/goal 返回的周目标一致",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Goal goal;

    /** 届别对比：年度 × 招聘类型。 */
    @Schema(description = "届别对比：按「投递年度 × 招聘类型」聚合，按年度降序、类型升序排列；"
            + "未填年度的投递不参与统计，无数据时为空数组",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<Cohort> cohorts;

    @Data
    @Schema(description = "渠道转化条目：单个投递渠道的投递量与面试、Offer 转化情况")
    public static class ChannelStat {
        @Schema(description = "渠道名称（去空格后的原值），渠道为空的历史记录统一归到「其他」",
                example = "内推")
        private String channel;
        @Schema(description = "该渠道的投递记录数，作为下面两个转化率的分母，包含已淘汰记录",
                example = "24", accessMode = Schema.AccessMode.READ_ONLY)
        private long total;
        @Schema(description = "到达过面试或 Offer 的投递数", example = "6",
                accessMode = Schema.AccessMode.READ_ONLY)
        private long interviews;
        @Schema(description = "到达过 Offer 的投递数", example = "2", accessMode = Schema.AccessMode.READ_ONLY)
        private long offers;
        @Schema(description = "面试率百分数（保留 1 位小数）：面试数除以该渠道投递总数，总数为 0 时返回 0",
                example = "25.0", accessMode = Schema.AccessMode.READ_ONLY)
        private double interviewRate;
        @Schema(description = "Offer 率百分数：Offer 数除以该渠道投递总数", example = "8.3",
                accessMode = Schema.AccessMode.READ_ONLY)
        private double offerRate;
        @Schema(description = "面试转 Offer 率百分数：Offer 数除以面试数，面试数为 0 时返回 0",
                example = "33.3", accessMode = Schema.AccessMode.READ_ONLY)
        private double interviewToOfferRate;
    }

    @Data
    @Schema(description = "投递周期指标：各阶段的平均推进天数")
    public static class Cycle {
        /** 投递 → 面试 平均天数。 */
        @Schema(description = "投递到首次面试的平均天数：逐条按小时差除以 24 取整后求平均，保留 1 位小数；"
                + "只统计投递时间与面试时间都存在且不为负的样本，无样本时为 0",
                example = "12.5", accessMode = Schema.AccessMode.READ_ONLY)
        private double appliedToInterview;
        /** 投递 → Offer 平均天数。 */
        @Schema(description = "投递到 Offer 的平均天数，口径同上；没有样本时为 0", example = "38.0",
                accessMode = Schema.AccessMode.READ_ONLY)
        private double appliedToOffer;
        /** 面试 → Offer 平均天数。 */
        @Schema(description = "首次面试到 Offer 的平均天数，口径同上；没有样本时为 0", example = "18.0",
                accessMode = Schema.AccessMode.READ_ONLY)
        private double interviewToOffer;
    }

    @Data
    @Schema(description = "周投递目标与打卡进度（统计页内嵌的副本，字段含义同周目标接口）")
    public static class Goal {
        /** 周投递目标（0 表示未设置）。 */
        @Schema(description = "周投递目标条数，来自租户设置 stats.weeklyGoal；0 表示未设置目标",
                example = "5", accessMode = Schema.AccessMode.READ_ONLY)
        private int weeklyTarget;
        /** 本周（周一起算）已投递数量。 */
        @Schema(description = "本周已投递条数：按服务器时间周一零点起算，统计投递时间落在本周内的记录",
                example = "3", accessMode = Schema.AccessMode.READ_ONLY)
        private long thisWeek;
        /** 本周完成率（未设置目标时为 0）。 */
        @Schema(description = "本周完成率百分数（保留 1 位小数，超额可大于 100）：本周已投递除以目标；"
                + "未设置目标时为 0", example = "60.0", accessMode = Schema.AccessMode.READ_ONLY)
        private double completionRate;
        /** 连续达标周数（streak）。 */
        @Schema(description = "连续达标周数：本周已达标先计 1，再从上一周往前逐周累加，最多回溯 52 周；"
                + "未设置目标时为 0", example = "3", accessMode = Schema.AccessMode.READ_ONLY)
        private int streakWeeks;
    }

    @Data
    @Schema(description = "届别对比条目：某一投递年度与招聘类型组合下的转化表现")
    public static class Cohort {
        @Schema(description = "投递年度，取自台账的 apply_year；未填年度的记录不参与统计", example = "2027",
                accessMode = Schema.AccessMode.READ_ONLY)
        private int year;
        @Schema(description = "投递类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
                allowableValues = {"spring", "autumn", "internship", "social"}, example = "autumn")
        private String category;
        @Schema(description = "该届别下的投递记录数，作为转化率分母，包含已淘汰记录", example = "40",
                accessMode = Schema.AccessMode.READ_ONLY)
        private long total;
        @Schema(description = "到达过面试或 Offer 的投递数", example = "9",
                accessMode = Schema.AccessMode.READ_ONLY)
        private long interviews;
        @Schema(description = "到达过 Offer 的投递数", example = "3", accessMode = Schema.AccessMode.READ_ONLY)
        private long offers;
        @Schema(description = "面试率百分数（保留 1 位小数）：面试数除以该届别投递总数", example = "22.5",
                accessMode = Schema.AccessMode.READ_ONLY)
        private double interviewRate;
        @Schema(description = "Offer 率百分数（保留 1 位小数）：Offer 数除以该届别投递总数", example = "7.5",
                accessMode = Schema.AccessMode.READ_ONLY)
        private double offerRate;
    }
}
