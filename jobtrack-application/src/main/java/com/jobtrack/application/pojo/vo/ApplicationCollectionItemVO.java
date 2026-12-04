package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import lombok.Data;

/**
 * 投递集子项：父子关系行 + 投递详情，供编辑弹窗表格展示。
 */
@Data
public class ApplicationCollectionItemVO {

    private String id;
    private String collectionId;
    private String applicationId;
    private Integer sortOrder;
    private ApplicationRecord application;

    public static ApplicationCollectionItemVO of(ApplicationCollectionItem item,
                                                 ApplicationRecord record) {
        ApplicationCollectionItemVO vo = new ApplicationCollectionItemVO();
        vo.setId(item.getId());
        vo.setCollectionId(item.getCollectionId());
        vo.setApplicationId(item.getApplicationId());
        vo.setSortOrder(item.getSortOrder());
        vo.setApplication(record);
        return vo;
    }
}
