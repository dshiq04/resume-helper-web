package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 日历月视图：键为 yyyy-MM-dd，值为当天的事项列表（用于日历单元格渲染）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "日历月视图：仪表盘按月返回的事项日程，键为日期、值为当天事项，"
        + "查询结果整体进入日历缓存")
public class CalendarMonthVO {

    /** 月份，格式 yyyy-MM。 */
    @Schema(description = "月份，格式 yyyy-MM；请求未传或传空时取服务器当前月，格式非法返回「月份格式不正确」",
            example = "2026-12", accessMode = Schema.AccessMode.READ_ONLY)
    private String month;

    @Schema(description = "按日期分组的事项：键为事项起始时间所在的日期（yyyy-MM-dd），"
            + "值为当天条目；只收录当月有起始时间的日子，没有事项的日期不会出现在键里，"
            + "组内顺序与查询返回顺序一致（数据库未指定排序），前端按日期取值",
            accessMode = Schema.AccessMode.READ_ONLY)
    private Map<String, List<CalendarItemVO>> days;
}
