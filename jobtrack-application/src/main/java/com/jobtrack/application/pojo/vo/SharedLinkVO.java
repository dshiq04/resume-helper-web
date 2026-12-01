package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.SharedLink;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本人端分享链接视图（列表 / 详情通用字段）。
 */
@Data
public class SharedLinkVO {

    private Long id;
    private Long applicationId;
    private String shareUuid;
    private Boolean isPublic;
    private Boolean allowComment;
    private Boolean allowAnonymousComment;
    private Boolean enabled;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private Long totalLikes;
    private Long totalDislikes;
    private LocalDateTime createdAt;

    public static SharedLinkVO of(SharedLink link) {
        SharedLinkVO vo = new SharedLinkVO();
        vo.setId(link.getId());
        vo.setApplicationId(link.getApplicationId());
        vo.setShareUuid(link.getShareUuid());
        vo.setIsPublic(link.getIsPublic());
        vo.setAllowComment(link.getAllowComment());
        vo.setAllowAnonymousComment(link.getAllowAnonymousComment());
        vo.setEnabled(link.getEnabled());
        vo.setStartAt(link.getStartAt());
        vo.setEndAt(link.getEndAt());
        vo.setTotalLikes(link.getTotalLikes() == null ? 0 : link.getTotalLikes());
        vo.setTotalDislikes(link.getTotalDislikes() == null ? 0 : link.getTotalDislikes());
        vo.setCreatedAt(link.getCreatedAt());
        return vo;
    }
}
