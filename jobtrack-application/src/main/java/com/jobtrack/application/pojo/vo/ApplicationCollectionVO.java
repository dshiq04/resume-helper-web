package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationCollection;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本人端投递集视图：基本信息 + 对外分享链接。
 */
@Data
public class ApplicationCollectionVO {

    private String id;
    private String name;
    private String shareLinkId;
    private String shareUuid;
    private Boolean isPublic;
    private String password;
    private Boolean allowComment;
    private Boolean allowAnonymousComment;
    private Boolean enabled;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private long itemCount;
    private Long totalLikes;
    private Long totalDislikes;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ApplicationCollectionVO of(ApplicationCollection collection,
                                             String shareLinkId, String shareUuid, long itemCount) {
        ApplicationCollectionVO vo = new ApplicationCollectionVO();
        vo.setId(collection.getId());
        vo.setName(collection.getName());
        vo.setShareLinkId(shareLinkId);
        vo.setShareUuid(shareUuid);
        vo.setIsPublic(collection.getIsPublic());
        vo.setPassword(collection.getPassword());
        vo.setAllowComment(collection.getAllowComment());
        vo.setAllowAnonymousComment(collection.getAllowAnonymousComment());
        vo.setEnabled(collection.getEnabled());
        vo.setStartAt(collection.getStartAt());
        vo.setEndAt(collection.getEndAt());
        vo.setItemCount(itemCount);
        vo.setTotalLikes(collection.getTotalLikes() == null ? 0L : collection.getTotalLikes());
        vo.setTotalDislikes(
                collection.getTotalDislikes() == null ? 0L : collection.getTotalDislikes());
        vo.setCreatedAt(collection.getCreatedAt());
        vo.setUpdatedAt(collection.getUpdatedAt());
        return vo;
    }
}
