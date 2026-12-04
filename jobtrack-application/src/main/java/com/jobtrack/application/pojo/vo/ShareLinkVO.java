package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ShareLink;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本人端分享链接视图（列表 / 详情通用字段）。
 */
@Data
public class ShareLinkVO {

    private String id;
    /** application / collection。 */
    private String shareType;
    private String applicationId;
    private String collectionId;
    private String shareUuid;
    private Boolean isPublic;
    /** 未公开链接的访问密码（仅本人端返回，用于编辑与复制带密码的链接）。 */
    private String password;
    private Boolean allowComment;
    private Boolean allowAnonymousComment;
    private Boolean enabled;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private Long totalLikes;
    private Long totalDislikes;
    private LocalDateTime createdAt;

    public static ShareLinkVO of(ShareLink link) {
        ShareLinkVO vo = new ShareLinkVO();
        vo.setId(link.getId());
        vo.setShareType(link.getShareType() == null
                ? ShareLink.TYPE_APPLICATION : link.getShareType());
        vo.setApplicationId(link.getApplicationId());
        vo.setCollectionId(link.getCollectionId());
        vo.setShareUuid(link.getShareUuid());
        vo.setIsPublic(link.getIsPublic());
        vo.setPassword(link.getPassword());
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
