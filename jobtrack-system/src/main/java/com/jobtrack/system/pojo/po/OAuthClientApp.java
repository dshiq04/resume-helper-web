package com.jobtrack.system.pojo.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * OAuth 2.1 授权应用：管理员维护的单点登录接入应用，业务 ID 即 OAuth client_id。
 */
@Data
@TableName("oauth_client_app")
@Schema(description = "OAuth 2.1 授权应用：业务 ID 即 OAuth client_id，名称支持多语言，图片加密保存于 S3")
public class OAuthClientApp {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String businessId;

    private Boolean enabled;

    /** JSON 数组：[{"locale":"zh-CN","name":"..."}] */
    private String nameI18n;

    /** JSON 数组：允许的回调地址 */
    private String redirectUris;

    /** 空格分隔的授权范围 */
    private String scopes;

    private Integer sortOrder;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageKey;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageExtension;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageContentType;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long imageSize;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String imageOriginalName;

    private String createdBy;

    private String updatedBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
