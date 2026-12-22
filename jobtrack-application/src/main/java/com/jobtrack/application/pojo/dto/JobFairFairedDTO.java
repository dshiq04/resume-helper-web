package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 私人投递：设置企业或岗位是否投递完毕。
 */
@Data
@Schema(description = "私人投递标记是否投递完毕的请求体")
public class JobFairFairedDTO {

    @Schema(description = "是否投递完毕：true 投递完毕，false 未投递",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "请选择投递状态")
    private Boolean isFaired;
}
