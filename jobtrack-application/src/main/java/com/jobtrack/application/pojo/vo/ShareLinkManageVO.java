package com.jobtrack.application.pojo.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 本人端「投递分享」管理页列表项：
 * 链接信息 + 投递摘要 + 赞/踩（Redis+MySQL 合并）与评论计数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ShareLinkManageVO extends ShareLinkVO {

    /** 所属投递摘要；投递集分享时 companyName 为投递集名称。 */
    private String companyName;
    private String position;
    private Integer year;
    private String category;
    private String status;

    /** 投递集摘要（仅 shareType = collection 时有值）。 */
    private String collectionName;
    private Long collectionItemCount;

    /** 评论条数（含回复，不含已删除）。 */
    private long commentCount;
}
