package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import lombok.Data;

/**
 * 分享页投递集中的一条投递：投递内容 + 状态时间线。
 */
@Data
public class SharedCollectionItemVO {

    private String itemId;
    private String applicationId;
    private Integer sortOrder;
    private ApplicationRecord application;
    private HistoryVO history;
}
