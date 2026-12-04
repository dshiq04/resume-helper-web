package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "每日投递统计：按投递日期与招聘类型汇总的条数列表，"
        + "供统计页的趋势图与日历热力图使用，结果按筛选条件缓存")
public class DailyStatsVO {

    @Schema(description = "每日统计条目：同一天同一投递类型合并为一条，"
            + "按「日期 + 类型」键升序（即日期升序、同日按类型字符串升序）；"
            + "没有投递的日期不出现，前端按日期累加得到热力值；"
            + "投递时间为空的记录不参与统计，结果为空数组而非 null",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<DailyStat> daily;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "单日单类型投递计数：日历热力图与趋势图的最小统计单元")
    public static class DailyStat {
        @Schema(description = "投递日期，格式 yyyy-MM-dd，取投递时间的日期部分（服务器时区）",
                example = "2026-12-03", accessMode = Schema.AccessMode.READ_ONLY)
        private String date;
        @Schema(description = "投递类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招；"
                + "热力值由前端把同日各类型的 count 相加得到",
                allowableValues = {"spring", "autumn", "internship", "social"}, example = "autumn",
                accessMode = Schema.AccessMode.READ_ONLY)
        private String category;
        @Schema(description = "当天该投递类型的投递条数：按投递时间落在当天零点至次日零点之间计数，"
                + "包含全部状态（含已淘汰）", example = "3", accessMode = Schema.AccessMode.READ_ONLY)
        private long count;
    }
}
