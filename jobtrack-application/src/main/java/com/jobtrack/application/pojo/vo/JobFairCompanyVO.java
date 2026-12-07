package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFairCompany;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 招聘会意向企业视图：企业名称与展位为核心信息，其余字段用于补充现场联系与投递记录。
 */
@Data
@Schema(description = "招聘会意向企业：企业名称与展位为必填项，其余字段为可选的补充信息")
public class JobFairCompanyVO {

    @Schema(description = "意向企业 ID", example = "1853216789901234580")
    private String id;

    @Schema(description = "所属招聘会 ID", example = "1853216789901234570")
    private String jobFairId;

    @Schema(description = "企业名称", example = "深圳市某某科技有限公司")
    private String companyName;

    @Schema(description = "展位号", example = "A-031")
    private String booth;

    @Schema(description = "所属行业", example = "互联网 / 软件")
    private String industry;

    @Schema(description = "意向岗位", example = "Java 后端开发工程师")
    private String position;

    @Schema(description = "联系人", example = "张女士")
    private String contact;

    @Schema(description = "联系电话", example = "0755-12345678")
    private String contactPhone;

    @Schema(description = "备注", example = "现场笔试，需携带纸质简历")
    private String remark;

    @Schema(description = "创建时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-01T09:30:00")
    private LocalDateTime createdAt;

    @Schema(description = "最后修改时间", accessMode = Schema.AccessMode.READ_ONLY,
            example = "2026-12-05T18:12:00")
    private LocalDateTime updatedAt;

    public static JobFairCompanyVO of(JobFairCompany company) {
        JobFairCompanyVO vo = new JobFairCompanyVO();
        vo.setId(company.getId());
        vo.setJobFairId(company.getJobFairId());
        vo.setCompanyName(company.getCompanyName());
        vo.setBooth(company.getBooth());
        vo.setIndustry(company.getIndustry());
        vo.setPosition(company.getPosition());
        vo.setContact(company.getContact());
        vo.setContactPhone(company.getContactPhone());
        vo.setRemark(company.getRemark());
        vo.setCreatedAt(company.getCreatedAt());
        vo.setUpdatedAt(company.getUpdatedAt());
        return vo;
    }
}
