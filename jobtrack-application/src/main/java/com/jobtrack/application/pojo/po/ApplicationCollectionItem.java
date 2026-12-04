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
 * 投递集与投递的父子关系。同一投递集内同一条投递只允许出现一次
 * （数据库唯一索引 (collection_id, application_id) 兜底）。
 */
@Data
@TableName("application_collection_item")
public class ApplicationCollectionItem {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @TableField("collection_id")
    private String collectionId;

    @TableField("application_id")
    private String applicationId;

    /** 展示顺序：创建/新增时按选择顺序递增。 */
    @TableField("sort_order")
    private Integer sortOrder;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
