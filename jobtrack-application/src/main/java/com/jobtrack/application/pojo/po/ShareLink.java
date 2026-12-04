package com.jobtrack.application.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 投递只读分享链接。
 *
 * <p>share_uuid 是对外暴露的唯一标识（非主键），前端路由为
 * {@code /resume-detail/{shareUuid}}；真实投递 ID 只存在于此表中。
 * 赞/踩总数由每月定时任务从 Redis 合并写入。</p>
 */
@Data
@TableName("share_link")
public class ShareLink {

    /** 分享单条投递。 */
    public static final String TYPE_APPLICATION = "application";

    /** 分享投递集（多条投递）。 */
    public static final String TYPE_COLLECTION = "collection";

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 对外唯一标识：前端路由 /resume-detail/{uuid}，查询投递 ID 的钥匙。 */
    @TableField("share_uuid")
    private String shareUuid;

    /** 前端生成的唯一请求标识，用于识别重复生成分享链接的请求。 */
    @TableField("request_id")
    private String requestId;

    /** application / collection，默认按单条投递分享。 */
    @TableField("share_type")
    private String shareType;

    /** 单条投递分享时的投递编号；投递集分享时为空。 */
    @TableField("application_id")
    private String applicationId;

    /** 投递集分享时的投递集编号；单条投递分享时为空。 */
    @TableField("collection_id")
    private String collectionId;

    /** 是否公开可见；未公开时必须设置访问密码。 */
    @TableField("is_public")
    private Boolean isPublic;

    /** 未公开链接的访问密码：明文保存，最多 6 位，区分大小写。 */
    @TableField(value = "access_password", updateStrategy = FieldStrategy.ALWAYS)
    private String password;

    @TableField("allow_comment")
    private Boolean allowComment;

    @TableField("allow_anonymous_comment")
    private Boolean allowAnonymousComment;

    /** 软开关：创建者可随时停用链接。 */
    private Boolean enabled;

    /** 生效起始时间，null 表示不限制。 */
    @TableField("start_at")
    private LocalDateTime startAt;

    /** 生效结束时间，null 表示不限制。 */
    @TableField("end_at")
    private LocalDateTime endAt;

    /** 累计点赞（MySQL 权威值，由月度合并任务写入）。 */
    @TableField("total_likes")
    private Long totalLikes;

    /** 累计点踩（同上）。 */
    @TableField("total_dislikes")
    private Long totalDislikes;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
