package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.PendingEvent;
import io.swagger.v3.oas.annotations.media.Schema;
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
@Schema(description = "仪表盘概览快照：不是接口直接响应体，而是写入 Spring Cache（仪表盘缓存）的聚合数据，"
        + "被 GET /api/applications/dashboard 复用后拆解组装为 DashboardVO；事项状态在缓存外另行推导")
public class SummarySnapshot {

    /** 各招聘类型投递数量，键为 spring / autumn / internship / social。 */
    @Schema(description = "各招聘类型投递数量，键为 spring 春招 / autumn 秋招 / internship 实习 / "
            + "social 社招，无数据补 0", accessMode = Schema.AccessMode.READ_ONLY,
            example = "{\"spring\":5,\"autumn\":20,\"internship\":12,\"social\":5}")
    private java.util.Map<String, Long> categoryCounts;

    /** 服务器时间今天已投递的企业数量。 */
    @Schema(description = "服务器日期「今天」已投递的企业数量（applied_at 落在当天区间）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "3")
    private Long todayCount;

    /** 快照所属日期（服务器日期），用于日界判断。 */
    @Schema(description = "快照所属服务器日期（yyyy-MM-dd），用于判断缓存是否跨天失效",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-04")
    private String today;

    /** 待处理事项原始记录（状态待控制器推导）。 */
    @Schema(description = "待处理事项原始 PO 记录：未结束及结束后 7 天内、按起始时间升序、最多 50 条；"
            + "缓存原始记录，事项状态由控制器在返回前按当前时间推导为 PendingEventVO",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<PendingEvent> pendingItems;

    /** 招聘会原始记录：与待处理事项同一时间窗口，控制器转换成待处理事项后合并展示。 */
    @Schema(description = "招聘会原始记录：结束时间在最近 7 天内（未来全部保留）、按开始时间升序、"
            + "最多 50 条；缓存原始记录，控制器转换成待处理事项后与手工事项合并",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<JobFair> pendingJobFairs;
}
