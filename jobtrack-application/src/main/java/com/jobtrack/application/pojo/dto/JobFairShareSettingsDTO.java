package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 生成 / 修改招聘会公开链接的设置。
 *
 * <p>有效期起止时间、公开方式、评论与匿名评论开关必填；未公开时必须填写访问密码。
 * requestId 由 axios 通过请求头 X-Request-Id 发送，用于防重复提交。</p>
 */
@Data
@Schema(description = "招聘会公开链接设置：POST /api/job-fairs/{id}/share 的请求体。"
        + "有效期、公开方式、评论开关必填；未公开时密码必填")
public class JobFairShareSettingsDTO {

    @Schema(description = "链接有效期开始时间，必填", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "2026-12-01T00:00:00")
    @NotNull(message = "请选择链接生效时间")
    private LocalDateTime startAt;

    @Schema(description = "链接有效期结束时间，必填且必须晚于开始时间",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-01-31T23:59:59")
    @NotNull(message = "请选择链接失效时间")
    private LocalDateTime endAt;

    @Schema(description = "公开方式，必填：true 任何拿到链接的人可查看；false 必须输入访问密码",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "请选择公开方式")
    private Boolean isPublic;

    @Schema(description = "未公开链接的访问密码，最多 6 位；isPublic=false 时必填",
            example = "8231")
    @Size(max = 6, message = "访问密码最多 6 位")
    private String password;

    @Schema(description = "是否允许评论（实名评论需要登录），必填",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "请选择是否允许评论")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论，必填：开启前必须先开启评论",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请选择是否允许匿名评论")
    private Boolean allowAnonymousComment;

    @AssertTrue(message = "结束时间必须晚于开始时间")
    @Schema(hidden = true)
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }

    @AssertTrue(message = "开启匿名评论前请先开启评论")
    @Schema(hidden = true)
    public boolean isAnonymousValid() {
        return !Boolean.TRUE.equals(allowAnonymousComment)
                || Boolean.TRUE.equals(allowComment);
    }
}
