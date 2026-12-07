package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 编辑投递集基本信息：名称、有效期、公开方式、访问密码与评论设置。
 */
@Data
@Schema(description = "编辑投递集：PUT /api/application-collections/{id} 的请求体，整体提交基本信息，"
        + "保存后同步刷新该投递集对应的 share_link 并清除分享门禁缓存")
public class ApplicationCollectionUpdateDTO {

    /** 前端为本次修改新生成的 UUID，用于识别重复修改请求。 */
    @Schema(description = "前端为本次修改新生成的 UUID，必填：与创建同理，命中已存在的标识即判定重复提交并拒绝",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "9b1f2c3d-6e7a-4b8c-9d0e-1f2a3b4c5d6e")
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    @Schema(description = "投递集名称，必填，最长 128 字符；整体覆盖原名称",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027 届秋招大厂汇总")
    @NotBlank(message = "请输入投递集名称")
    @Size(max = 128, message = "投递集名称不能超过 128 个字符")
    private String name;

    @Schema(description = "有效期开始时间，必填，ISO-8601 的日期时间（服务器时区）；早于该时间访问分享页返回尚未开始",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-01T00:00:00")
    @NotNull(message = "请选择有效期开始时间")
    private LocalDateTime startAt;

    @Schema(description = "有效期结束时间，必填，必须晚于 startAt；超过该时间分享页立即失效",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-01-31T23:59:59")
    @NotNull(message = "请选择有效期结束时间")
    private LocalDateTime endAt;

    @Schema(description = "公开方式，必填：true 公开可见（服务端会清空已保存的访问密码）；"
            + "false 未公开，访问者需凭密码通过 /api/share/{uuid}/verify",
            allowableValues = {"true", "false"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请选择公开方式")
    private Boolean isPublic;

    @Schema(description = "未公开投递集的访问密码：最多 6 位，区分大小写、明文保存；"
            + "改为未公开且留空时服务端拒绝（非公开投递集必须设置密码）", example = "8231")
    @Size(max = 6, message = "访问密码最多 6 位")
    private String password;

    @Schema(description = "是否允许评论，必填：false 时分享页提交新评论返回「该链接未开放评论」，评论列表仍可读",
            allowableValues = {"true", "false"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "请选择是否允许评论")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论，必填：为 true 而 allowComment 为 false 时服务端拒绝该请求",
            allowableValues = {"true", "false"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请选择是否允许匿名评论")
    private Boolean allowAnonymousComment;

    // 校验用的派生属性，不是请求字段，文档中隐藏。
    @AssertTrue(message = "结束时间必须晚于开始时间")
    @Schema(hidden = true)
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }
}
