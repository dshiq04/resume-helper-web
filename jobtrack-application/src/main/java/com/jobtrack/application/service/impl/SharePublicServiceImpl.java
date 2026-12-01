package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ShareCommentMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.dto.ShareCommentDTO;
import com.jobtrack.application.pojo.dto.ShareReactionDTO;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareComment;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.vo.SharedApplicationViewVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.service.ApplicationHistoryService;
import com.jobtrack.application.service.SharePublicService;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分享页公开实现。
 *
 * <p>所有公开查询都先按 share_uuid 定位链接，再借用链接归属的租户上下文
 * 读取投递（暂时忽略多租户的访问控制，仅限通过有效链接的只读访问）。</p>
 */
@Service
@RequiredArgsConstructor
public class SharePublicServiceImpl implements SharePublicService {

    private final ShareLinkMapper linkMapper;
    private final ShareCommentMapper commentMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationHistoryService historyService;
    private final ShareReactionStore reactionStore;
    private final ShareLinkStateCache stateCache;

    @Override
    public SharedApplicationViewVO view(String shareUuid) {
        ShareLink link = requireValidLink(shareUuid);

        ApplicationRecord record;
        HistoryVO history;
        try {
            TenantContext.set(link.getTenantId());
            record = applicationMapper.selectById(link.getApplicationId());
            if (record == null) {
                throw BusinessException.notFound("not_found", "投递记录不存在");
            }
            historyService.attachStatusDays(List.of(record));
            history = historyService.history(record);
        } finally {
            TenantContext.clear();
        }

        SharedApplicationViewVO vo = new SharedApplicationViewVO();
        vo.setShareUuid(link.getShareUuid());
        vo.setAllowComment(link.getAllowComment());
        vo.setAllowAnonymousComment(link.getAllowAnonymousComment());
        vo.setAllowReaction(true);
        vo.setStartAt(link.getStartAt());
        vo.setEndAt(link.getEndAt());
        vo.setTotalLikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                link.getId(), ShareReactionStore.REACTION_LIKE));
        vo.setTotalDislikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                link.getId(), ShareReactionStore.REACTION_DISLIKE));
        vo.setApplication(record);
        vo.setHistory(history);
        return vo;
    }

    @Override
    public List<SharedCommentVO> comments(String shareUuid) {
        ShareLink link = requireValidLink(shareUuid);
        if (!Boolean.TRUE.equals(link.getAllowComment())) {
            return List.of();
        }
        List<ShareComment> comments = commentMapper.selectList(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getShareLinkId, link.getId())
                .eq(ShareComment::getEnabled, true)
                .orderByAsc(ShareComment::getCreatedAt));
        return buildTree(comments, false);
    }

    @Override
    @Transactional
    public SharedCommentVO addComment(String shareUuid, ShareCommentDTO request) {
        ShareLink link = requireValidLink(shareUuid);
        if (!Boolean.TRUE.equals(link.getAllowComment())) {
            throw BusinessException.forbidden("comment_disabled", "该链接未开放评论");
        }
        boolean anonymous = Boolean.TRUE.equals(request.getAnonymous());
        if (anonymous && !Boolean.TRUE.equals(link.getAllowAnonymousComment())) {
            throw BusinessException.forbidden("anonymous_disabled", "该链接未开放匿名评论");
        }

        ShareComment comment = new ShareComment();
        comment.setTenantId(link.getTenantId());
        comment.setShareLinkId(link.getId());
        if (request.getParentId() != null) {
            ShareComment parent = commentMapper.selectById(request.getParentId());
            if (parent == null || !link.getId().equals(parent.getShareLinkId())
                    || !Boolean.TRUE.equals(parent.getEnabled())) {
                throw BusinessException.badRequest("parent_not_found", "回复的评论不存在");
            }
            comment.setParentId(parent.getId());
        }
        AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
        if (anonymous) {
            String nickname = request.getNickname() == null ? "" : request.getNickname().trim();
            if (nickname.isEmpty()) {
                throw BusinessException.badRequest("nickname_required", "匿名评论请填写昵称");
            }
            comment.setUserId(null);
            comment.setNickname(nickname);
            comment.setContact(trimToNull(request.getContact()));
        } else {            if (principal == null) {
                // 前端捕获 401 后重定向到登录页，登录完成再回到分享页继续评论。
                throw BusinessException.unauthorized("unauthorized", "登录后才能发表实名评论");
            }
            comment.setUserId(principal.id());
            comment.setNickname(principal.displayName() == null || principal.displayName().isBlank()
                    ? principal.username() : principal.displayName());
        }
        comment.setContent(request.getContent().trim());
        comment.setLikes(0L);
        comment.setDislikes(0L);
        comment.setEnabled(true);
        comment.setCreatedAt(LocalDateTime.now());
        commentMapper.insert(comment);

        SharedCommentVO vo = SharedCommentVO.of(comment);
        vo.setLikes(0);
        vo.setDislikes(0);
        return vo;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Override
    public Map<String, Long> react(String shareUuid, ShareReactionDTO request) {
        ShareLink link = requireValidLink(shareUuid);
        String targetType = ShareReactionStore.TARGET_LINK.equals(request.getTargetType())
                ? ShareReactionStore.TARGET_LINK
                : ShareReactionStore.TARGET_COMMENT.equals(request.getTargetType())
                        ? ShareReactionStore.TARGET_COMMENT : null;
        if (targetType == null || request.getTargetId() == null) {
            throw BusinessException.badRequest("invalid_target", "反应目标不正确");
        }
        String reaction = ShareReactionStore.REACTION_LIKE.equals(request.getReaction())
                ? ShareReactionStore.REACTION_LIKE
                : ShareReactionStore.REACTION_DISLIKE.equals(request.getReaction())
                        ? ShareReactionStore.REACTION_DISLIKE : null;
        if (reaction == null) {
            throw BusinessException.badRequest("invalid_reaction", "反应类型必须是 like 或 dislike");
        }
        if (ShareReactionStore.TARGET_COMMENT.equals(targetType)) {
            ShareComment comment = commentMapper.selectById(request.getTargetId());
            if (comment == null || !link.getId().equals(comment.getShareLinkId())
                    || !Boolean.TRUE.equals(comment.getEnabled())) {
                throw BusinessException.badRequest("comment_not_found", "评论不存在");
            }
        } else if (!link.getId().equals(request.getTargetId())) {
            throw BusinessException.badRequest("invalid_target", "反应目标不正确");
        }

        AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
        String actorKey;
        Long actorUserId;
        if (principal != null) {
            actorKey = "user:" + principal.id();
            actorUserId = principal.id();
        } else {
            String visitorId = request.getVisitorId() == null ? "" : request.getVisitorId().trim();
            if (visitorId.isEmpty() || visitorId.length() > 64) {
                throw BusinessException.badRequest("visitor_required", "缺少访客标识");
            }
            actorKey = "visitor:" + visitorId;
            actorUserId = null;
        }
        // 共享表不参与租户拦截，落库时手工带上门牌号。
        try {
            TenantContext.set(link.getTenantId());
            reactionStore.toggle(targetType, request.getTargetId(), reaction, actorKey, actorUserId);
        } finally {
            TenantContext.clear();
        }
        return Map.of(
                "likes", reactionStore.count(targetType, request.getTargetId(), ShareReactionStore.REACTION_LIKE),
                "dislikes", reactionStore.count(targetType, request.getTargetId(), ShareReactionStore.REACTION_DISLIKE));
    }

    /**
     * 校验链接有效性：存在、公开、启用且在有效期内（startAt/endAt 为空表示不限）。
     *
     * <p>执行流程：先查 Redis 门禁状态缓存——命中非 ok 状态直接拒绝；
     * 未命中时回源数据库评估并回写缓存；状态为 ok 后继续进入数据库
     * 查询步骤读取链接与投递内容。创建者修改/关闭链接会立即清缓存。</p>
     */
    private ShareLink requireValidLink(String shareUuid) {
        // 第一步：Redis 门禁检查（存在、有效期、公开方式、可见性）。
        String cachedState = stateCache.get(shareUuid);
        if (cachedState != null && !ShareLinkStateCache.STATE_OK.equals(cachedState)) {
            throw stateException(cachedState);
        }

        // 第二步：数据库查询。
        ShareLink link = linkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getShareUuid, shareUuid));
        String state;
        if (link == null) {
            state = ShareLinkStateCache.STATE_MISSING;
        } else if (!Boolean.TRUE.equals(link.getEnabled()) || !Boolean.TRUE.equals(link.getIsPublic())) {
            state = ShareLinkStateCache.STATE_DISABLED;
        } else {
            LocalDateTime now = LocalDateTime.now();
            if (link.getStartAt() != null && now.isBefore(link.getStartAt())) {
                state = ShareLinkStateCache.STATE_NOT_STARTED;
            } else if (link.getEndAt() != null && now.isAfter(link.getEndAt())) {
                state = ShareLinkStateCache.STATE_EXPIRED;
            } else {
                state = ShareLinkStateCache.STATE_OK;
            }
        }
        if (link != null) {
            // 有效期随时间推移可能变化，TTL 兜底 + 短缓存即可；ok 状态才缓存。
            if (ShareLinkStateCache.STATE_OK.equals(state)
                    || ShareLinkStateCache.STATE_MISSING.equals(state)) {
                stateCache.put(shareUuid, state);
            }
        }
        if (!ShareLinkStateCache.STATE_OK.equals(state)) {
            throw stateException(state);
        }
        return link;
    }

    private BusinessException stateException(String state) {
        return switch (state) {
            case ShareLinkStateCache.STATE_MISSING ->
                    BusinessException.notFound("not_found", "分享链接不存在");
            case ShareLinkStateCache.STATE_DISABLED ->
                    BusinessException.forbidden("link_disabled", "分享链接已失效");
            case ShareLinkStateCache.STATE_NOT_STARTED ->
                    BusinessException.forbidden("link_not_started", "分享链接尚未生效");
            case ShareLinkStateCache.STATE_EXPIRED ->
                    BusinessException.forbidden("link_expired", "分享链接已过期");
            default -> BusinessException.internal("link_state_unknown", "分享链接状态异常");
        };
    }

    /** 评论按 parentId 组装为回复树；includeContact 仅本人端详情使用。 */
    private List<SharedCommentVO> buildTree(List<ShareComment> comments, boolean includeContact) {
        Map<Long, SharedCommentVO> byId = new LinkedHashMap<>();
        for (ShareComment comment : comments) {
            SharedCommentVO item = SharedCommentVO.of(comment);
            item.setLikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_LIKE));
            item.setDislikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_DISLIKE));
            if (includeContact) {
                item.setContact(comment.getContact());
            }
            byId.put(comment.getId(), item);
        }
        List<SharedCommentVO> roots = new ArrayList<>();
        for (ShareComment comment : comments) {
            SharedCommentVO item = byId.get(comment.getId());
            if (comment.getParentId() != null) {
                SharedCommentVO parent = byId.get(comment.getParentId());
                if (parent != null) {
                    parent.getChildren().add(item);
                    continue;
                }
            }
            roots.add(item);
        }
        return roots;
    }
}
