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
 * 招聘会公开页评论。
 *
 * <p>评论归属于某场招聘会，仅在公开链接开启评论时允许新增。
 * 实名评论写入登录用户 ID；匿名评论由访客自填昵称。</p>
 */
@Data
@TableName("job_fair_comment")
@Schema(description = "招聘会公开页评论，对应 job_fair_comment 表。"
        + "实名评论写 userId，匿名评论由访客自填昵称")
public class JobFairComment {

    @Schema(description = "评论 ID（雪花算法字符串）", example = "1853216789901234600")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属招聘会 ID，关联 job_fair.id", example = "1853216789901234570")
    @TableField("job_fair_id")
    private String jobFairId;

    @Schema(description = "父评论 ID；为空表示顶级评论", example = "1853216789901234590")
    @TableField("parent_id")
    private String parentId;

    @Schema(description = "评论人用户 ID；匿名评论为空", example = "1853216789901234500")
    @TableField("user_id")
    private String userId;

    @Schema(description = "展示昵称：实名评论取登录用户昵称，匿名评论由访客填写",
            example = "求职的小张")
    private String nickname;

    @Schema(description = "评论正文，必填，最长 1000 字符", example = "这家公司的展位在 A 区，现场可以直接投简历")
    private String content;

    @Schema(description = "是否为匿名评论", example = "false")
    private Boolean anonymous;

    @Schema(description = "匿名评论留下的联系方式；仅创建者可见", example = "wechat: abc_123")
    private String contact;

    @Schema(description = "是否可用：false 时公开页不再展示", example = "true")
    private Boolean enabled;

    @Schema(description = "累计点赞数；Redis 中记录明细，数据库保留权威计数", example = "3")
    private Long likes;

    @Schema(description = "累计点踩数；Redis 中记录明细，数据库保留权威计数", example = "0")
    private Long dislikes;

    @Schema(description = "评论时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
