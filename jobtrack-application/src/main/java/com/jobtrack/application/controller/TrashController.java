package com.jobtrack.application.controller;

import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.vo.TrashItemVO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.service.TrashService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 回收站：投递记录删除后的恢复与清理。
 */
@Tag(name = "回收站", description = """
        投递记录删除后不会立刻消失：整条记录连同状态时间线以 JSON 快照写入 deleted_application，
        在回收站中可以恢复、永久删除或一键清空。列表按删除时间倒序并走 Spring Cache。

        受授权码 applications 数据范围约束；任何恢复与删除都会同步清理投递、年度、统计、
        仪表盘与日历缓存。""")
@RestController
@RequestMapping("/api/trash")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class TrashController {

    private final TrashService trashService;

    @Operation(summary = "查询回收站列表", operationId = "listTrash", description = """
            返回当前工作区的全部回收项：公司、投递类型、删除前状态、投递链接、是否置顶、
            投递时间，以及快照中保留的完整状态时间线（history）。
            按删除时间倒序，结果整体缓存，写操作后立即失效。""")
    @GetMapping
    public Result<PageResult<TrashItemVO>> list(
            @Parameter(description = "页码，从 1 开始", example = "1")
            @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数，最大 100", example = "10")
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(trashService.list(page, pageSize));
    }

    @Operation(summary = "恢复投递记录", operationId = "restoreTrashItem", description = """
            按回收项 ID 还原投递与其状态时间线。多租户下主键全局唯一，恢复时会分配新的投递记录 ID
            （originalId 会失效）；年度缺失时按投递时间或当前年份补齐。
            回收项不存在返回 404，快照损坏无法恢复返回 500。""")
    @PostMapping("/{id}/restore")
    public Result<ApplicationRecord> restore(
            @Parameter(description = "回收项 ID（非原投递记录 ID）", required = true)
            @PathVariable String id) {
        return Result.success(trashService.restore(id));
    }

    @Operation(summary = "永久删除回收项", operationId = "deleteTrashItem", description = """
            彻底移除一条回收记录（快照随之丢弃，不可再恢复），返回实际删除条数。""")
    @DeleteMapping("/{id}")
    public Result<Map<String, Object>> delete(
            @Parameter(description = "回收项 ID", required = true)
            @PathVariable String id) {
        return Result.success(Map.of("deleted", trashService.delete(id)));
    }

    @Operation(summary = "清空回收站", operationId = "emptyTrash", description = """
            一次性永久删除当前工作区的全部回收记录，返回删除条数；操作不可撤销。""")
    @DeleteMapping
    public Result<Map<String, Object>> empty() {
        return Result.success(Map.of("deleted", trashService.empty()));
    }
}
