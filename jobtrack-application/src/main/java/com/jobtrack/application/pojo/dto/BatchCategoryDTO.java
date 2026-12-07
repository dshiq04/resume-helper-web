package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "批量修改投递类型：PATCH /api/applications/batch-category 的请求体，只覆盖类型列并刷新修改时间")
public class BatchCategoryDTO {

    @Schema(description = "待修改的投递记录 ID 列表，必填非空；服务端去空去重，只影响当前工作区的记录",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"1853216789901234567\"]")
    @NotEmpty(message = "请至少选择一条记录")
    private List<String> ids;

    @Schema(description = "批量设置的目标投递类型，必填：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
            allowableValues = {"spring", "autumn", "internship", "social"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "internship")
    @NotBlank(message = "请选择投递类型")
    @Pattern(regexp = DomainConstants.CATEGORY_PATTERN, message = "投递类型不存在")
    private String category;
}
