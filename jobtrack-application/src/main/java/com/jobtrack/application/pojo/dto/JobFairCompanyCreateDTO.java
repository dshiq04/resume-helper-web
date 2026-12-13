package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 新增招聘会意向企业请求。
 *
 * <p>企业名称与展位为必填；行业、联系人、电话与备注可选。
 * 意向岗位以列表形式提交，一个企业可以维护多个「岗位-工作地点-薪资」。
 * requestId 不再放在请求体中，由 axios 通过请求头 {@code X-Request-Id} 发送，
 * 服务端写入数据库唯一索引用于识别二次请求。</p>
 */
@Data
@Schema(description = "新增招聘会意向企业：POST /api/job-fairs/{id}/companies 的请求体。"
        + "企业名称与展位必填；防重复提交的 requestId 由请求头 X-Request-Id 发送，不放在请求体中")
public class JobFairCompanyCreateDTO {

    @Schema(description = "企业名称，必填，最长 128 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "深圳市某某科技有限公司")
    @NotBlank(message = "请输入企业名称")
    @Size(max = 128, message = "企业名称不能超过 128 个字符")
    private String companyName;

    @Schema(description = "展位号，必填，最长 64 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "A-031")
    @NotBlank(message = "请输入展位")
    @Size(max = 64, message = "展位不能超过 64 个字符")
    private String booth;

    @Schema(description = "所属行业，可选，最长 64 字符", example = "互联网 / 软件")
    @Size(max = 64, message = "行业不能超过 64 个字符")
    private String industry;

    @Schema(description = "意向岗位，可选，最长 128 字符（旧字段，仅用于兼容；新数据请使用 positions）",
            example = "Java 后端开发工程师", deprecated = true)
    @Size(max = 128, message = "意向岗位不能超过 128 个字符")
    private String position;

    @Schema(description = "意向岗位列表，一个企业可维护多个岗位，最多 50 个")
    @Valid
    @Size(max = 50, message = "意向岗位最多 50 个")
    private List<JobFairPositionDTO> positions;

    @Schema(description = "联系人，可选，最长 64 字符", example = "张女士")
    @Size(max = 64, message = "联系人不能超过 64 个字符")
    private String contact;

    @Schema(description = "联系电话，可选，最长 64 字符", example = "0755-12345678")
    @Size(max = 64, message = "联系电话不能超过 64 个字符")
    private String contactPhone;

    @Schema(description = "备注：投递要求、薪资范围、面试流程等，可选，最长 500 字符",
            example = "现场笔试，需携带纸质简历")
    @Size(max = 500, message = "备注不能超过 500 个字符")
    private String remark;
}
