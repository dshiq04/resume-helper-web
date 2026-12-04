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
public class ShareReaction {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 反应目标类型：link（分享链接）或 comment（评论）。 */
    private String targetType;

    /** 目标 ID：link 类型存 share_link.id，comment 类型存 share_comment.id。 */
    @TableField("target_id")
    private String targetId;

    @TableField("actor_key")
    private String actorKey;

    @TableField("actor_user_id")
    private String actorUserId;

    /** 反应类型：like / dislike。 */
    private String reaction;

    /** 合并归属月份，格式 yyyy-MM。 */
    private String month;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
