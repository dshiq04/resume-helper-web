package com.jobtrack.application.pojo.dto;

import jakarta.validation.constraints.NotBlank;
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

    private Long targetId;

    /** like / dislike。 */
    @NotBlank(message = "请指定反应类型")
    private String reaction;

    /** 匿名访客标识（未登录时必填，由前端生成并本地持久化）。 */
    @Size(max = 64, message = "访客标识不合法")
    private String visitorId;
}
