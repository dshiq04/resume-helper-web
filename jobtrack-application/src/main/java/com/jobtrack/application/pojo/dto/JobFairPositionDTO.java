package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 招聘会意向岗位：随意向企业新增 / 修改一起提交。
 *
 * <p>岗位名称必填（服务端在空白行被过滤后再校验），工作地点与薪资可选。
 * 前端以表格形式维护，一个企业可以提交多个岗位。</p>
 */
@Data
@Schema(description = "招聘会意向岗位：随意向企业新增 / 修改一起提交，企业下可包含多个岗位")
public class JobFairPositionDTO {

    @Schema(description = "岗位名称，必填，最长 128 字符", example = "Java 后端开发工程师")
    @Size(max = 128, message = "岗位名称不能超过 128 个字符")
    private String position;

    @Schema(description = "工作地点，可选，最长 128 字符", example = "深圳 / 南山")
    @Size(max = 128, message = "工作地点不能超过 128 个字符")
    private String location;

    @Schema(description = "薪资，可选，最长 64 字符", example = "18-25K·14 薪")
    @Size(max = 64, message = "薪资不能超过 64 个字符")
    private String salary;

    @Schema(description = "岗位要求，可选，最长 1000 字符",
            example = "熟悉 Java、Spring Boot，有后端项目经验")
    @Size(max = 1000, message = "岗位要求不能超过 1000 个字符")
    private String requirement;
}
