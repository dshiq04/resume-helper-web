package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.ShareCommentDTO;
import com.jobtrack.application.pojo.dto.ShareReactionDTO;
import com.jobtrack.application.pojo.vo.SharedApplicationViewVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;

import java.util.List;
import java.util.Map;

/**
 * 分享页公开能力：查看投递、评论与点赞/踩（无需登录，受链接有效期与开关约束）。
 */
public interface SharePublicService {

    /** 通过 share_uuid 读取投递完整内容与时间线。 */
    SharedApplicationViewVO view(String shareUuid);

    /** 分享页评论树（含最新赞/踩计数）。 */
    List<SharedCommentVO> comments(String shareUuid);

    /** 发表评论：匿名需提供昵称，非匿名需登录。返回带最新计数的评论视图。 */
    SharedCommentVO addComment(String shareUuid, ShareCommentDTO request);

    /** 点赞/踩（可切换、可取消），返回目标最新计数。 */
    Map<String, Long> react(String shareUuid, ShareReactionDTO request);
}
