package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 招聘会意向企业：用户想在招聘会上重点关注或投递的公司。
 *
 * <p>通过 {@code job_fair_id} 归属到某场招聘会；企业名称与展位为必填信息，
 * 招聘会开始后不再允许新增、修改或删除。</p>
 */
@Data
@TableName("job_fair_company")
@Schema(description = "招聘会意向企业：用户想在招聘会上重点关注或投递的公司，对应 job_fair_company 表。"
        + "企业名称与展位为必填项；招聘会开始后不允许再维护")
public class JobFairCompany {

    @Schema(description = "意向企业 ID（雪花算法字符串）", example = "1853216789901234580")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属招聘会 ID，关联 job_fair.id", example = "1853216789901234570")
    @TableField("job_fair_id")
    private String jobFairId;

    /** 前端生成的唯一请求标识，数据库唯一索引用于防止重复提交。 */
    @Schema(description = "前端生成的唯一请求标识（UUID），数据库唯一索引用于拦截重复提交；"
            + "关闭新增窗口后前端作废该标识并重新生成", example = "7a2d3c4e-6f50-4a1b-8c9d-0e1f2a3b4c5d")
    @TableField("request_id")
    private String requestId;

    @Schema(description = "企业名称，必填，最长 128 字符", example = "深圳市某某科技有限公司")
    @TableField("company_name")
    private String companyName;

    @Schema(description = "展位号，必填，最长 64 字符", example = "A-031")
    private String booth;

    @Schema(description = "所属行业，可选，最长 64 字符", example = "互联网 / 软件")
    private String industry;

    @Schema(description = "意向岗位，可选，最长 128 字符", example = "Java 后端开发工程师")
    private String position;

    @Schema(description = "联系人，可选，最长 64 字符", example = "张女士")
    private String contact;

    @Schema(description = "联系电话，可选，最长 64 字符", example = "0755-12345678")
    @TableField("contact_phone")
    private String contactPhone;

    @Schema(description = "备注：投递要求、薪资范围、面试流程等，可选，最长 500 字符",
            example = "现场笔试，需携带纸质简历")
    private String remark;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
