package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.CommentRecordMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.dto.ShareAccessVerifyDTO;
import com.jobtrack.application.pojo.dto.ShareCommentDTO;
import com.jobtrack.application.pojo.dto.ShareReactionDTO;
import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.CommentRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.vo.SharedApplicationViewVO;
import com.jobtrack.application.pojo.vo.SharedCollectionItemVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.service.ApplicationHistoryService;
import com.jobtrack.application.service.SharePublicService;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.security.AuthPrincipal;
import com.jobtrack.system.security.SecurityUtils;
import com.jobtrack.system.service.AvatarService;
import com.jobtrack.system.service.CaptchaService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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
    private final CommentRecordMapper commentMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationCollectionItemMapper collectionItemMapper;
    private final ApplicationHistoryService historyService;
    private final ShareReactionStore reactionStore;
    private final ShareLinkStateCache stateCache;
    private final CommentAvatarResolver avatarResolver;
    private final AvatarService avatarService;
    private final CaptchaService captchaService;

    /**
     * 未公开链接首次进入：先校验一次性图形验证码，再校验访问密码。
     * 验证码先校验可以避免绕过验证码反复猜测密码。
     */
    @Override
    public void verifyAccess(String shareUuid, ShareAccessVerifyDTO request) {
        captchaService.verify(request.getCaptchaId(), request.getCaptchaCode());
        requireValidLink(shareUuid, request.getPassword());
    }

    @Override
    public SharedApplicationViewVO view(String shareUuid, String visitorId, String password) {
        ShareLink link = requireValidLink(shareUuid, password);
        boolean collectionShare = ShareLink.TYPE_COLLECTION.equals(link.getShareType());

        SharedApplicationViewVO vo = new SharedApplicationViewVO();
        vo.setShareType(collectionShare ? ShareLink.TYPE_COLLECTION : ShareLink.TYPE_APPLICATION);
        vo.setShareUuid(link.getShareUuid());
        vo.setLinkId(link.getId());
        vo.setAllowComment(link.getAllowComment());
        vo.setAllowAnonymousComment(link.getAllowAnonymousComment());
        vo.setAllowReaction(true);
        vo.setStartAt(link.getStartAt());
        vo.setEndAt(link.getEndAt());
        vo.setTotalLikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                link.getId(), ShareReactionStore.REACTION_LIKE));
        vo.setTotalDislikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                link.getId(), ShareReactionStore.REACTION_DISLIKE));
        // 当前访问者的反应状态：用于前端按钮高亮与「再次点击 = 取消」判断。
        String mine = myReaction(ShareReactionStore.TARGET_LINK, link.getId(), visitorId);
        vo.setLiked(ShareReactionStore.REACTION_LIKE.equals(mine));
        vo.setDisliked(ShareReactionStore.REACTION_DISLIKE.equals(mine));

        try {
            TenantContext.set(link.getTenantId());
            if (collectionShare) {
                fillCollection(vo, link);
            } else {
                ApplicationRecord record = applicationMapper.selectById(link.getApplicationId());
                if (record == null) {
                    throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
                }
                historyService.attachStatusDays(List.of(record));
                vo.setApplication(record);
                vo.setHistory(historyService.history(record));
            }
        } finally {
            TenantContext.clear();
        }
        return vo;
    }

    /**
     * 填充投递集分享内容：按父子表 sort_order 顺序返回全部投递及时间线。
     * 空投递集也允许打开，前端展示空状态；第一条同时写入 application 字段，
     * 兼容复用单条投递展示组件的调用方。
     */
    private void fillCollection(SharedApplicationViewVO vo, ShareLink link) {
        List<ApplicationCollectionItem> items = collectionItemMapper.selectList(
                Wrappers.<ApplicationCollectionItem>lambdaQuery()
                        .eq(ApplicationCollectionItem::getCollectionId, link.getId())
                        .orderByAsc(ApplicationCollectionItem::getSortOrder)
                        .orderByAsc(ApplicationCollectionItem::getCreatedAt));
        vo.setCollectionName(link.getName());
        vo.setCollectionItemCount((long) items.size());
        if (items.isEmpty()) {
            vo.setCollectionItems(List.of());
            return;
        }
        List<String> applicationIds = items.stream()
                .map(ApplicationCollectionItem::getApplicationId).toList();
        Map<String, ApplicationRecord> records = new java.util.HashMap<>();
        for (ApplicationRecord record : applicationMapper.selectByIds(applicationIds)) {
            records.put(record.getId(), record);
        }
        historyService.attachStatusDays(records.values().stream().toList());
        List<SharedCollectionItemVO> result = new java.util.ArrayList<>();
        for (ApplicationCollectionItem item : items) {
            ApplicationRecord record = records.get(item.getApplicationId());
            if (record == null) {
                // 投递可能已被移入回收站，跳过失效子项，不影响整个分享页。
                continue;
            }
            SharedCollectionItemVO shared = new SharedCollectionItemVO();
            shared.setItemId(item.getId());
            shared.setApplicationId(item.getApplicationId());
            shared.setSortOrder(item.getSortOrder());
            shared.setApplication(record);
            shared.setHistory(historyService.history(record));
            result.add(shared);
        }
        vo.setCollectionItems(result);
        if (!result.isEmpty()) {
            vo.setApplication(result.get(0).getApplication());
            vo.setHistory(result.get(0).getHistory());
        }
    }

    @Override
    public List<SharedCommentVO> comments(String shareUuid, String visitorId, String password) {
        ShareLink link = requireValidLink(shareUuid, password);
        if (!Boolean.TRUE.equals(link.getAllowComment())) {
            return List.of();
        }
        List<CommentRecord> comments = commentMapper.selectList(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK)
                .eq(CommentRecord::getTargetId, link.getId())
                .eq(CommentRecord::getEnabled, true)
                .orderByAsc(CommentRecord::getCreatedAt));
        return buildTree(comments, false, myVisitorKey(visitorId));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public SharedCommentVO addComment(String shareUuid, ShareCommentDTO request, String password) {
        ShareLink link = requireValidLink(shareUuid, password);
        if (!Boolean.TRUE.equals(link.getAllowComment())) {
            throw BusinessException.forbidden(ErrorCodes.COMMENT_DISABLED, "该链接未开放评论");
        }
        boolean anonymous = Boolean.TRUE.equals(request.getAnonymous());
        if (anonymous && !Boolean.TRUE.equals(link.getAllowAnonymousComment())) {
            throw BusinessException.forbidden(ErrorCodes.ANONYMOUS_DISABLED, "该链接未开放匿名评论");
        }

        CommentRecord comment = new CommentRecord();
        comment.setTenantId(link.getTenantId());
        comment.setTargetType(CommentRecord.TARGET_SHARE_LINK);
        comment.setTargetId(link.getId());
        comment.setAnonymous(anonymous);
        if (request.getParentId() != null) {
            CommentRecord parent = commentMapper.selectById(request.getParentId());
            if (parent == null
                    || !CommentRecord.TARGET_SHARE_LINK.equals(parent.getTargetType())
                    || !link.getId().equals(parent.getTargetId())
                    || !Boolean.TRUE.equals(parent.getEnabled())) {
                throw BusinessException.badRequest(ErrorCodes.PARENT_NOT_FOUND, "回复的评论不存在");
            }
            comment.setParentId(parent.getId());
        }
        AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
        if (anonymous) {
            String nickname = request.getNickname() == null ? "" : request.getNickname().trim();
            if (nickname.isEmpty()) {
                throw BusinessException.badRequest(ErrorCodes.NICKNAME_REQUIRED, "匿名评论请填写昵称");
            }
            comment.setUserId(null);
            comment.setNickname(nickname);
            comment.setContact(trimToNull(request.getContact()));
        } else {            if (principal == null) {
                // 前端捕获 401 后重定向到登录页，登录完成再回到分享页继续评论。
                throw BusinessException.unauthorized(ErrorCodes.UNAUTHORIZED, "登录后才能发表实名评论");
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

    /** 当前请求的操作者唯一键：登录用户 user:{id}，匿名访客 visitor:{visitorId}，无则 null。 */
    private String myVisitorKey(String visitorId) {
        AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
        if (principal != null) {
            return "user:" + principal.id();
        }
        if (visitorId == null) {
            return null;
        }
        String trimmed = visitorId.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        return "visitor:" + trimmed;
    }

    /** 当前访问者对目标（按序号定位）的反应方向：like / dislike / null。 */
    private String myReaction(String targetType, String targetId, String visitorId) {
        String actorKey = myVisitorKey(visitorId);
        if (actorKey == null) {
            return null;
        }
        return reactionStore.reactionOf(targetType, targetId, actorKey);
    }

    @Override
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public Map<String, Object> react(String shareUuid, ShareReactionDTO request, String password) {
        ShareLink link = requireValidLink(shareUuid, password);
        String targetType = ShareReactionStore.TARGET_LINK.equals(request.getTargetType())
                ? ShareReactionStore.TARGET_LINK
                : ShareReactionStore.TARGET_COMMENT.equals(request.getTargetType())
                        ? ShareReactionStore.TARGET_COMMENT : null;
        if (targetType == null || request.getTargetId() == null) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_TARGET, "反应目标不正确");
        }
        String reaction = ShareReactionStore.REACTION_LIKE.equals(request.getReaction())
                ? ShareReactionStore.REACTION_LIKE
                : ShareReactionStore.REACTION_DISLIKE.equals(request.getReaction())
                        ? ShareReactionStore.REACTION_DISLIKE : null;
        if (reaction == null) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_REACTION, "反应类型必须是 like 或 dislike");
        }
        // 操作模式：add 增加（默认）/ remove 减少（取消）。
        boolean removeAction = "remove".equalsIgnoreCase(request.getAction());
        if (ShareReactionStore.TARGET_COMMENT.equals(targetType)) {
            CommentRecord comment = commentMapper.selectById(request.getTargetId());
            if (comment == null
                    || !CommentRecord.TARGET_SHARE_LINK.equals(comment.getTargetType())
                    || !link.getId().equals(comment.getTargetId())
                    || !Boolean.TRUE.equals(comment.getEnabled())) {
                throw BusinessException.badRequest(ErrorCodes.COMMENT_NOT_FOUND, "评论不存在");
            }
        } else if (!link.getId().equals(request.getTargetId())) {
            // 链接反应的序号必须是本链接的 share_link.id。
            throw BusinessException.badRequest(ErrorCodes.INVALID_TARGET, "反应目标不正确");
        }

        AuthPrincipal principal = SecurityUtils.authenticated() ? SecurityUtils.current() : null;
        String actorKey;
        String actorUserId;
        if (principal != null) {
            actorKey = "user:" + principal.id();
            actorUserId = principal.id();
        } else {
            String visitorId = request.getVisitorId() == null ? "" : request.getVisitorId().trim();
            if (visitorId.isEmpty() || visitorId.length() > 64) {
                throw BusinessException.badRequest(ErrorCodes.VISITOR_REQUIRED, "缺少访客标识");
            }
            actorKey = "visitor:" + visitorId;
            actorUserId = null;
        }
        // 共享表不参与租户拦截，落库时手工带上门牌号。
        long likes;
        long dislikes;
        String mine;
        try {
            TenantContext.set(link.getTenantId());
            if (removeAction) {
                // 减少：按目标序号 + 操作者取消该方向的赞/踩。
                reactionStore.remove(targetType, request.getTargetId(), reaction, actorKey);
            } else {
                // 增加：按目标序号 + 操作者写入该方向，并自动撤回另一方向。
                reactionStore.add(targetType, request.getTargetId(), reaction, actorKey, actorUserId);
            }
            likes = reactionStore.count(targetType, request.getTargetId(), ShareReactionStore.REACTION_LIKE);
            dislikes = reactionStore.count(targetType, request.getTargetId(), ShareReactionStore.REACTION_DISLIKE);
            mine = reactionStore.reactionOf(targetType, request.getTargetId(), actorKey);
        } finally {
            TenantContext.clear();
        }
        Map<String, Object> result = new HashMap<>();
        result.put("likes", likes);
        result.put("dislikes", dislikes);
        result.put("mine", mine);
        return result;
    }

    /**
     * 校验链接有效性：存在、启用且在有效期内（startAt/endAt 为空表示不限）；
     * 未公开链接还要求访问密码与会话中提交的密码一致（区分大小写）。
     *
     * <p>执行流程：先查 Redis 门禁状态缓存——命中非 ok 状态直接拒绝；
     * 未命中时回源数据库评估并回写缓存；状态为 ok 后继续进入数据库
     * 查询步骤读取链接与投递内容。创建者修改/关闭链接会立即清缓存。</p>
     *
     * <p>密码校验不写入缓存：同一链接的公开状态与有效期是共享的，
     * 但密码是否匹配取决于每次请求携带的参数。</p>
     */
    private ShareLink requireValidLink(String shareUuid, String password) {
        // 第一步：Redis 门禁检查（存在、有效期、启用状态）。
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
        } else if (!Boolean.TRUE.equals(link.getEnabled())) {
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
        // 第三步：未公开链接校验访问密码（明文比较，区分大小写）。
        if (!Boolean.TRUE.equals(link.getIsPublic())) {
            String expected = link.getPassword();
            if (expected == null || expected.isBlank()) {
                // 历史数据缺少密码时按不可访问处理，避免未公开内容被绕过。
                throw BusinessException.forbidden(ErrorCodes.SHARE_PASSWORD_REQUIRED, "该分享链接需要访问密码");
            }
            if (password == null || password.isEmpty()) {
                throw BusinessException.unauthorized(ErrorCodes.SHARE_PASSWORD_REQUIRED, "请输入访问密码");
            }
            if (!expected.equals(password)) {
                throw BusinessException.forbidden(ErrorCodes.SHARE_PASSWORD_INCORRECT, "访问密码不正确");
            }
        }
        return link;
    }

    private BusinessException stateException(String state) {
        return switch (state) {
            case ShareLinkStateCache.STATE_MISSING ->
                    BusinessException.notFound(ErrorCodes.NOT_FOUND, "分享链接不存在");
            case ShareLinkStateCache.STATE_DISABLED ->
                    BusinessException.forbidden(ErrorCodes.LINK_DISABLED, "分享链接已失效");
            case ShareLinkStateCache.STATE_NOT_STARTED ->
                    BusinessException.forbidden(ErrorCodes.LINK_NOT_STARTED, "分享链接尚未生效");
            case ShareLinkStateCache.STATE_EXPIRED ->
                    BusinessException.forbidden(ErrorCodes.LINK_EXPIRED, "分享链接已过期");
            default -> BusinessException.internal(ErrorCodes.LINK_STATE_UNKNOWN, "分享链接状态异常");
        };
    }

    /** 评论按 parentId 组装为回复树；includeContact 仅本人端详情使用。 */
    private List<SharedCommentVO> buildTree(List<CommentRecord> comments, boolean includeContact,
                                            String actorKey) {
        // 只取「有头像的用户 ID」用于判断，不把用户 ID 写进响应。
        Set<String> avatarUserIds = avatarResolver.usersWithAvatar(comments.stream()
                .map(CommentRecord::getUserId)
                .filter(Objects::nonNull)
                .toList());
        Map<String, SharedCommentVO> byId = new LinkedHashMap<>();
        for (CommentRecord comment : comments) {
            SharedCommentVO item = SharedCommentVO.of(comment);
            item.setLikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_LIKE));
            item.setDislikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_DISLIKE));
            // 登录评论者显示本人头像；匿名评论使用默认占位头像。
            // 头像地址按评论序号读取，避免把评论者用户 ID 暴露给前端。
            if (comment.getUserId() != null && avatarUserIds.contains(comment.getUserId())) {
                item.setAvatarUrl(commentAvatarUrl(comment.getId()));
            }
            // 当前访问者在该评论（按评论序号定位）上的反应方向。
            if (actorKey != null) {
                String mine = reactionStore.reactionOf(ShareReactionStore.TARGET_COMMENT,
                        comment.getId(), actorKey);
                item.setLiked(ShareReactionStore.REACTION_LIKE.equals(mine));
                item.setDisliked(ShareReactionStore.REACTION_DISLIKE.equals(mine));
            }
            if (includeContact) {
                item.setContact(comment.getContact());
            }
            byId.put(comment.getId(), item);
        }
        List<SharedCommentVO> roots = new ArrayList<>();
        for (CommentRecord comment : comments) {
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

    /**
     * 评论头像地址：公开接口按评论序号读取，避免把评论者用户 ID 暴露给前端。
     */
    private String commentAvatarUrl(String commentId) {
        return CommentAvatarResolver.avatarUrl(commentId);
    }

    @Override
    public AvatarService.AvatarData commentAvatar(String commentId) {
        CommentRecord comment = commentMapper.selectById(commentId);
        if (comment == null || !Boolean.TRUE.equals(comment.getEnabled())) {
            throw BusinessException.notFound(ErrorCodes.COMMENT_NOT_FOUND, "评论不存在");
        }
        if (comment.getUserId() == null) {
            throw BusinessException.notFound(ErrorCodes.AVATAR_MISSING, "未设置头像");
        }
        return avatarService.read(comment.getUserId());
    }
}
