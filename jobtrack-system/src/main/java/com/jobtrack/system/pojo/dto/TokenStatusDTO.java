package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "授权码启停：切换某个授权码是否可用，对应 PUT /api/account/tokens/{id}/enabled "
        + "与管理员的同名接口；变更后同步刷新 Redis 缓存，停用后扩展调用立即被拒")
public class TokenStatusDTO {

    @Schema(description = "是否启用该授权码，必填：true 恢复可用 / false 停用；"
            + "停用只影响授权码本身，不会删除记录",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请指定启用状态")
    private Boolean enabled;
}
