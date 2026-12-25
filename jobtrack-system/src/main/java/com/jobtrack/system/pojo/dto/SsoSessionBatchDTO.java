package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 管理员批量操作指定用户的单点登录会话。
 */
@Data
@Schema(description = "批量退出 / 删除单点登录会话的请求体，对应 POST /api/admin/users/{userId}/sso/batch-*")
public class SsoSessionBatchDTO {

    @Schema(description = "单点登录会话 ID 列表，必填非空；服务端去空去重后仅处理属于目标用户的会话",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[\"a1b2c3d4e5f6\"]")
    @NotEmpty(message = "请至少选择一条单点登录会话")
    private List<String> ids;
}
