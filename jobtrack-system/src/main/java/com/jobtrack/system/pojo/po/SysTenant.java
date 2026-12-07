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
 * 租户即一个独立的工作区，注册时自动创建。
 */
@Data
@TableName("sys_tenant")
@Schema(description = "租户（工作区）：一个账号独占的隔离空间，对应 sys_tenant 表，注册时自动创建。"
        + "所有业务表都用 tenant_id 与它关联，登录态与安全协议返回的工作区名称取自本表")
public class SysTenant {

    @Schema(description = "租户 ID（雪花算法字符串），同时是各业务表 tenant_id 列的取值来源",
            example = "1853216789901234500")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @Schema(description = "租户编码，全局唯一，最长 64 字符：内置默认工作区为 default，"
            + "注册时生成 ws- 前缀加 12 位随机串", example = "ws-1a2b3c4d5e6f")
    private String code;

    @Schema(description = "工作区显示名称，列长 128 字符、注册请求限制 64 字符，"
            + "协议存档与账号信息接口都会返回它", example = "李伟 的工作区")
    private String name;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-09-15T10:00:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
