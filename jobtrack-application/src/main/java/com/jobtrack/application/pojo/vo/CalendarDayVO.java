package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.PendingEvent;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 日历单日详情：点击某一天后展示该日全部事项（含备注、链接与推导状态）。
 * 缓存中保存原始记录，「状态」由控制器按服务器时间推导。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CalendarDayVO {

    /** 日期，格式 yyyy-MM-dd。 */
    private String date;

    private List<PendingEvent> items;
}
