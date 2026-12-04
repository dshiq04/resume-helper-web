package com.jobtrack.application.pojo.dto;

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
public class ShareLinkUpdateDTO {

    /** 前端为本次修改新生成的 UUID，用于识别重复修改请求。 */
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    /** 生效起始时间，空表示不限制。 */
    private LocalDateTime startAt;

    /** 生效结束时间，空表示不限制。 */
    private LocalDateTime endAt;

    /** 是否公开可见。 */
    private Boolean isPublic;

    /** 访问密码：null 保持原值；空字符串表示清除；未公开时不能为空。 */
    @Size(max = 6, message = "密码最多 6 位")
    private String password;

    /** 是否支持评论。 */
    private Boolean allowComment;

    /** 是否支持匿名评论（需同时开启评论）。 */
    private Boolean allowAnonymousComment;

    /** 是否启用（关闭后链接立即失效，可再次开启）。 */
    private Boolean enabled;

    @AssertTrue(message = "结束时间必须晚于开始时间")
    public boolean isRangeValid() {
        if (startAt == null || endAt == null) {
            return true;
        }
        return endAt.isAfter(startAt);
    }
}
