package com.jobtrack.application.service;

import com.jobtrack.application.pojo.dto.ShareAccessVerifyDTO;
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

    /**
     * 未公开链接首次进入校验：一次性图形验证码 + 访问密码。
     * 任一不通过直接抛异常；通过后前端再读取分享内容。
     */
    void verifyAccess(String shareUuid, ShareAccessVerifyDTO request);

    /** 通过 share_uuid 读取投递完整内容与时间线；未公开链接需提供访问密码。 */
    SharedApplicationViewVO view(String shareUuid, String visitorId, String password);

    /** 分享页评论树（含最新赞/踩计数与当前访客的已赞/踩状态）。 */
    List<SharedCommentVO> comments(String shareUuid, String visitorId, String password);

    /** 发表评论：匿名需提供昵称，非匿名需登录。返回带最新计数的评论视图。 */
    SharedCommentVO addComment(String shareUuid, ShareCommentDTO request, String password);

    /** 评论者头像（按评论序号读取，避免暴露评论者用户 ID）。 */
    AvatarService.AvatarData commentAvatar(String commentId);

    /**
     * 点赞/踩（增加/减少模式，按目标序号定位）：
     * action=add 增加并自动撤回另一方向，action=remove 取消；
     * 返回目标最新计数与当前操作者方向（mine）。
     */
    Map<String, Object> react(String shareUuid, ShareReactionDTO request, String password);
}
