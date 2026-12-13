package com.jobtrack.system.controller;

import com.jobtrack.common.api.Result;
import com.jobtrack.system.pojo.vo.MaintenancePublicVO;
import com.jobtrack.system.service.MaintenanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录页可读的维护公告，无需登录。
 */
@Tag(name = "公共维护公告", description = """
        登录页读取当前维护状态：active=true 时登录页会弹出维护提示，展示维护开始/结束时间与原因。
        不返回操作人等管理端信息。""")
@RestController
@RequestMapping("/api/maintenance")
@RequiredArgsConstructor
public class MaintenancePublicController {

    private final MaintenanceService maintenanceService;

    @Operation(summary = "读取当前维护公告", operationId = "getPublicMaintenance",
            description = "无需登录。返回维护是否生效、开始/结束时间、原因与剩余秒数。")
    @GetMapping
    public Result<MaintenancePublicVO> status() {
        return Result.success(MaintenancePublicVO.from(maintenanceService.status()));
    }
}
