package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Optional;

/**
 * 修改待处理事项。修改不使用 requestId（仅新增时用于防重复插入）。
 */
@Data
public class PendingEventUpdateDTO {

    /**
     * 公司搜索选中的投递记录编号。区分三种情况：
     * 字段缺失（null）保持原关联；Optional.empty 表示显式清空关联
     * （手工修改公司名时前端提交 applicationId: null）；
     * Optional.of(id) 表示关联到指定投递。
     */
    @Positive(message = "投递记录编号不正确")
    private Optional<Long> applicationId;

    @NotBlank(message = "请输入公司名称")
    @Size(max = 255, message = "公司名称不能超过 255 个字符")
    private String companyName;

    @NotBlank(message = "请选择事项类型")
    @Pattern(regexp = DomainConstants.EVENT_TYPE_PATTERN, message = "事项类型不存在")
    private String eventType;

    @NotBlank(message = "请选择起始时间")
    private String startAt;

    @NotBlank(message = "请选择终止时间")
    private String endAt;

    @NotBlank(message = "请输入投递链接")
    @Size(max = 2048, message = "投递链接不能超过 2048 个字符")
    private String link;

    @Size(max = 2000, message = "备注不能超过 2000 个字符")
    private String notes;
}
