package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 开启系统维护请求。
 *
 * <p>维护支持预约开始：到达开始时间时通过 RabbitMQ 延迟队列 + 死信交换机触发
 * 强制清理会话与授权码缓存；到达结束时间后维护自动失效。</p>
 */
@Data
@Schema(description = "开启系统维护：POST /api/admin/maintenance/start 的请求体")
public class MaintenanceStartDTO {

    @Schema(description = "维护原因，必填，最长 255 字符", example = "数据库升级，预计 30 分钟",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请输入维护原因")
    @Size(max = 255, message = "维护原因不能超过 255 个字符")
    private String reason;

    @Schema(description = "维护开始时间，必填；到达该时间后自动执行强制下线并进入维护",
            example = "2026-12-13T20:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择维护开始时间")
    private LocalDateTime startAt;

    @Schema(description = "维护结束时间，必填且必须晚于开始时间；到点后自动失效",
            example = "2026-12-13T21:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择维护结束时间")
    private LocalDateTime endAt;

    /** 校验用派生属性，不是请求字段，文档中隐藏。 */
    @AssertTrue(message = "结束时间必须晚于开始时间")
    @Schema(hidden = true)
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }
}
