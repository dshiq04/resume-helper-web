package com.jobtrack.application.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 日历单日详情视图：返回给前端的事项已附带按服务器时间推导的状态。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CalendarDayDetailVO {

    /** 日期，格式 yyyy-MM-dd。 */
    private String date;

    private List<PendingEventVO> items;
}
