package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "批量修改投递状态：PATCH /api/applications/batch-status 的请求体，状态变化会同步写入状态时间线")
public class BatchStatusDTO {

    @Schema(description = "待修改的投递记录 ID 列表，必填非空；服务端去空去重，状态已相同的记录自动跳过",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"1853216789901234567\"]")
    @NotEmpty(message = "请至少选择一条记录")
    private List<String> ids;

    @Schema(description = "批量设置的目标投递状态，必填：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "interview")
    @NotBlank(message = "请选择状态")
    @Pattern(regexp = DomainConstants.STATUS_PATTERN, message = "投递状态不存在")
    private String status;
}
