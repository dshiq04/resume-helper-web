package com.jobtrack.application.pojo.vo;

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
public class CalendarMonthVO {

    /** 月份，格式 yyyy-MM。 */
    private String month;

    private Map<String, List<CalendarItemVO>> days;
}
