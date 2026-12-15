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
 * 分享链接与评论的赞/踩明细。
 *
 * <p>日常点赞/踩主要记录在 Redis 集合中（key 为目标 + 反应类型，成员为
 * 操作者标识），每月定时任务把集合成员合并进本表并刷新总数列。</p>
 *
 * <p>actorKey 是操作者唯一键：登录用户为 {@code user:{userId}}，
 * 匿名访客为 {@code visitor:{visitorId}}；actorUserId 仅为登录用户记录，
 * 便于本人端查看“谁点了赞/踩”。</p>
 */
@Data
@TableName("share_reaction")
@Schema(description = "赞踩明细：分享链接或评论上的一次点赞 / 点踩记录，对应 share_reaction 表。"
        + "实时数据在 Redis，每月定时任务把成员合并进本表；不直接作为接口返回模型")
public class ShareReaction {

    @Schema(description = "赞踩明细 ID（雪花算法字符串）", example = "1853216789901234577")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 反应目标类型：link（分享链接）或 comment（评论）。 */
    @Schema(description = "反应目标类型：link 分享链接 / comment 评论；与 targetId、actorKey 组成唯一索引",
            allowableValues = {"link", "comment"}, example = "link")
    private String targetType;

    /** 目标 ID：link 类型存 share_link.id，comment 类型存 comment_record.id。 */
    @Schema(description = "目标 ID：targetType 为 link 时存 share_link.id，"
            + "为 comment 时存 comment_record.id", example = "1853216789901234576")
    @TableField("target_id")
    private String targetId;

    @Schema(description = "操作者唯一键：登录用户为 user:{userId}，匿名访客为 visitor:{visitorId}，"
            + "最长 80 字符；同一操作者对同一目标只保留一行", example = "visitor:9f2c1a7e5b",
            accessMode = Schema.AccessMode.READ_ONLY)
    @TableField("actor_key")
    private String actorKey;

    @Schema(description = "登录用户的用户 ID，匿名访客为空；便于本人端查看谁点了赞或踩",
            example = "1853216789901234500")
    @TableField("actor_user_id")
    private String actorUserId;

    /** 反应类型：like / dislike。 */
    @Schema(description = "反应类型：like 点赞 / dislike 点踩；同一操作者改选另一种时会覆盖原记录",
            allowableValues = {"like", "dislike"}, example = "like")
    private String reaction;

    /** 合并归属月份，格式 yyyy-MM。 */
    @Schema(description = "合并归属月份，格式 yyyy-MM，由月度任务按上一个自然月写入",
            example = "2026-11", accessMode = Schema.AccessMode.READ_ONLY)
    private String month;

    @Schema(description = "记录落库时间（即月度合并时间，非点赞时间），由 MyBatis-Plus 自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T03:00:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
