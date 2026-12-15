package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 生成投递集请求。
 *
 * <p>名称、有效期、公开方式、评论开关为必填；未公开时必须提供访问密码。
 * 防重复提交的请求 ID 由请求头 X-Request-Id 携带，成功记录写入 request_record。</p>
 */
@Data
@Schema(description = "生成投递集：POST /api/application-collections 的请求体。投递集把多条投递打包成一份可分享合集，"
        + "创建成功后服务端同步写入一条 share_link 分享记录")
public class ApplicationCollectionCreateDTO {

    @Schema(description = "投递集名称，必填，最长 128 字符",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027 届秋招大厂汇总")
    @NotBlank(message = "请输入投递集名称")
    @Size(max = 128, message = "投递集名称不能超过 128 个字符")
    private String name;

    @Schema(description = "分享有效期开始时间，必填，ISO-8601 的日期时间（服务器时区）；早于该时间访问分享页返回尚未开始",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-01T00:00:00")
    @NotNull(message = "请选择有效期开始时间")
    private LocalDateTime startAt;

    @Schema(description = "分享有效期结束时间，必填，必须晚于 startAt；超过该时间分享页立即失效",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2027-01-31T23:59:59")
    @NotNull(message = "请选择有效期结束时间")
    private LocalDateTime endAt;

    @Schema(description = "公开方式，必填：true 公开可见，任何拿到链接的人可直接查看；"
            + "false 未公开，访问者必须先通过 /api/share/{uuid}/verify 提交访问密码",
            allowableValues = {"true", "false"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请选择公开方式")
    private Boolean isPublic;

    /** 未公开投递集的访问密码：最多 6 位，明文保存、区分大小写。 */
    @Schema(description = "未公开投递集的访问密码：isPublic=false 时必填，最多 6 位，区分大小写；"
            + "明文落库并原样比对，isPublic=true 时服务端忽略该值并置空", example = "8231")
    @Size(max = 6, message = "访问密码最多 6 位")
    private String password;

    @Schema(description = "是否允许评论，必填：false 时分享页提交新评论返回「该链接未开放评论」，评论列表仍可读",
            allowableValues = {"true", "false"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "请选择是否允许评论")
    private Boolean allowComment;

    @Schema(description = "是否允许匿名评论，必填：true 时未登录访客可凭昵称评论；为 true 而 allowComment 为 false "
            + "时服务端拒绝该请求",
            allowableValues = {"true", "false"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "请选择是否允许匿名评论")
    private Boolean allowAnonymousComment;

    @Schema(description = "打包进投递集的投递记录 ID 列表，必填：去空去重后至少 2 条且每条都必须属于当前工作区，"
            + "按提交顺序写入集内排序（sort_order）",
            requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[\"1853216789901234567\", \"1853216789901234568\"]")
    @NotEmpty(message = "请至少选择 2 条投递记录")
    @Size(min = 2, message = "请至少选择 2 条投递记录")
    private List<@NotBlank(message = "投递编号不能为空") String> applicationIds;

    // 校验用的派生属性，不是请求字段，文档中隐藏。
    @AssertTrue(message = "结束时间必须晚于开始时间")
    @Schema(hidden = true)
    public boolean isRangeValid() {
        return startAt == null || endAt == null || endAt.isAfter(startAt);
    }
}
