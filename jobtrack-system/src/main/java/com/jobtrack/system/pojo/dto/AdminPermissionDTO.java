package com.jobtrack.system.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 管理员授权 / 收回权限。
 */
@Data
@Schema(description = "权限授权：管理员把权限字典中的一项授予成员，对应 POST /api/admin/users/{userId}/permissions；"
        + "收回权限走路径参数不经过本模型，权限不存在时报错，重复授予幂等")
public class AdminPermissionDTO {

    @Schema(description = "权限编码，必填，取自 sys_permission 权限字典（完整列表见 GET /api/admin/permissions）："
            + "USER 普通用户 / ADMIN 管理员 / ADMIN_CONSOLE 控制台总权限 / ADMIN_USERS 用户管理 "
            + "/ ADMIN_ONLINE 在线用户 / ADMIN_OPERATIONS 操作记录 / ADMIN_PERMISSIONS 权限授权",
            requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"USER", "ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS", "ADMIN_ONLINE",
                    "ADMIN_OPERATIONS", "ADMIN_PERMISSIONS"},
            example = "ADMIN_USERS")
    @NotBlank(message = "请选择权限")
    private String code;
}
