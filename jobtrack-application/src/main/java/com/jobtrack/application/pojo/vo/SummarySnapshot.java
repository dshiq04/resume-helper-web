package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.PendingEvent;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 仪表盘概览快照：写入 Spring Cache 的是这份数据，
 * 事项「状态」等与当前时间相关的派生值由控制器另行计算，避免缓存滞后。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SummarySnapshot {

    /** 各招聘类型投递数量，键为 spring / autumn / internship / social。 */
    private java.util.Map<String, Long> categoryCounts;

    /** 服务器时间今天已投递的企业数量。 */
    private Long todayCount;

    /** 快照所属日期（服务器日期），用于日界判断。 */
    private String today;

    /** 待处理事项原始记录（状态待控制器推导）。 */
    private List<PendingEvent> pendingItems;
}
