package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.pojo.vo.MaintenancePublicRecordVO;
import com.jobtrack.system.pojo.vo.MaintenancePublicVO;
import com.jobtrack.system.service.MaintenanceAdminService;
import com.jobtrack.system.service.MaintenanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 登录页可读的维护公告，无需登录。
 */
@Tag(name = "公共维护公告", description = """
        登录页读取当前维护状态：active=true 时登录页会弹出维护提示，展示维护开始/结束时间与原因。
        服务状态页可查看当前状态与最近 10 条维护记录；不返回操作人等管理端信息。""")
@RestController
@RequestMapping("/api/maintenance")
@RequiredArgsConstructor
public class MaintenancePublicController {

    private final MaintenanceService maintenanceService;
    private final MaintenanceAdminService maintenanceAdminService;

    @Operation(summary = "读取当前维护公告", operationId = "getPublicMaintenance",
            description = "无需登录。返回维护是否生效、开始/结束时间、原因与剩余秒数。")
    @GetMapping
    public Result<MaintenancePublicVO> status() {
        return Result.success(MaintenancePublicVO.from(maintenanceService.status()));
    }

    @Operation(summary = "读取近期维护记录", operationId = "listPublicMaintenanceRecords",
            description = "无需登录。按创建时间倒序返回最近维护记录，最多 10 条，不包含操作人信息。")
    @GetMapping("/records")
    public Result<List<MaintenancePublicRecordVO>> records(
            @Parameter(description = "返回条数，最多 10 条", example = "10")
            @RequestParam(defaultValue = "10") int limit) {
        int size = Math.min(10, Math.max(1, limit));
        List<MaintenancePublicRecordVO> records = maintenanceAdminService.records(1, size)
                .getItems().stream()
                .map(MaintenancePublicRecordVO::from)
                .toList();
        return Result.success(records);
    }
}
