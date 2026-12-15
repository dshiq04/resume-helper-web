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
 * 投递集与投递的父子关系。同一投递集内同一条投递只允许出现一次
 * （数据库唯一索引 (collection_id, application_id) 兜底）。
 */
@Data
@TableName("application_collection_item")
@Schema(description = "投递集明细：投递集与投递记录的父子关联行，对应 application_collection_item 表。"
        + "同一投递集内同一条投递只能出现一次，投递集分享页的条目顺序即由本表维护")
public class ApplicationCollectionItem {

    @Schema(description = "关联记录 ID（雪花算法字符串）", example = "1853216789901234571")
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    @JsonIgnore
    private String tenantId;

    @Schema(description = "所属投递集 ID，关联 share_link.id（share_type = collection 的投递集记录）",
            example = "1853216789901234570")
    @TableField("collection_id")
    private String collectionId;

    @Schema(description = "被收进的投递记录 ID，关联 applications.id；唯一索引限制同一投递集内不重复",
            example = "1853216789901234567")
    @TableField("application_id")
    private String applicationId;

    /** 展示顺序：创建/新增时按选择顺序递增。 */
    @Schema(description = "展示顺序：创建时按用户选择顺序从 0 递增，追加投递时取当前最大顺序值加 1",
            example = "3")
    @TableField("sort_order")
    private Integer sortOrder;

    @Schema(description = "加入投递集的时间，由 MyBatis-Plus 在插入时自动填充",
            accessMode = Schema.AccessMode.READ_ONLY, example = "2026-12-01T09:30:00")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
