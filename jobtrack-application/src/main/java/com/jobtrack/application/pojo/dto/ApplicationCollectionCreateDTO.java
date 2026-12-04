package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 生成投递集请求。
 *
 * <p>名称、有效期、公开方式、评论开关为必填；未公开时必须提供访问密码。
 * requestId 为前端随机生成的 UUID，数据库唯一索引用于识别二次请求。</p>
 */
@Data
public class ApplicationCollectionCreateDTO {

    @NotBlank(message = "请输入投递集名称")
    @Size(max = 128, message = "投递集名称不能超过 128 个字符")
    private String name;

    @NotNull(message = "请选择有效期开始时间")
    private LocalDateTime startAt;

    @NotNull(message = "请选择有效期结束时间")
    private LocalDateTime endAt;

    @NotNull(message = "请选择公开方式")
    private Boolean isPublic;

    /** 未公开投递集的访问密码：最多 6 位，明文保存、区分大小写。 */
    @Size(max = 6, message = "访问密码最多 6 位")
    private String password;

    @NotNull(message = "请选择是否允许评论")
    private Boolean allowComment;

    @NotNull(message = "请选择是否允许匿名评论")
    private Boolean allowAnonymousComment;

    @NotEmpty(message = "请至少选择 2 条投递记录")
    @Size(min = 2, message = "请至少选择 2 条投递记录")
    private List<@NotBlank(message = "投递编号不能为空") String> applicationIds;

    /** 前端随机生成的 UUID，作为防重复提交的唯一请求标识。 */
    @NotBlank(message = "缺少唯一请求标识")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "请求标识格式不正确")
    private String requestId;

    @AssertTrue(message = "结束时间必须晚于开始时间")
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }
}
