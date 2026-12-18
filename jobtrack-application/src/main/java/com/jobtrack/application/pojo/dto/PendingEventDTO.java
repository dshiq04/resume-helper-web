package com.jobtrack.application.pojo.dto;

import com.jobtrack.common.constant.DomainConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增待处理事项。除备注外全部必填；防重复提交的请求 ID 由请求头 X-Request-Id 携带。
 */
@Data
@Schema(description = "新增待处理事项：POST /api/applications/pending-events 的请求体，供仪表盘笔试/面试提醒使用；"
        + "除 applicationId 与 notes 外全部必填，请求 ID 由请求头 X-Request-Id 携带")
public class PendingEventDTO {

    /** 公司搜索选中的投递记录编号；纯手工输入时不传，后端不做状态同步。 */
    @Schema(description = "关联的投递记录 ID（纯数字串，最长 50 位），选填：公司搜索联想选中时回填；"
            + "纯手工输入公司名时不传，服务端就不会改动任何投递的状态", example = "1853216789901234567")
    @Pattern(regexp = "^[0-9]{1,50}$", message = "投递记录编号不正确")
    private String applicationId;

    @Schema(description = "事项对应的公司名称，必填，去空格后最长 255 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "阿里巴巴")
    @NotBlank(message = "请输入公司名称")
    @Size(max = 255, message = "公司名称不能超过 255 个字符")
    private String companyName;

    @Schema(description = "事项类型，必填：pending 待定 / written 笔试 / interview 面试。"
            + "pending 且未关联投递时服务端自动补建一条正式投递（招聘季按起始时间推断）；"
            + "若该企业已存在待定投递或待定事项则拒绝新增；"
            + "written 与 interview 且已关联投递时按阶段优先级提升该投递状态，并逐轮记录时间线",
            allowableValues = {"pending", "written", "interview"},
            requiredMode = Schema.RequiredMode.REQUIRED, example = "interview")
    @NotBlank(message = "请选择事项类型")
    @Pattern(regexp = DomainConstants.EVENT_TYPE_PATTERN, message = "事项类型不存在")
    private String eventType;

    @Schema(description = "事项开始时间，必填字符串：支持 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss 和带偏移的 ISO-8601，"
            + "服务端统一换算到服务器时区，用于日历与到期提醒",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-10 14:30:00")
    @NotBlank(message = "请选择起始时间")
    private String startAt;

    @Schema(description = "事项结束时间，必填，格式同 startAt，且必须晚于 startAt",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-10 16:00:00")
    @NotBlank(message = "请选择终止时间")
    private String endAt;

    @Schema(description = "投递/笔试链接；类型为面试时作为面试地点（链接）。必填，最长 2048 字符；补建正式投递时一并写入",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://talent.alibaba.com/off-campus/position-detail?positionId=100000000000")
    @NotBlank(message = "请输入投递链接")
    @Size(max = 2048, message = "投递链接不能超过 2048 个字符")
    private String link;

    @Schema(description = "备注，选填，最长 2000 字符；参与待处理事项的关键字搜索",
            example = "二面技术面，视频会议链接已发邮件")
    @Size(max = 2000, message = "备注不能超过 2000 个字符")
    private String notes;
}
