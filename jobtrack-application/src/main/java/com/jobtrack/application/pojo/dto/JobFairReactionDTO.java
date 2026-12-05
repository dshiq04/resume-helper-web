package com.jobtrack.application.pojo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 招聘会公开页评论点赞 / 点踩请求。
 */
@Data
@Schema(description = "招聘会公开页评论点赞 / 点踩：POST /api/job-fair-share/{uuid}/comments/{commentId}/reaction")
public class JobFairReactionDTO {

    @Schema(description = "反应类型：like 点赞 / dislike 点踩",
            allowableValues = {"like", "dislike"}, example = "like")
    private String reaction;

    @Schema(description = "操作：add 增加（默认）/ remove 取消", allowableValues = {"add", "remove"},
            example = "add")
    private String action;

    @Schema(description = "匿名访客标识，前端本地生成并持久化；未登录时必须携带，最长 64 字符",
            example = "2b0b2d3a-5e6f-4a7b-8c9d-0e1f2a3b4c5d")
    private String visitorId;
}
