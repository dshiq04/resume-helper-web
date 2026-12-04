package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 事项表单公司搜索联想项：只返回下拉展示与回填所需的字段
 * （编号、企业名称、投递类型、年度、当前状态、投递链接）。
 */
@Data
@NoArgsConstructor
public class ApplicationSuggestVO {

    private String id;

    private String companyName;

    private String category;

    /** JSON 输出为 year，与 ApplicationRecord 保持一致。 */
    private Integer year;

    private String status;

    private String link;

    public static ApplicationSuggestVO of(ApplicationRecord record) {
        ApplicationSuggestVO vo = new ApplicationSuggestVO();
        vo.setId(record.getId());
        vo.setCompanyName(record.getCompanyName());
        vo.setCategory(record.getCategory());
        vo.setYear(record.getApplyYear());
        vo.setStatus(record.getStatus());
        vo.setLink(record.getLink());
        return vo;
    }
}
