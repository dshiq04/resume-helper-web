package com.jobtrack.application.pojo.vo;

import com.jobtrack.application.pojo.po.ApplicationRecord;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分享页投递视图：链接信息 + 投递全部内容 + 状态时间线 + 链接赞/踩计数。
 */
@Data
public class SharedApplicationViewVO {

    private String shareUuid;
    private Boolean allowComment;
    private Boolean allowAnonymousComment;
    private Boolean allowReaction;
    private LocalDateTime startAt;
    private LocalDateTime endAt;

    /** 链接累计赞 / 踩（Redis + MySQL 合并）。 */
    private long totalLikes;
    private long totalDislikes;

    /** 投递完整内容（与本人端详情一致，前端复用展示组件）。 */
    private ApplicationRecord application;

    /** 状态时间线。 */
    private HistoryVO history;
}
