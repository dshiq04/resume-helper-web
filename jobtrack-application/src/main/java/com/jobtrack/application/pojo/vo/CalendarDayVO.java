package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.PendingEvent;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "日历单日缓存对象：仪表盘按日期缓存的 pending_events 原始记录，"
        + "仅供控制器换算成对外视图，事项状态不在这一层计算")
public class CalendarDayVO {

    /** 日期，格式 yyyy-MM-dd。 */
    @Schema(description = "日期，格式 yyyy-MM-dd；由请求参数解析后重新格式化，缺失或格式非法会被拒绝",
            example = "2026-12-10")
    private String date;

    @Schema(description = "当天事项原始记录：按 start_at 升序，start_at 落在当天零点内；"
            + "不落库的状态字段在这里为空，转成对外视图时才按服务器时间推导",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<PendingEvent> items;

    @Schema(description = "当天招聘会原始记录：start_at 落在当天零点内，"
            + "控制器转换成待处理事项后与手工事项合并",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<JobFair> jobFairs;
}
