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
 * 统一评论表：分享页评论与招聘会公开页评论共用本表。
 *
 * <p>targetType 区分评论归属类型：share_link 表示投递分享/投递集分享，
 * job_fair 表示招聘会公开页；targetId 保存对应业务记录 ID。</p>
 */
@Data
@TableName("comment_record")
@Schema(description = "统一评论：投递分享链/投递集或招聘会公开页下的一条留言或回复，对应 comment_record 表")
public class CommentRecord {

    public static final String TARGET_SHARE_LINK = "share_link";
    public static final String TARGET_JOB_FAIR = "job_fair";

    @Schema(description = "评论 ID（雪花算法字符串）", example = "1853216789901234575")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "评论目标类型：share_link 分享链接 / job_fair 招聘会",
            allowableValues = {"share_link", "job_fair"}, example = "share_link")
    @TableField("target_type")
    private String targetType;

    @Schema(description = "关联目标 ID：share_link 类型存 share_link.id，job_fair 类型存 job_fair.id",
            example = "1853216789901234576")
    @TableField("target_id")
    private String targetId;

    @Schema(description = "父评论 ID；为空表示顶级评论", example = "1853216789901234574")
    @TableField("parent_id")
    private String parentId;

    @Schema(description = "评论人用户 ID；匿名评论为空", example = "1853216789901234500")
    @TableField("user_id")
    private String userId;

    @Schema(description = "展示昵称：登录用户取昵称/用户名，匿名评论由访问者填写", example = "求职的小张")
    private String nickname;

    @Schema(description = "匿名评论留下的联系方式；仅创建者可见", example = "hr@example.com")
    private String contact;

    @Schema(description = "评论正文，必填，最长 1000 字符", example = "面试流程很快，三轮技术面加 HR 面")
    private String content;

    @Schema(description = "是否为匿名评论", example = "false")
    private Boolean anonymous;

    @Schema(description = "累计点赞数；数据库保留权威计数", example = "3")
    private Long likes;

    @Schema(description = "累计点踩数；数据库保留权威计数", example = "0")
    private Long dislikes;

    @Schema(description = "是否可用：false 时不再展示", example = "true")
    private Boolean enabled;

    @Schema(description = "评论时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
