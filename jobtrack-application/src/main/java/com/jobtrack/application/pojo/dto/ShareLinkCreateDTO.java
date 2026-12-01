package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.AssertTrue;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 生成投递分享链接的请求：限时（起止时间）、公开、是否支持评论与匿名评论。
 */
@Data
public class ShareLinkCreateDTO {

    /** 生效起始时间，空表示不限制。 */
    private LocalDateTime startAt;

    /** 生效结束时间，空表示不限制。 */
    private LocalDateTime endAt;

    /** 是否公开可见。 */
    private Boolean isPublic;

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
