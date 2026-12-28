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
 * 招聘会意向岗位：属于某个意向企业的一组岗位，每个岗位记录工作地点与薪资。
 *
 * <p>通过 {@code company_id} 归属到 {@code job_fair_company}，一个企业可以维护多个岗位；
 * 展示时按「岗位-工作地点-薪资」组合呈现。招聘会开始后随企业一起停止维护。</p>
 */
@Data
@TableName("job_fair_company_position")
@Schema(description = "招聘会意向岗位：一个意向企业可维护多个岗位，记录岗位名称、工作地点与薪资，"
        + "对应 job_fair_company_position 表")
public class JobFairCompanyPosition {

    @Schema(description = "意向岗位 ID（雪花算法字符串）", example = "1853216789901234590")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "类型：normal 普通招聘会 / private 私人投递", example = "normal")
    private String type;

    @Schema(description = "是否已投递：true 投递完毕，false 未投递（默认）", example = "false")
    @TableField("is_faired")
    private Boolean isFaired;

    @Schema(description = "所属招聘会 ID，关联 job_fair.id", example = "1853216789901234570")
    @TableField("job_fair_id")
    private String jobFairId;

    @Schema(description = "所属意向企业 ID，关联 job_fair_company.id",
            example = "1853216789901234580")
    @TableField("company_id")
    private String companyId;

    @Schema(description = "岗位名称，必填，最长 128 字符", example = "Java 后端开发工程师")
    private String position;

    @Schema(description = "工作地点，可选，最长 128 字符", example = "深圳 / 南山")
    private String location;

    @Schema(description = "薪资，可选，最长 64 字符", example = "18-25K·14 薪")
    private String salary;

    @Schema(description = "岗位要求，可选，最长 1000 字符", example = "熟悉 Java、Spring Boot，有后端项目经验")
    private String requirement;

    @Schema(description = "展示顺序，从 0 开始", example = "0")
    @TableField("sort_order")
    private Integer sortOrder;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
