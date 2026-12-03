package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ShareComment;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 分享页评论视图。
 *
 * <p>对外（公开接口）只暴露展示字段；本人端详情额外返回
 * likedUserIds / dislikedUserIds（登录用户的点赞/踩人员名单）与匿名联系方式。</p>
 */
@Data
public class SharedCommentVO {

    private Long id;
    private Long parentId;
    private String nickname;
    private String content;
    private LocalDateTime createdAt;
    private long likes;
    private long dislikes;
    /** 是否匿名评论（登录用户评论为 false）。 */
    private Boolean anonymous;

    /** 登录评论者的头像地址；匿名评论或未设置头像时为 null（前端显示占位头像）。 */
    private String avatarUrl;

    /** 本人端：登录用户的点赞人 ID 列表。 */
    private List<Long> likedUserIds;

    /** 本人端：登录用户的点踩人 ID 列表。 */
    private List<Long> dislikedUserIds;

    /** 分享页：当前访问者已点赞（true 时按钮高亮，再次点击为取消）。 */
    private Boolean liked;

    /** 分享页：当前访问者已点踩。 */
    private Boolean disliked;

    /** 本人端：匿名评论的联系方式。 */
    private String contact;

    /** 子回复（按时间升序）。 */
    private List<SharedCommentVO> children = new ArrayList<>();

    public static SharedCommentVO of(ShareComment comment) {
        SharedCommentVO vo = new SharedCommentVO();
        vo.setId(comment.getId());
        vo.setParentId(comment.getParentId());
        vo.setNickname(comment.getNickname());
        vo.setContent(comment.getContent());
        vo.setCreatedAt(comment.getCreatedAt());
        vo.setLikes(comment.getLikes() == null ? 0 : comment.getLikes());
        vo.setDislikes(comment.getDislikes() == null ? 0 : comment.getDislikes());
        vo.setAnonymous(comment.getUserId() == null);
        return vo;
    }
}
