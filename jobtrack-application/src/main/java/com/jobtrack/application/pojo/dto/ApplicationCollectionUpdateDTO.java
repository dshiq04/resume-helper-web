package com.jobtrack.application.pojo.dto;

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
public class ApplicationCollectionUpdateDTO {

    /** 前端为本次修改新生成的 UUID，用于识别重复修改请求。 */
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    @NotBlank(message = "请输入投递集名称")
    @Size(max = 128, message = "投递集名称不能超过 128 个字符")
    private String name;

    @NotNull(message = "请选择有效期开始时间")
    private LocalDateTime startAt;

    @NotNull(message = "请选择有效期结束时间")
    private LocalDateTime endAt;

    @NotNull(message = "请选择公开方式")
    private Boolean isPublic;

    @Size(max = 6, message = "访问密码最多 6 位")
    private String password;

    @NotNull(message = "请选择是否允许评论")
    private Boolean allowComment;

    @NotNull(message = "请选择是否允许匿名评论")
    private Boolean allowAnonymousComment;

    @AssertTrue(message = "结束时间必须晚于开始时间")
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }
}
