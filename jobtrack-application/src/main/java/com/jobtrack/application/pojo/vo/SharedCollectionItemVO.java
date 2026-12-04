package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 分享页投递集中的一条投递：投递内容 + 状态时间线。
 */
@Data
@Schema(description = "分享页投递集条目：SharedApplicationViewVO.collectionItems 中的单条投递（访客脱敏视图），"
        + "含投递内容与时线；关联投递已被移入回收站时整条跳过不返回")
public class SharedCollectionItemVO {

    @Schema(description = "投递集子项编号（application_collection_items.id）",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234570")
    private String itemId;

    @Schema(description = "该子项对应的投递记录编号",
            accessMode = Schema.AccessMode.READ_ONLY, example = "1853216789901234560")
    private String applicationId;

    @Schema(description = "集内手动排序序号，升序展示，与分享页翻页顺序一致",
            accessMode = Schema.AccessMode.READ_ONLY, example = "0")
    private Integer sortOrder;

    @Schema(description = "投递完整内容，与本人端详情一致但不含租户编号等内部字段",
            accessMode = Schema.AccessMode.READ_ONLY)
    private ApplicationRecord application;

    @Schema(description = "该投递的状态时间线", accessMode = Schema.AccessMode.READ_ONLY)
    private HistoryVO history;
}
