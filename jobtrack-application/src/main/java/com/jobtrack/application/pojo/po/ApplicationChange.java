package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 状态里程碑。每个投递的每个状态只保留一条，时间线因此稳定，
 * 来回切换状态不会产生重复节点。
 */
@Data
@TableName("application_changes")
public class ApplicationChange {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    private String applicationId;

    private String status;

    /**
     * 记录来源：event 表示由待处理事项同步写入（事项删除时可随之清理），
     * manual 表示用户手动操作产生（补全时间线等，永不自动删除）。
     */
    private String source;

    private LocalDateTime changedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
