package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.ShareCommentDTO;
import com.jobtrack.application.pojo.dto.ShareReactionDTO;
import com.jobtrack.application.pojo.vo.SharedApplicationViewVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.system.service.AvatarService;

import java.util.List;
import java.util.Map;

/**
 * 分享页公开能力：查看投递、评论与点赞/踩（无需登录，受链接有效期与开关约束）。
 */
public interface SharePublicService {

    /** 通过 share_uuid 读取投递完整内容与时间线；visitorId 用于识别匿名访客已赞/踩状态。 */
    SharedApplicationViewVO view(String shareUuid, String visitorId);

    /** 分享页评论树（含最新赞/踩计数与当前访客的已赞/踩状态）。 */
    List<SharedCommentVO> comments(String shareUuid, String visitorId);

    /** 发表评论：匿名需提供昵称，非匿名需登录。返回带最新计数的评论视图。 */
    SharedCommentVO addComment(String shareUuid, ShareCommentDTO request);

    /** 评论者头像（按评论序号读取，避免暴露评论者用户 ID）。 */
    AvatarService.AvatarData commentAvatar(Long commentId);

    /**
     * 点赞/踩（增加/减少模式，按目标序号定位）：
     * action=add 增加并自动撤回另一方向，action=remove 取消；
     * 返回目标最新计数与当前操作者方向（mine）。
     */
    Map<String, Object> react(String shareUuid, ShareReactionDTO request);
}
