package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Optional;

/**
 * 修改待处理事项。修改不使用 requestId（仅新增时用于防重复插入）。
 */
@Data
@Schema(description = "修改待处理事项：PUT /api/applications/pending-events/{id} 的请求体。"
        + "不使用 requestId（仅新增时用于防重复插入），除关联投递外其余字段整体覆盖")
public class PendingEventUpdateDTO {

    /**
     * 公司搜索选中的投递记录编号。区分三种情况：
     * 字段缺失（null）保持原关联；Optional.empty 表示显式清空关联
     * （手工修改公司名时前端提交 applicationId: null）；
     * Optional.of(id) 表示关联到指定投递。
     */
    @Schema(description = "关联的投递记录 ID，三态语义：请求中缺失该字段表示保持原关联；"
            + "显式提交 applicationId: null 表示解除关联（手工修改公司名时前端这样提交）；"
            + "提交编号则改绑到该投递。改绑或解除时服务端会先按原事项类型回退旧投递的状态",
            example = "1853216789901234567")
    private Optional<String> applicationId;

    @Schema(description = "公司名称，必填，去空格后最长 255 字符；整体覆盖原名称",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "阿里巴巴")
    @NotBlank(message = "请输入公司名称")
    @Size(max = 255, message = "公司名称不能超过 255 个字符")
    private String companyName;

    @Schema(description = "事项类型，必填：pending 待定 / written 笔试 / interview 面试；"
            + "改绑投递后按新类型重新决定是否提升该投递状态",
            allowableValues = {"pending", "written", "interview"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "written")
    @NotBlank(message = "请选择事项类型")
    @Pattern(regexp = DomainConstants.EVENT_TYPE_PATTERN, message = "事项类型不存在")
    private String eventType;

    @Schema(description = "事项开始时间，必填字符串：支持 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss 和带偏移的 ISO-8601，"
            + "服务端统一换算到服务器时区",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-12 10:00:00")
    @NotBlank(message = "请选择起始时间")
    private String startAt;

    @Schema(description = "事项结束时间，必填，格式同 startAt，且必须晚于 startAt",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-12 11:30:00")
    @NotBlank(message = "请选择终止时间")
    private String endAt;

    @Schema(description = "投递链接，必填，最长 2048 字符；整体覆盖原链接",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://talent.alibaba.com/off-campus/position-detail?positionId=100000000000")
    @NotBlank(message = "请输入投递链接")
    @Size(max = 2048, message = "投递链接不能超过 2048 个字符")
    private String link;

    @Schema(description = "备注，选填，最长 2000 字符；传 null 或空白字符串表示清空备注",
            example = "笔试链接有效期 48 小时")
    @Size(max = 2000, message = "备注不能超过 2000 个字符")
    private String notes;
}
