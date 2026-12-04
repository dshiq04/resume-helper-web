package com.jobtrack.application.pojo.dto;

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
public class ShareLinkCreateDTO {

    /** 前端随机生成的 UUID，作为防重复提交的唯一请求标识。 */
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    /** 生效起始时间，空表示不限制。 */
    private LocalDateTime startAt;

    /** 生效结束时间，空表示不限制。 */
    private LocalDateTime endAt;

    /** 是否公开可见；未公开时必须提供访问密码。 */
    private Boolean isPublic;

    /** 未公开链接的访问密码：最多 6 位，区分大小写。 */
    @Size(max = 6, message = "密码最多 6 位")
    private String password;

    /** 是否支持评论。 */
    private Boolean allowComment;

    /** 是否支持匿名评论（需同时开启评论）。 */
    private Boolean allowAnonymousComment;

    @AssertTrue(message = "结束时间必须晚于开始时间")
    public boolean isRangeValid() {
        if (startAt == null || endAt == null) {
            return true;
        }
        return endAt.isAfter(startAt);
    }
}
