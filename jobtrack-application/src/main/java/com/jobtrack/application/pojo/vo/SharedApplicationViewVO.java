package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分享页视图：链接信息 + 投递全部内容 + 状态时间线 + 链接赞/踩计数。
 *
 * <p>shareType = collection 时额外返回投递集名称与全部投递，
 * 前端在同一分享页内分页切换展示。</p>
 */
@Data
public class SharedApplicationViewVO {

    /** application / collection。 */
    private String shareType;

    private String shareUuid;

    /** 分享链接序号（share_link.id），前端点赞/踩时作为反应目标序号回传。 */
    private String linkId;

    private Boolean allowComment;
    private Boolean allowAnonymousComment;
    private Boolean allowReaction;
    private LocalDateTime startAt;
    private LocalDateTime endAt;

    /** 链接累计赞 / 踩（Redis + MySQL 合并）。 */
    private long totalLikes;
    private long totalDislikes;

    /** 当前访问者对链接的反应：liked / disliked 为 true 时按钮高亮，再次点击为取消。 */
    private Boolean liked;
    private Boolean disliked;

    /** 投递完整内容（与本人端详情一致，前端复用展示组件）。 */
    private ApplicationRecord application;

    /** 状态时间线。 */
    private HistoryVO history;

    /** 投递集分享：集名称与全部投递（按 sort_order 排序）。 */
    private String collectionName;
    private Long collectionItemCount;
    private List<SharedCollectionItemVO> collectionItems;
}
