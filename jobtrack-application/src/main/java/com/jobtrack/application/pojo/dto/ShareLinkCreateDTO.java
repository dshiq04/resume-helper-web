package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 生成投递分享链接的请求：限时（起止时间）、公开、是否支持评论与匿名评论。
 */
@Data
@Schema(description = "生成投递分享链接：POST /api/application/{id}/share-links 的请求体。"
        + "服务端生成随机 share_uuid 并以启用状态落库，赞/踩与评论计数从 0 开始")
public class ShareLinkCreateDTO {

    /** 前端随机生成的 UUID，作为防重复提交的唯一请求标识。 */
    @Schema(description = "前端随机生成的 UUID，必填：与 request_id 唯一索引配合拦截重复生成，"
            + "命中已存在的标识返回「请勿重复提交」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "4f9c1e0a-8d43-4f6b-9b7c-2f1a3d5e6b70")
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    /** 生效起始时间，空表示不限制。 */
    @Schema(description = "分享生效起始时间，选填，ISO-8601 日期时间（服务器时区）；留空表示不限制开始时间，"
            + "未到点访问返回「尚未开始」", example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    /** 生效结束时间，空表示不限制。 */
    @Schema(description = "分享生效结束时间，选填，留空表示长期有效；超过该时间访问返回「已过期」，"
            + "填写时必须晚于 startAt", example = "2027-01-31T23:59:59")
    private LocalDateTime endAt;

    /** 是否公开可见；未公开时必须提供访问密码。 */
    @Schema(description = "是否公开可见，选填：null 或 true 都按公开处理（服务端不落库密码）；"
            + "false 表示未公开，此时 password 必填，访客须先通过 /api/share/{uuid}/verify",
            allowableValues = {"true", "false"}, example = "true")
    private Boolean isPublic;

    /** 未公开链接的访问密码：最多 6 位，区分大小写。 */
    @Schema(description = "未公开链接的访问密码：最多 6 位，明文保存、区分大小写；"
            + "仅在 isPublic=false 时参与校验，公开链接服务端会置空", example = "8231")
    @Size(max = 6, message = "密码最多 6 位")
    private String password;

    /** 是否支持评论。 */
    @Schema(description = "是否开放评论，选填：null 或 true 视为开放；关闭后分享页提交评论返回「该链接未开放评论」，"
            + "读取评论列表不受影响", allowableValues = {"true", "false"}, example = "true")
    private Boolean allowComment;

    /** 是否支持匿名评论（需同时开启评论）。 */
    @Schema(description = "是否开放匿名评论，选填：null 或 false 视为关闭；需与 allowComment 同时开启"
            + "（投递集接口会校验该组合，单条投递分享链接不强制）",
            allowableValues = {"true", "false"}, example = "false")
    private Boolean allowAnonymousComment;

    // 校验用的派生属性，不是请求字段，文档中隐藏。
    @AssertTrue(message = "结束时间必须晚于开始时间")
    @Schema(hidden = true)
    public boolean isRangeValid() {
        if (startAt == null || endAt == null) {
            return true;
        }
        return endAt.isAfter(startAt);
    }
}
