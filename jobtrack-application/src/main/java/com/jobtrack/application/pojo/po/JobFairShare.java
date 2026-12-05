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
 * 招聘会公开链接：只服务于招聘会模块，独立于投递分享的 share_link 表。
 *
 * <p>每场招聘会最多一条分享设置。访客通过 share_uuid 只读查看招聘会基本信息、
 * 意向企业与评论；有效期、公开方式、访问密码与评论开关都由本表控制。</p>
 */
@Data
@TableName("job_fair_share")
@Schema(description = "招聘会公开链接：独立于 share_link 的招聘会分享设置，对应 job_fair_share 表。"
        + "每场招聘会最多一条记录，访客通过 shareUuid 只读查看")
public class JobFairShare {

    @Schema(description = "分享设置 ID（雪花算法字符串）", example = "1853216789901234590")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属招聘会 ID，关联 job_fair.id；每场招聘会只允许一条分享设置",
            example = "1853216789901234570")
    @TableField("job_fair_id")
    private String jobFairId;

    /** 前端生成的唯一请求标识，数据库唯一索引用于防止重复提交。 */
    @Schema(description = "前端生成的唯一请求标识（UUID），数据库唯一索引用于拦截重复提交",
            example = "9b3c4d5e-7a61-4b2c-9d0e-1f2a3b4c5d6e")
    @TableField("request_id")
    private String requestId;

    @Schema(description = "对外分享地址中的 UUID，公开接口 /api/job-fair-share/{uuid} 的路径参数",
            example = "5d7e9f1a-2b3c-4d5e-8f90-1a2b3c4d5e6f")
    @TableField("share_uuid")
    private String shareUuid;

    @Schema(description = "是否公开访问：true 任何拿到链接的人可查看，false 需输入访问密码",
            example = "true")
    @TableField("is_public")
    private Boolean isPublic;

    @Schema(description = "未公开链接的访问密码：明文保存，最多 6 位；公开时置空",
            example = "8231")
    @TableField(value = "access_password", updateStrategy = FieldStrategy.ALWAYS)
    private String password;

    @Schema(description = "是否允许评论：关闭后公开页隐藏评论入口，已有评论仍只读展示",
            example = "true")
    @TableField("allow_comment")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论：开启前必须已开启评论", example = "false")
    @TableField("allow_anonymous_comment")
    private Boolean allowAnonymousComment;

    @Schema(description = "链接是否启用：false 时公开页立即失效，记录保留", example = "true")
    private Boolean enabled;

    @Schema(description = "链接有效期开始时间，必填", example = "2026-12-01T00:00:00")
    @TableField("start_at")
    private LocalDateTime startAt;

    @Schema(description = "链接有效期结束时间，必填且必须晚于开始时间", example = "2027-01-31T23:59:59")
    @TableField("end_at")
    private LocalDateTime endAt;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
