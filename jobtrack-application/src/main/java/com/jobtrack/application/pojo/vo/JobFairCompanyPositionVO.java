package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFairCompanyPosition;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 招聘会意向岗位视图：按「岗位-工作地点-薪资」组合展示。
 */
@Data
@Schema(description = "招聘会意向岗位：岗位名称、工作地点与薪资，用于组合成标签展示")
public class JobFairCompanyPositionVO {

    @Schema(description = "意向岗位 ID", example = "1853216789901234590")
    private String id;

    @Schema(description = "类型：normal 普通招聘会 / private 私人投递", example = "normal")
    private String type;

    @Schema(description = "是否已投递：true 投递完毕，false 未投递", example = "false")
    private Boolean isFaired;

    @Schema(description = "岗位名称", example = "Java 后端开发工程师")
    private String position;

    @Schema(description = "工作地点", example = "深圳 / 南山")
    private String location;

    @Schema(description = "薪资", example = "18-25K·14 薪")
    private String salary;

    @Schema(description = "岗位要求", example = "熟悉 Java、Spring Boot，有后端项目经验")
    private String requirement;

    @Schema(description = "展示顺序，从 0 开始", example = "0")
    private Integer sortOrder;

    public static JobFairCompanyPositionVO of(JobFairCompanyPosition position) {
        JobFairCompanyPositionVO vo = new JobFairCompanyPositionVO();
        vo.setId(position.getId());
        vo.setType(position.getType() == null
                ? com.jobtrack.application.pojo.po.JobFair.TYPE_NORMAL : position.getType());
        vo.setIsFaired(Boolean.TRUE.equals(position.getIsFaired()));
        vo.setPosition(position.getPosition());
        vo.setLocation(position.getLocation());
        vo.setSalary(position.getSalary());
        vo.setRequirement(position.getRequirement());
        vo.setSortOrder(position.getSortOrder());
        return vo;
    }
}
