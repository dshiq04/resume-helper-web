package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "通用 ID 集合：POST /api/applications/batch-delete 的请求体，用于批量删除投递记录")
public class IdsDTO {

    @Schema(description = "待删除的投递记录 ID 列表，必填非空；服务端去空去重后移入回收站，返回实际删除条数",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"1853216789901234567\"]")
    @NotEmpty(message = "请至少选择一条记录")
    private List<String> ids;
}
