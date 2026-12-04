package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 分享页点赞 / 点踩请求。
 */
@Data
public class ShareReactionDTO {

    /** 反应目标：link（分享链接）或 comment（评论）。 */
    @NotBlank(message = "请指定反应目标")
    private String targetType;

    private String targetId;

    /** like / dislike。 */
    @NotBlank(message = "请指定反应类型")
    private String reaction;

    /**
     * 操作模式：add 增加（默认）/ remove 减少（取消）。
     * 目标按序号（targetType + targetId）定位，同一操作者同一目标
     * 只保留一个方向。
     */
    @Pattern(regexp = "add|remove", message = "操作类型必须是 add 或 remove")
    private String action;

    /** 匿名访客标识（未登录时必填，由前端生成并本地持久化）。 */
    @Size(max = 64, message = "访客标识不合法")
    private String visitorId;
}
