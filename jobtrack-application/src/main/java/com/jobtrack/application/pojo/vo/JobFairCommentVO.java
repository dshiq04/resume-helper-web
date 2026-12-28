package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.CommentRecord;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 招聘会公开页评论视图：只暴露昵称、正文与时间，不返回用户 ID 等隐私字段。
 */
@Data
@Schema(description = "招聘会公开页评论：公开接口返回的脱敏视图")
public class JobFairCommentVO {

    @Schema(description = "评论 ID", example = "1853216789901234600")
    private String id;

    @Schema(description = "父评论 ID；为空表示顶级评论", example = "1853216789901234590")
    private String parentId;

    @Schema(description = "展示昵称", example = "求职的小张")
    private String nickname;

    @Schema(description = "登录评论者头像地址；匿名评论或未设置头像时为空",
            example = "/api/job-fair-share/comments/1853216789901234600/avatar")
    private String avatarUrl;

    @Schema(description = "评论正文", example = "现场可以直接投简历，流程很快")
    private String content;

    @Schema(description = "是否为匿名评论", example = "false")
    private Boolean anonymous;

    @Schema(description = "点赞数", example = "3")
    private Long likes;

    @Schema(description = "点踩数", example = "0")
    private Long dislikes;

    @Schema(description = "当前访问者是否已点赞", example = "false")
    private Boolean liked;

    @Schema(description = "当前访问者是否已点踩", example = "false")
    private Boolean disliked;

    @Schema(description = "评论时间", example = "2026-12-05T18:12:00")
    private LocalDateTime createdAt;

    @Schema(description = "子回复列表，按创建时间正序")
    private List<JobFairCommentVO> children = new ArrayList<>();

    public static JobFairCommentVO of(CommentRecord comment) {
        JobFairCommentVO vo = new JobFairCommentVO();
        vo.setId(comment.getId());
        vo.setParentId(comment.getParentId());
        vo.setNickname(comment.getNickname());
        vo.setContent(comment.getContent());
        vo.setAnonymous(Boolean.TRUE.equals(comment.getAnonymous()));
        vo.setLikes(comment.getLikes() == null ? 0L : comment.getLikes());
        vo.setDislikes(comment.getDislikes() == null ? 0L : comment.getDislikes());
        vo.setLiked(false);
        vo.setDisliked(false);
        vo.setCreatedAt(comment.getCreatedAt());
        return vo;
    }
}
