package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 投递集子项：父子关系行 + 投递详情，供编辑弹窗表格展示。
 */
@Data
@Schema(description = "投递集子项：application_collection_item 父子关系行加投递详情，"
        + "供投递集分页接口返回、编辑弹窗表格展示")
public class ApplicationCollectionItemVO {

    @Schema(description = "投递集明细行 ID（父子关系表主键），移除该投递时使用",
            example = "1853216789901234570")
    private String id;

    @Schema(description = "所属投递集 ID", example = "1853216789901234569")
    private String collectionId;

    @Schema(description = "关联的投递记录 ID", example = "1853216789901234567")
    private String applicationId;

    @Schema(description = "在投递集内的展示顺序：生成投递集时按选择顺序从 0 递增，"
            + "追加时取当前最大顺序加 1；列表按它升序、相同时按明细创建时间升序",
            example = "0", accessMode = Schema.AccessMode.READ_ONLY)
    private Integer sortOrder;

    @Schema(description = "投递记录详情，含服务端查询后补算的 statusDays 与 screeningDays；"
            + "投递已被删除的明细行不会出现在结果中",
            accessMode = Schema.AccessMode.READ_ONLY)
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
