package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分享页点赞 / 点踩请求。
 */
@Data
@Schema(description = "分享页点赞 / 点踩：POST /api/share/{uuid}/reactions 的请求体；"
        + "同一操作者对同一目标只保留一个方向，返回该目标的最新赞/踩计数")
public class ShareReactionDTO {

    /** 反应目标：link（分享链接）或 comment（评论）。 */
    @Schema(description = "反应目标类型，必填：link 分享链接本身 / comment 链接下的某条评论；其他值返回「反应目标不正确」",
            allowableValues = {"link", "comment"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "link")
    @NotBlank(message = "请指定反应目标")
    private String targetType;

    @Schema(description = "反应目标编号，服务端要求非空：targetType=link 时必须等于本条分享链接的记录 ID，"
            + "targetType=comment 时必须是该链接下仍启用的评论 ID", example = "1853216789901234569")
    private String targetId;

    /** like / dislike。 */
    @Schema(description = "反应方向，必填：like 点赞 / dislike 点踩；同一操作者改选另一方向时会自动撤回原方向",
            allowableValues = {"like", "dislike"}, requiredMode = Schema.RequiredMode.REQUIRED, example = "like")
    @NotBlank(message = "请指定反应类型")
    private String reaction;

    /**
     * 操作模式：add 增加（默认）/ remove 减少（取消）。
     * 目标按序号（targetType + targetId）定位，同一操作者同一目标
     * 只保留一个方向。
     */
    @Schema(description = "操作模式，选填：add 记为该方向（留空即 add）/ remove 取消该方向，大小写不敏感",
            allowableValues = {"add", "remove"}, example = "add")
    @Pattern(regexp = "add|remove", message = "操作类型必须是 add 或 remove")
    private String action;

    /** 匿名访客标识（未登录时必填，由前端生成并本地持久化）。 */
    @Schema(description = "匿名访客标识，未登录时必填（最长 64 字符，前端生成并本地持久化），"
            + "按 visitor:{标识} 计数；已登录时以 user:{用户ID} 记录，本字段被忽略",
            example = "8f3c1d2e4a5b4c6d7e8f9012345678ab")
    @Size(max = 64, message = "访客标识不合法")
    private String visitorId;
}
