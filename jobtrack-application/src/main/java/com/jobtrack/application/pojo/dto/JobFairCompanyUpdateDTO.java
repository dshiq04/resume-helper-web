package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 修改招聘会意向企业请求：字段与新增一致。
 *
 * <p>修改同样要求企业名称与展位合法；招聘会已开始或已结束时拒绝修改。
 * 每次修改使用新的 requestId，重复提交会被拒绝。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "修改招聘会意向企业：PUT /api/job-fairs/{id}/companies/{companyId} 的请求体，"
        + "字段与新增一致。招聘会已开始或已结束时拒绝修改")
public class JobFairCompanyUpdateDTO extends JobFairCompanyCreateDTO {
}
