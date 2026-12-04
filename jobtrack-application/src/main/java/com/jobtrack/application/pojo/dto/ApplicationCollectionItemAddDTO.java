package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 向投递集中新增投递记录。
 */
@Data
@Schema(description = "向投递集追加投递：POST /api/application-collections/{id}/items 的请求体")
public class ApplicationCollectionItemAddDTO {

    @Schema(description = "待加入投递集的投递记录 ID 列表，必填非空；服务端去空去重后逐条校验投递存在、"
            + "投递集存在且尚未加入（重复即整批回滚），按提交顺序追加到末尾",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"1853216789901234567\"]")
    @NotEmpty(message = "请至少选择 1 条投递记录")
    private List<@NotBlank(message = "投递编号不能为空") String> applicationIds;
}
