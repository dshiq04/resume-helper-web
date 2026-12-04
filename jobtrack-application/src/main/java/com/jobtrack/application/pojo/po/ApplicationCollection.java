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
 * 投递集：把多条投递聚合为一个可分享的只读集合。
 *
 * <p>投递集本身没有对外地址，对外分享复用 {@code share_link} 表，
 * 通过 {@code share_type = collection} 与 {@code collection_id} 关联。</p>
 */
@Data
@TableName("application_collection")
public class ApplicationCollection {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    /** 前端生成的唯一请求标识，数据库唯一索引用于防止重复提交。 */
    @TableField("request_id")
    private String requestId;

    private String name;

    @TableField("is_public")
    private Boolean isPublic;

    /** 未公开投递集的访问密码：明文保存，最多 6 位。 */
    @TableField(value = "access_password", updateStrategy = FieldStrategy.ALWAYS)
    private String password;

    @TableField("allow_comment")
    private Boolean allowComment;

    @TableField("allow_anonymous_comment")
    private Boolean allowAnonymousComment;

    private Boolean enabled;

    @TableField("start_at")
    private LocalDateTime startAt;

    @TableField("end_at")
    private LocalDateTime endAt;

    @TableField("total_likes")
    private Long totalLikes;

    @TableField("total_dislikes")
    private Long totalDislikes;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
