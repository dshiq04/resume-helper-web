package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 事项表单公司搜索联想项：只返回下拉展示与回填所需的字段
 * （编号、企业名称、投递类型、年度、当前状态、投递链接）。
 */
@Data
@NoArgsConstructor
@Schema(description = "投递联想项：待处理事项表单搜索企业时返回的候选投递，"
        + "只带下拉展示与回填所需的六个字段，按年度降序分页")
public class ApplicationSuggestVO {

    @Schema(description = "投递记录 ID，选中后作为事项的关联投递编号提交",
            example = "1853216789901234567")
    private String id;

    @Schema(description = "企业名称，用于下拉项主文案与输入框回填", example = "字节跳动")
    private String companyName;

    @Schema(description = "投递类型：spring 春招 / autumn 秋招 / internship 实习 / social 社招",
            allowableValues = {"spring", "autumn", "internship", "social"}, example = "autumn")
    private String category;

    /** JSON 输出为 year，与 ApplicationRecord 保持一致。 */
    @Schema(description = "投递所属年度，取自 apply_year，用于下拉项标注届别", example = "2027")
    private Integer year;

    @Schema(description = "该投递的当前状态：pending 待投递 / screening 初筛 / written 笔试 "
            + "/ interview 面试 / offer Offer / rejected 淘汰；事项同步只会提升不会拖回该状态",
            allowableValues = {"pending", "screening", "written", "interview", "offer", "rejected"},
            example = "interview")
    private String status;

    @Schema(description = "投递链接，选中后作为事项链接回填；原样保存不自动补全协议头",
            example = "https://jobs.bytedance.com/experienced/position/7000000000/detail")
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
