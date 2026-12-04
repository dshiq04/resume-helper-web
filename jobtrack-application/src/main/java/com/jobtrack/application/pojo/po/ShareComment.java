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
 * 分享页评论（支持回复）。
 *
 * <p>非匿名评论写入登录用户 ID；匿名评论 userId 为空、
 * 由访问者自行提供昵称（nickname）。赞/踩总数由月度合并任务维护。</p>
 */
@Data
@TableName("share_comment")
public class ShareComment {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @TableField("share_link_id")
    private String shareLinkId;

    /** 父评论 ID：为空表示顶级评论，非空表示对某条评论的回复。 */
    @TableField("parent_id")
    private String parentId;

    /** 评论人用户 ID；匿名评论为 null。 */
    @TableField("user_id")
    private String userId;

    /** 展示昵称：登录用户用昵称/用户名，匿名评论由访问者填写。 */
    private String nickname;

    /** 匿名评论的联系方式（仅链接创建者可见）。 */
    private String contact;

    private String content;

    /** 累计点赞（MySQL 权威值，月度合并）。 */
    private Long likes;

    /** 累计点踩。 */
    private Long dislikes;

    /** 是否可用：创建者删除/管理员下线后置为 false，前端不再显示。 */
    private Boolean enabled;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
