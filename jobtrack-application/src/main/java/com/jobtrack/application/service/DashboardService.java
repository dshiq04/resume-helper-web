package com.jobtrack.application.service;

import com.jobtrack.application.pojo.vo.CalendarDayVO;
import com.jobtrack.application.pojo.vo.CalendarMonthVO;
import com.jobtrack.application.pojo.vo.SummarySnapshot;

import java.time.LocalDate;

/**
 * 投递台账仪表盘。
 */
public interface DashboardService {

    /**
     * 方法1：概览快照——各招聘类型投递数量、服务器时间当天已投递企业数、
     * 待处理的投递 / 笔试 / 面试事项。结果写入 Spring Cache，按「租户 + 日期」隔离，
     * 跨天后自然读取新数据。
     */
    SummarySnapshot summary(LocalDate today);

    /**
     * 方法2：指定月份（yyyy-MM）的日历事项，按天分组，供日历单元格渲染类型颜色与事务内容。
     */
    CalendarMonthVO calendar(String month);

    /** 日历单日详情（yyyy-MM-dd），点击某一天时展示，同样写入 Spring Cache。 */
    CalendarDayVO calendarDay(String date);
}
