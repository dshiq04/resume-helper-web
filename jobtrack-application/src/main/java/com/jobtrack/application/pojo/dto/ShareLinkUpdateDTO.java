package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 修改分享链接请求：全部字段可选，null 表示保持原值。
 * 允许修改限时范围、公开方式、评论与匿名评论开关，以及重新启用已关闭链接。
 */
@Data
@Schema(description = "修改分享链接：PUT /api/share-links/{uuid}（管理员端同结构接口）的请求体。"
        + "除 requestId 外全部选填，null 表示保持原值；保存后立即清除 Redis 门禁状态缓存")
public class ShareLinkUpdateDTO {

    /** 前端为本次修改新生成的 UUID，用于识别重复修改请求。 */
    @Schema(description = "前端为本次修改新生成的 UUID，必填：每次编辑都要换一个，命中已存在的标识返回「请勿重复提交」",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "9b1f2c3d-6e7a-4b8c-9d0e-1f2a3b4c5d6e")
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    /** 生效起始时间，空表示不限制。 */
    @Schema(description = "生效起始时间：null 保持原值；与 endAt 任一非空时服务端重新校验区间，留空表示不限制开始时间",
            example = "2026-12-01T00:00:00")
    private LocalDateTime startAt;

    /** 生效结束时间，空表示不限制。 */
    @Schema(description = "生效结束时间：null 保持原值，留空表示长期有效；填写时必须晚于起始时间",
            example = "2027-01-31T23:59:59")
    private LocalDateTime endAt;

    /** 是否公开可见。 */
    @Schema(description = "是否公开可见：null 保持原值；true 时访客无需密码即可浏览，"
            + "false 时未公开、每次访问都要带上访问密码比对",
            allowableValues = {"true", "false"}, example = "true")
    private Boolean isPublic;

    /** 访问密码：null 保持原值；空字符串表示清除；未公开时不能为空。 */
    @Schema(description = "访问密码：null 保持原值，空白字符串表示清除；最多 6 位、明文保存、区分大小写，"
            + "仅在链接为未公开时参与访问校验。链接处于未公开且启用状态时不允许把密码清空", example = "8231")
    @Size(max = 6, message = "密码最多 6 位")
    private String password;

    /** 是否支持评论。 */
    @Schema(description = "评论开关：null 保持原值；关闭后分享页提交评论返回「该链接未开放评论」，"
            + "读取评论列表与点赞不受影响", allowableValues = {"true", "false"}, example = "true")
    private Boolean allowComment;

    /** 是否支持匿名评论（需同时开启评论）。 */
    @Schema(description = "匿名评论开关：null 保持原值；需与评论开关同时开启，关闭后匿名访客提交评论返回「未开放匿名评论」",
            allowableValues = {"true", "false"}, example = "false")
    private Boolean allowAnonymousComment;

    /** 是否启用（关闭后链接立即失效，可再次开启）。 */
    @Schema(description = "启用状态：null 保持原值；false 让线上地址立即失效（等同关闭链接），"
            + "传 true 可重新启用，只有已关闭的链接才允许彻底删除",
            allowableValues = {"true", "false"}, example = "true")
    private Boolean enabled;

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
