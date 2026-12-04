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
 * 投递集：把多条投递聚合为一个可分享的只读集合。
 *
 * <p>投递集本身没有对外地址，对外分享复用 {@code share_link} 表，
 * 通过 {@code share_type = collection} 与 {@code collection_id} 关联。</p>
 */
@Data
@TableName("application_collection")
@Schema(description = "投递集：把多条投递聚合为一个可分享的只读集合，对应 application_collection 表。"
        + "本身没有对外地址，分享仍复用 share_link 表；创建时必须至少选中 2 条不同投递")
public class ApplicationCollection {

    @Schema(description = "投递集 ID（雪花算法字符串），修改、删除与追加投递都使用它",
            example = "1853216789901234570")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 前端生成的唯一请求标识，数据库唯一索引用于防止重复提交。 */
    @Schema(description = "前端生成的唯一请求标识（UUID），数据库唯一索引用于拦截重复提交；"
            + "关闭新增窗口后前端作废该标识并重新生成", example = "6f1c1b2e-5a4d-4c9f-9a77-2d0e8f3c4b51")
    @TableField("request_id")
    private String requestId;

    @Schema(description = "投递集名称，必填，最长 128 字符", example = "2027 届秋招大厂投递汇总")
    private String name;

    @Schema(description = "是否公开可见：true 任何拿到链接的人可看，false 必须输入访问密码",
            example = "true")
    @TableField("is_public")
    private Boolean isPublic;

    /** 未公开投递集的访问密码：明文保存，最多 6 位。 */
    @Schema(description = "未公开投递集的访问密码：明文保存，最多 6 位、区分大小写，"
            + "公开时清空为 NULL；仅创建者本人的管理接口回显，公开分享接口不返回", example = "8421")
    @TableField(value = "access_password", updateStrategy = FieldStrategy.ALWAYS)
    private String password;

    @Schema(description = "是否允许访客评论，关闭后分享页隐藏评论入口", example = "true")
    @TableField("allow_comment")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名（未登录）评论，开启前必须先开启评论", example = "false")
    @TableField("allow_anonymous_comment")
    private Boolean allowAnonymousComment;

    @Schema(description = "软开关：false 表示已停用，分享链接立即失效但记录保留", example = "true")
    private Boolean enabled;

    @Schema(description = "有效期起始时间，必填，服务器时区的 ISO-8601", example = "2026-12-01T00:00:00")
    @TableField("start_at")
    private LocalDateTime startAt;

    @Schema(description = "有效期结束时间，必填且必须晚于起始时间，过期后分享页不可访问",
            example = "2027-01-31T23:59:59")
    @TableField("end_at")
    private LocalDateTime endAt;

    @Schema(description = "累计点赞数：MySQL 权威值，由每月定时任务从 Redis 合并写入，客户端无需提交",
            accessMode = Schema.AccessMode.READ_ONLY, example = "12")
    @TableField("total_likes")
    private Long totalLikes;

    @Schema(description = "累计点踩数：MySQL 权威值，与 totalLikes 一同由月度任务合并",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2")
    @TableField("total_dislikes")
    private Long totalDislikes;

    @Schema(description = "创建时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间，每次更新自动刷新",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-05T18:12:00")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
