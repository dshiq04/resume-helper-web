package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 状态里程碑。待定 / 初筛 / Offer / 淘汰等阶段每个投递只保留一条，时间线因此稳定，
 * 来回切换状态不会产生重复节点；笔试与面试支持多轮，同一状态可保留多条记录。
 */
@Data
@TableName("application_changes")
@Schema(description = "状态里程碑：一条投递进入某个状态的变更记录，对应 application_changes 表。"
        + "同一投递除笔试 / 面试外同一状态只保留一行，笔试 / 面试可按轮次保留多行；"
        + "详情接口的状态时间轴与回收站快照的历史数组都由它构成")
public class ApplicationChange {

    @Schema(description = "里程碑记录 ID（雪花算法字符串）", example = "1853216789901234568")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属投递记录 ID，关联 applications.id；删除投递时会连同本表记录一起清理",
            example = "1853216789901234567")
    private String applicationId;

    @Schema(description = "该节点对应的投递状态：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            example = "interview")
    private String status;

    /**
     * 记录来源：event 表示由待处理事项同步写入（事项删除时可随之清理），
     * manual 表示用户手动操作产生（补全时间线等，永不自动删除）。
     */
    @Schema(description = "记录来源：event 由待处理事项同步写入（事项删除时可随之清理）"
            + "/ manual 用户手动操作产生（补全时间线等，永不自动删除），默认 manual",
            allowableValues = {"event", "manual"}, example = "manual")
    private String source;

    @Schema(description = "进入该状态的时间，服务器时区的 ISO-8601，时间线按它升序排列",
            example = "2026-09-15T10:00:00")
    private LocalDateTime changedAt;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充，客户端无需提交",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-09-15T10:00:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
