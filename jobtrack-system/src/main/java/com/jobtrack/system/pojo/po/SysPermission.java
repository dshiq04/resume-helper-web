package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 权限字典表。系统内置 USER / ADMIN 两种权限，可按需扩展。
 */
@Data
@TableName("sys_permission")
@Schema(description = "权限字典：系统内置的可授予权限项，对应 sys_permission 表。"
        + "与 sys_user_permission 关联决定用户能访问哪些管理员接口，管理员授权页会列出全部权限")
public class SysPermission {

    @Schema(description = "权限 ID（雪花算法字符串）", example = "1853216789901234580")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 权限编码，如 USER / ADMIN，唯一。 */
    @Schema(description = "权限编码，全局唯一，最长 32 字符：USER 普通用户 / ADMIN 管理员，"
            + "其余 ADMIN_ 开头的是管理员控制台细分权限",
            allowableValues = {"USER", "ADMIN", "ADMIN_CONSOLE", "ADMIN_USERS", "ADMIN_ONLINE",
                    "ADMIN_OPERATIONS", "ADMIN_PERMISSIONS"}, example = "ADMIN_USERS")
    private String code;

    /** 展示名称，如 普通用户 / 管理员。 */
    @Schema(description = "展示名称，最长 64 字符，授权界面直接显示", example = "用户管理")
    private String name;

    @Schema(description = "权限说明，选填，最长 255 字符", example = "查看与修改所有用户、投递与简历")
    private String description;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-01-05T09:00:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
