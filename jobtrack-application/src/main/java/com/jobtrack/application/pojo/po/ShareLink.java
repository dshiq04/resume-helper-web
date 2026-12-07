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
 * 投递只读分享链接。
 *
 * <p>share_uuid 是对外暴露的唯一标识（非主键），前端路由为
 * {@code /resume-detail/{shareUuid}}；真实投递 ID 只存在于此表中。
 * 赞/踩总数由每月定时任务从 Redis 合并写入。</p>
 */
@Data
@TableName("share_link")
@Schema(description = "分享链接：一条投递或一个投递集对外暴露的只读分享入口，对应 share_link 表。"
        + "真实投递 ID 只保存在本表，公开访问一律使用 share_uuid；软删除只把 enabled 置为 false")
public class ShareLink {

    /** 分享单条投递。 */
    public static final String TYPE_APPLICATION = "application";

    /** 分享投递集（多条投递）。 */
    public static final String TYPE_COLLECTION = "collection";

    @Schema(description = "分享链接 ID（雪花算法字符串），赞踩明细以它作为目标编号",
            example = "1853216789901234576")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 对外唯一标识：前端路由 /resume-detail/{uuid}，查询投递 ID 的钥匙。 */
    @Schema(description = "对外唯一标识（UUID），前端路由 /resume-detail/{uuid}；"
            + "公开访问凭它换取投递内容，数据库唯一索引", example = "4f7d2c91-8b3a-4e6f-9d10-2c5a7be1f884")
    @TableField("share_uuid")
    private String shareUuid;

    /** 前端生成的唯一请求标识，用于识别重复生成分享链接的请求。 */
    @Schema(description = "前端生成的唯一请求标识（UUID），数据库唯一索引用于拦截重复生成请求；"
            + "存量记录与投递集自动创建的链接为空", example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
    @TableField("request_id")
    private String requestId;

    /** application / collection，默认按单条投递分享。 */
    @Schema(description = "分享目标类型：application 分享单条投递 / collection 分享投递集，"
            + "为空时按 application 处理", allowableValues = {"application", "collection"},
            example = "application")
    @TableField("share_type")
    private String shareType;

    /** 单条投递分享时的投递编号；投递集分享时为空。 */
    @Schema(description = "单条投递分享时对应的投递记录 ID；投递集分享时为空",
            example = "1853216789901234567")
    @TableField("application_id")
    private String applicationId;

    /** 投递集分享时的投递集编号；单条投递分享时为空。 */
    @Schema(description = "投递集分享时对应的投递集 ID；单条投递分享时为空",
            example = "1853216789901234570")
    @TableField("collection_id")
    private String collectionId;

    /** 是否公开可见；未公开时必须设置访问密码。 */
    @Schema(description = "是否公开可见：true 任何拿到链接的人可看，"
            + "false 必须设置访问密码才能打开", example = "true")
    @TableField("is_public")
    private Boolean isPublic;

    /** 未公开链接的访问密码：明文保存，最多 6 位，区分大小写。 */
    @Schema(description = "未公开链接的访问密码：明文保存，最多 6 位、区分大小写，"
            + "公开时清空为 NULL；只在链接创建者本人的管理接口回显，公开分享接口不返回", example = "8421")
    @TableField(value = "access_password", updateStrategy = FieldStrategy.ALWAYS)
    private String password;

    @Schema(description = "是否允许访客评论，关闭后分享页隐藏评论入口", example = "true")
    @TableField("allow_comment")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名（未登录）评论，开启前必须先开启评论", example = "false")
    @TableField("allow_anonymous_comment")
    private Boolean allowAnonymousComment;

    /** 软开关：创建者可随时停用链接。 */
    @Schema(description = "软开关：创建者可随时停用链接，停用后公开访问立即被拒绝而记录保留",
            example = "true")
    private Boolean enabled;

    /** 生效起始时间，null 表示不限制。 */
    @Schema(description = "生效起始时间，服务器时区的 ISO-8601，为空表示不限制",
            example = "2026-12-01T00:00:00")
    @TableField("start_at")
    private LocalDateTime startAt;

    /** 生效结束时间，null 表示不限制。 */
    @Schema(description = "生效结束时间，必须晚于起始时间，为空表示长期有效；过期访问返回链接已失效",
            example = "2027-01-31T23:59:59")
    @TableField("end_at")
    private LocalDateTime endAt;

    /** 累计点赞（MySQL 权威值，由月度合并任务写入）。 */
    @Schema(description = "累计点赞数：MySQL 权威值，由每月定时任务从 Redis 合并写入，"
            + "展示时叠加尚未合并的数量", accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    @TableField("total_likes")
    private Long totalLikes;

    /** 累计点踩（同上）。 */
    @Schema(description = "累计点踩数，与 totalLikes 一同由月度合并任务刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2")
    @TableField("total_dislikes")
    private Long totalDislikes;

    @Schema(description = "创建时间，生成链接时由服务层写入当前时间并叠加自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新或月度合并自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
