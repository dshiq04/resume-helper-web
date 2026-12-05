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
 * 招聘会：记录用户计划参加或关注的线下 / 线上招聘活动。
 *
 * <p>一条招聘会下可以维护多家意向企业（见 {@link JobFairCompany}）。
 * 招聘会开始后不再允许新增或修改意向企业，状态由服务端按当前时间实时计算。</p>
 */
@Data
@TableName("job_fair")
@Schema(description = "招聘会：记录计划参加或关注的招聘活动，对应 job_fair 表。"
        + "名称、省市区、详细地点、开始与结束时间为必填项；开始后不允许再维护意向企业")
public class JobFair {

    @Schema(description = "招聘会 ID（雪花算法字符串）", example = "1853216789901234570")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 前端生成的唯一请求标识，数据库唯一索引用于防止重复提交。 */
    @Schema(description = "前端生成的唯一请求标识（UUID），数据库唯一索引用于拦截重复提交；"
            + "关闭新增窗口后前端作废该标识并重新生成", example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
    @TableField("request_id")
    private String requestId;

    @Schema(description = "招聘会名称，必填，最长 128 字符", example = "2027 届秋季校园招聘会")
    private String name;

    @Schema(description = "省 / 直辖市，必填，最长 64 字符", example = "广东省")
    private String province;

    @Schema(description = "城市，必填，最长 64 字符", example = "深圳市")
    private String city;

    @Schema(description = "区 / 县，必填，最长 64 字符", example = "南山区")
    private String district;

    @Schema(description = "详细地点（街道、场馆、楼层等），必填，最长 255 字符",
            example = "深圳湾体育中心 1 号馆")
    private String address;

    @Schema(description = "预期企业数量，可选，用于规划逛展路线", example = "120")
    @TableField(value = "expected_company_count", updateStrategy = FieldStrategy.ALWAYS)
    private Integer expectedCompanyCount;

    @Schema(description = "已加入的意向企业数量：随企业新增 / 删除与主表同步",
            accessMode = Schema.AccessMode.READ_ONLY, example = "8")
    @TableField("company_count")
    private Integer companyCount;

    @Schema(description = "招聘会开始时间，必填，服务器时区的 ISO-8601", example = "2026-12-20T09:00:00")
    @TableField("start_at")
    private LocalDateTime startAt;

    @Schema(description = "招聘会结束时间，必填且必须晚于开始时间", example = "2026-12-20T17:00:00")
    @TableField("end_at")
    private LocalDateTime endAt;

    @Schema(description = "备注：想投的岗位、同行人、交通方式等，可选，最长 1000 字符",
            example = "重点关注后端与基础架构岗位")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remarks;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
