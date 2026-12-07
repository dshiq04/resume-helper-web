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
 * 分享页评论（支持回复）。
 *
 * <p>非匿名评论写入登录用户 ID；匿名评论 userId 为空、
 * 由访问者自行提供昵称（nickname）。赞/踩总数由月度合并任务维护。</p>
 */
@Data
@TableName("share_comment")
@Schema(description = "分享页评论：投递分享链接或投递集下的一条留言 / 回复，对应 share_comment 表。"
        + "登录评论写 userId，匿名评论由访问者自填昵称；评论的赞踩明细另存 share_reaction")
public class ShareComment {

    @Schema(description = "评论 ID（雪花算法字符串），回复与删除评论时使用", example = "1853216789901234575")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属分享链接 ID，关联 share_link.id", example = "1853216789901234576")
    @TableField("share_link_id")
    private String shareLinkId;

    /** 父评论 ID：为空表示顶级评论，非空表示对某条评论的回复。 */
    @Schema(description = "父评论 ID：为空表示顶级评论，非空表示对某条评论的回复；"
            + "被回复的评论必须属于同一链接且仍然有效", example = "1853216789901234575")
    @TableField("parent_id")
    private String parentId;

    /** 评论人用户 ID；匿名评论为 null。 */
    @Schema(description = "评论人的用户 ID；匿名评论为空，据此区分实名与匿名留言",
            example = "1853216789901234500")
    @TableField("user_id")
    private String userId;

    /** 展示昵称：登录用户用昵称/用户名，匿名评论由访问者填写。 */
    @Schema(description = "展示昵称，列长 128 字符、评论请求限制 64 字符：登录用户取昵称或用户名，"
            + "匿名评论由访问者填写且必填", example = "求职的小张")
    private String nickname;

    /** 匿名评论的联系方式（仅链接创建者可见）。 */
    @Schema(description = "匿名评论留下的联系方式，最长 128 字符；"
            + "仅链接创建者本人的分享详情接口返回，公开分享页不下发", example = "hr@example.com")
    private String contact;

    @Schema(description = "评论正文，必填，最长 1000 字符", example = "面试流程很快，三轮技术面加 HR 面")
    private String content;

    /** 累计点赞（MySQL 权威值，月度合并）。 */
    @Schema(description = "累计点赞数：MySQL 权威值，由每月定时任务从 Redis 合并写入，"
            + "展示时会叠加尚未合并的数量", accessMode = Schema.AccessMode.READ_ONLY, example = "3")
    private Long likes;

    /** 累计点踩。 */
    @Schema(description = "累计点踩数，与 likes 一同由月度合并任务刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "0")
    private Long dislikes;

    /** 是否可用：创建者删除/管理员下线后置为 false，前端不再显示。 */
    @Schema(description = "是否可用：创建者删除或管理员下线后置为 false，前端不再显示但记录保留",
            example = "true")
    private Boolean enabled;

    @Schema(description = "评论时间，服务器时区的 ISO-8601，评论树按它升序排列",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
