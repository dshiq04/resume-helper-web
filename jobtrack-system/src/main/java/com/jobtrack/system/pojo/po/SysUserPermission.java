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
 * 用户与权限的对应表：一个用户可拥有多个权限。
 * 登录时从这里查询用户权限，不再读取 sys_user.role。
 */
@Data
@TableName("sys_user_permission")
@Schema(description = "用户权限关联：一个用户被授予的每一项权限对应一行，对应 sys_user_permission 表。"
        + "登录时由本表查出权限编码写入会话快照，管理员授权页通过它授予或收回权限")
public class SysUserPermission {

    @Schema(description = "关联记录 ID（雪花算法字符串）", example = "1853216789901234582")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "被授权的用户 ID，关联 sys_user.id；与 permissionId 组成唯一索引，"
            + "重复授予操作幂等", example = "1853216789901234501")
    private String userId;

    @Schema(description = "被授予的权限 ID，关联 sys_permission.id；收回权限时删除本行",
            example = "1853216789901234580")
    private String permissionId;

    @Schema(description = "授权时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-09-15T10:00:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
