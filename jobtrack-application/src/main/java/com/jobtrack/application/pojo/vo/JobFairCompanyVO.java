package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.JobFairCompany;
import com.jobtrack.application.pojo.po.JobFairCompanyPosition;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 招聘会意向企业视图：企业名称与展位为核心信息，其余字段用于补充现场联系与投递记录。
 *
 * <p>意向岗位以列表返回，一个企业可包含多个岗位，页面按「岗位-工作地点-薪资」组合展示。</p>
 */
@Data
@Schema(description = "招聘会意向企业：企业名称与展位为必填项，其余字段为可选的补充信息，"
        + "positions 为该企业下的意向岗位列表")
public class JobFairCompanyVO {

    @Schema(description = "意向企业 ID", example = "1853216789901234580")
    private String id;

    @Schema(description = "所属招聘会 ID", example = "1853216789901234570")
    private String jobFairId;

    @Schema(description = "类型：normal 普通招聘会 / private 私人投递", example = "normal")
    private String type;

    @Schema(description = "是否已投递：true 投递完毕，false 未投递", example = "false")
    private Boolean isFaired;

    @Schema(description = "企业名称", example = "深圳市某某科技有限公司")
    private String companyName;

    @Schema(description = "展位号", example = "A-031")
    private String booth;

    @Schema(description = "所属行业", example = "互联网 / 软件")
    private String industry;

    @Schema(description = "意向岗位（旧字段，兼容保留；等于第一个岗位的名称）",
            example = "Java 后端开发工程师", deprecated = true)
    private String position;

    @Schema(description = "意向岗位列表：一个企业一组岗位，每个岗位包含岗位名称、工作地点与薪资",
            accessMode = Schema.AccessMode.READ_ONLY)
    private List<JobFairCompanyPositionVO> positions;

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
        return of(company, List.of());
    }

    public static JobFairCompanyVO of(JobFairCompany company,
                                      List<JobFairCompanyPosition> companyPositions) {
        JobFairCompanyVO vo = new JobFairCompanyVO();
        vo.setId(company.getId());
        vo.setJobFairId(company.getJobFairId());
        vo.setType(company.getType() == null
                ? com.jobtrack.application.pojo.po.JobFair.TYPE_NORMAL : company.getType());
        vo.setIsFaired(Boolean.TRUE.equals(company.getIsFaired()));
        vo.setCompanyName(company.getCompanyName());
        vo.setBooth(company.getBooth());
        vo.setIndustry(company.getIndustry());
        vo.setContact(company.getContact());
        vo.setContactPhone(company.getContactPhone());
        vo.setRemark(company.getRemark());
        vo.setCreatedAt(company.getCreatedAt());
        vo.setUpdatedAt(company.getUpdatedAt());

        List<JobFairCompanyPositionVO> positions = new ArrayList<>();
        if (companyPositions != null) {
            for (JobFairCompanyPosition position : companyPositions) {
                positions.add(JobFairCompanyPositionVO.of(position));
            }
        }
        vo.setPositions(positions);
        // 旧字段取第一个岗位；没有岗位时留空，避免展示已删除的旧岗位。
        vo.setPosition(positions.isEmpty() ? null : positions.get(0).getPosition());
        return vo;
    }
}
