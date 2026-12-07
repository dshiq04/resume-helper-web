package com.jobtrack.application.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "日历单日详情：点击日历某一天返回该日全部事项，"
        + "事项已附带按服务器时间推导的状态，原始记录取自日历单日缓存")
public class CalendarDayDetailVO {

    /** 日期，格式 yyyy-MM-dd。 */
    @Schema(description = "查询的日期，格式 yyyy-MM-dd，与请求路径参数一致", example = "2026-12-10")
    private String date;

    @Schema(description = "当天事项列表：按起始时间升序，无事项时返回空数组；"
            + "state 由服务端按当前服务器时间推导，缓存不会让它滞后",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<PendingEventVO> items;
}
