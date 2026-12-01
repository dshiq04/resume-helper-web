package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增待处理事项。除备注外全部必填；requestId 为前端生成的 UUID，
 * 作为数据库唯一索引防止连续提交重复插入。
 */
@Data
public class PendingEventDTO {

    @NotBlank(message = "缺少唯一请求标识")
    @Size(max = 64, message = "请求标识过长")
    private String requestId;

    /** 公司搜索选中的投递记录编号；纯手工输入时不传，后端不做状态同步。 */
    @Positive(message = "投递记录编号不正确")
    private Long applicationId;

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
