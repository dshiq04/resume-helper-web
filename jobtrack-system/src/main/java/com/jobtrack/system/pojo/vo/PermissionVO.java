package com.jobtrack.system.pojo.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 权限字典项，供管理员授权页展示。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "权限字典项：sys_permission 表中的一条可授予权限，"
        + "由 GET /api/admin/permissions 返回，供管理员授权页渲染勾选项，按记录 ID 升序排列")
public class PermissionVO {

    @Schema(description = "权限记录 ID（雪花算法字符串），用户与权限的关联关系按它维护",
            example = "1853216789901234001", accessMode = Schema.AccessMode.READ_ONLY)
    private String id;

    @Schema(description = "权限编码，后端鉴权真正使用的值，授予与回收接口都以它传参。内置："
            + "USER 普通用户 / ADMIN 管理员 / ADMIN_CONSOLE 管理员控制台（可访问全部管理员接口）"
            + " / ADMIN_USERS 用户管理 / ADMIN_ONLINE 在线用户 / ADMIN_OPERATIONS 操作记录"
            + " / ADMIN_PERMISSIONS 权限授权；字典可扩充，实际取值可能超出该列表",
            allowableValues = {"USER", "ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS", "ADMIN_ONLINE",
                    "ADMIN_OPERATIONS", "ADMIN_PERMISSIONS"}, example = "ADMIN_USERS",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String code;

    @Schema(description = "权限中文名称，管理员授权页展示的主文案", example = "用户管理",
            accessMode = Schema.AccessMode.READ_ONLY)
    private String name;

    @Schema(description = "权限说明文案，描述拥有该权限后可以做什么，展示在名称下方",
            example = "查看与修改所有用户、投递与简历", accessMode = Schema.AccessMode.READ_ONLY)
    private String description;
}
