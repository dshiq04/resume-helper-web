package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationCollectionMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ShareCommentMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.mapper.ShareReactionMapper;
import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationCollection;
import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareComment;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkInfoVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 本人端分享链接实现。
 *
 * <p>share_link / share_comment / share_reaction 不参与租户拦截器
 * （公开接口无租户上下文），因此这里所有归属校验都显式按 tenant_id 过滤。</p>
 */
@Service
@RequiredArgsConstructor
public class ShareLinkServiceImpl implements ShareLinkService {

    private final ShareLinkMapper linkMapper;
    private final ShareCommentMapper commentMapper;
    private final ShareReactionMapper reactionMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationCollectionMapper collectionMapper;
    private final ApplicationCollectionItemMapper collectionItemMapper;
    private final ShareReactionStore reactionStore;
    private final ShareLinkStateCache stateCache;
    private final CommentAvatarResolver avatarResolver;

    @Override
    @Transactional
    public ShareLinkVO create(String applicationId, ShareLinkCreateDTO request) {
        // 最开始校验请求 ID：同一 requestId 已存在说明是重复生成请求，直接拒绝。
        String requestId = request.getRequestId() == null ? "" : request.getRequestId().trim();
        if (requestId.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED, "缺少唯一请求标识");
        }
        Long duplicate = linkMapper.selectCount(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getRequestId, requestId));
        if (duplicate != null && duplicate > 0) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "请勿重复提交，请关闭后重新打开");
        }

        ApplicationRecord record = applicationMapper.selectById(applicationId);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        boolean isPublic = request.getIsPublic() == null || request.getIsPublic();
        String password = normalizePassword(request.getPassword());
        if (!isPublic && password == null) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED, "非公开链接必须设置访问密码");
        }
        ShareLink link = new ShareLink();
        link.setTenantId(TenantContext.require());
        link.setShareUuid(UUID.randomUUID().toString());
        link.setRequestId(requestId);
        link.setShareType(ShareLink.TYPE_APPLICATION);
        link.setApplicationId(applicationId);
        link.setCollectionId(null);
        link.setIsPublic(isPublic);
        link.setPassword(isPublic ? null : password);
        link.setAllowComment(request.getAllowComment() == null || request.getAllowComment());
        link.setAllowAnonymousComment(Boolean.TRUE.equals(request.getAllowAnonymousComment()));
        link.setEnabled(true);
        link.setStartAt(request.getStartAt());
        link.setEndAt(request.getEndAt());
        link.setTotalLikes(0L);
        link.setTotalDislikes(0L);
        link.setCreatedAt(LocalDateTime.now());
        link.setUpdatedAt(LocalDateTime.now());
        int inserted;
        try {
            inserted = linkMapper.insert(link);
        } catch (DuplicateKeyException exception) {
            // 并发重复提交命中 request_id 唯一索引：拒绝并回滚。
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "请勿重复提交，请关闭后重新打开");
        }
        if (inserted != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_INSERT_FAILED,
                    "分享链接生成失败，请稍后重试");
        }
        // 防御性清理：理论上新 uuid 不会有旧状态缓存。
        stateCache.evict(link.getShareUuid());
        return ShareLinkVO.of(link);
    }

    @Override
    public List<ShareLinkVO> list(String applicationId) {
        List<ShareLink> links = linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getApplicationId, applicationId)
                .orderByDesc(ShareLink::getCreatedAt));
        List<ShareLinkVO> result = new ArrayList<>();
        for (ShareLink link : links) {
            result.add(ShareLinkVO.of(link));
        }
        return result;
    }

    /**
     * 管理页列表：当前租户创建的全部分享链接，按创建时间降序。
     * 附投递摘要与合并后的赞/踩计数、评论条数。
     */
    @Override
    public List<ShareLinkManageVO> listAll() {
        List<ShareLink> links = linkMapper.selectList(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .orderByDesc(ShareLink::getCreatedAt));
        if (links.isEmpty()) {
            return List.of();
        }

        Set<String> applicationIds = new HashSet<>();
        Set<String> collectionIds = new HashSet<>();
        for (ShareLink link : links) {
            if (ShareLink.TYPE_COLLECTION.equals(link.getShareType())) {
                if (link.getCollectionId() != null) {
                    collectionIds.add(link.getCollectionId());
                }
            } else if (link.getApplicationId() != null) {
                applicationIds.add(link.getApplicationId());
            }
        }
        Map<String, ApplicationRecord> applications = new HashMap<>();
        if (!applicationIds.isEmpty()) {
            for (ApplicationRecord record : applicationMapper.selectByIds(applicationIds)) {
                applications.put(record.getId(), record);
            }
        }
        Map<String, ApplicationCollection> collections = new HashMap<>();
        if (!collectionIds.isEmpty()) {
            for (ApplicationCollection collection : collectionMapper.selectList(
                    Wrappers.<ApplicationCollection>lambdaQuery()
                            .in(ApplicationCollection::getId, collectionIds))) {
                collections.put(collection.getId(), collection);
            }
        }
        Map<String, Long> collectionItemCounts = new HashMap<>();
        if (!collectionIds.isEmpty()) {
            for (ApplicationCollectionItem item : collectionItemMapper.selectList(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .in(ApplicationCollectionItem::getCollectionId, collectionIds)
                            .select(ApplicationCollectionItem::getCollectionId))) {
                collectionItemCounts.merge(item.getCollectionId(), 1L, Long::sum);
            }
        }
        // 评论计数：按 share_link_id 分组统计未删除的评论。
        Map<String, Long> commentCounts = new HashMap<>();
        for (ShareComment comment : commentMapper.selectList(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getEnabled, true)
                .select(ShareComment::getShareLinkId))) {
            commentCounts.merge(comment.getShareLinkId(), 1L, Long::sum);
        }

        List<ShareLinkManageVO> result = new ArrayList<>();
        for (ShareLink link : links) {
            ShareLinkManageVO vo = new ShareLinkManageVO();
            copyLink(link, vo);
            if (ShareLink.TYPE_COLLECTION.equals(link.getShareType())) {
                ApplicationCollection collection = collections.get(link.getCollectionId());
                if (collection != null) {
                    vo.setCollectionName(collection.getName());
                    vo.setCompanyName(collection.getName());
                    vo.setPosition(collection.getName());
                }
                vo.setCollectionItemCount(
                        collectionItemCounts.getOrDefault(link.getCollectionId(), 0L));
            } else {
                ApplicationRecord record = applications.get(link.getApplicationId());
                if (record != null) {
                    vo.setCompanyName(record.getCompanyName());
                    vo.setPosition(record.getPosition());
                    vo.setYear(record.getApplyYear());
                    vo.setCategory(record.getCategory());
                    vo.setStatus(record.getStatus());
                }
            }
            // 管理页看到的赞/踩是合并视图（MySQL 明细 + Redis 未合并成员）。
            vo.setTotalLikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                    link.getId(), ShareReactionStore.REACTION_LIKE));
            vo.setTotalDislikes(reactionStore.count(ShareReactionStore.TARGET_LINK,
                    link.getId(), ShareReactionStore.REACTION_DISLIKE));
            vo.setCommentCount(commentCounts.getOrDefault(link.getId(), 0L));
            result.add(vo);
        }
        return result;
    }

    /**
     * 修改链接：限时范围、公开方式、评论/匿名评论开关、启用状态。
     * null 字段保持原值；修改后立即清除 Redis 门禁状态缓存。
     *
     * <p>已开启的链接必须先关闭才能修改；唯一例外是本次请求把 enabled 置为
     * false（即关闭动作），避免无法正常关闭链接。</p>
     */
    @Override
    @Transactional
    public ShareLinkVO update(String shareUuid, ShareLinkUpdateDTO request) {
        // 修改请求同样使用一次性 UUID：已存在说明是重复的修改请求，直接拒绝。
        String requestId = request.getRequestId() == null ? "" : request.getRequestId().trim();
        if (requestId.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED, "缺少唯一请求标识");
        }
        Long duplicate = linkMapper.selectCount(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getRequestId, requestId));
        if (duplicate != null && duplicate > 0) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "请勿重复提交，请重新打开编辑窗口");
        }

        ShareLink link = requireOwnedLink(shareUuid);
        // 已开启的链接禁止修改；仅允许本次请求将 enabled 置为 false 以关闭链接。
        if (Boolean.TRUE.equals(link.getEnabled())
                && !Boolean.FALSE.equals(request.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED,
                    "链接已开启，请先关闭后再修改");
        }
        if (request.getStartAt() != null || request.getEndAt() != null) {
            LocalDateTime startAt = request.getStartAt() != null ? request.getStartAt() : link.getStartAt();
            LocalDateTime endAt = request.getEndAt() != null ? request.getEndAt() : link.getEndAt();
            if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "结束时间必须晚于开始时间");
            }
            link.setStartAt(startAt);
            link.setEndAt(endAt);
        }
        if (request.getIsPublic() != null) {
            link.setIsPublic(request.getIsPublic());
        }
        if (request.getPassword() != null) {
            link.setPassword(normalizePassword(request.getPassword()));
        }
        if (request.getAllowComment() != null) {
            link.setAllowComment(request.getAllowComment());
        }
        if (request.getAllowAnonymousComment() != null) {
            link.setAllowAnonymousComment(request.getAllowAnonymousComment());
        }
        if (request.getEnabled() != null) {
            link.setEnabled(request.getEnabled());
        }
        // 仅要求「可访问的未公开链接」必须带密码：已关闭的链接允许先关闭
        // 再补密码，避免历史数据（无密码）无法关闭或删除。
        if (!Boolean.TRUE.equals(link.getIsPublic())
                && Boolean.TRUE.equals(link.getEnabled())
                && normalizePassword(link.getPassword()) == null) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED, "非公开链接必须设置访问密码");
        }
        link.setRequestId(requestId);
        link.setUpdatedAt(LocalDateTime.now());
        int updated;
        try {
            updated = linkMapper.updateById(link);
        } catch (DuplicateKeyException exception) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "请勿重复提交，请重新打开编辑窗口");
        }
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_UPDATE_FAILED,
                    "分享链接修改失败，请稍后重试");
        }
        stateCache.evict(shareUuid);
        return ShareLinkVO.of(link);
    }

    @Override
    @Transactional
    public void revoke(String shareUuid) {
        ShareLink link = requireOwnedLink(shareUuid);
        link.setEnabled(false);
        link.setUpdatedAt(LocalDateTime.now());
        linkMapper.updateById(link);
        // 关闭后立即失效，公开访问的 Redis 门禁状态同步清除。
        stateCache.evict(shareUuid);
    }

    /**
     * 删除分享链接（硬删除）：连带删除评论、赞踩明细，并清理 Redis 中的
     * 门禁状态缓存与赞踩集合。
     *
     * <p>执行流程（任一检查不通过直接抛异常，事务回滚）：
     * ① 链接存在且属于当前租户 → ② 关联投递存在 → ③ 链接状态为已关闭；
     * 通过后依次删除：评论 → 赞踩明细 → 链接本体。
     * 删除步骤受影响条数与预期不符时抛异常，由 {@code @Transactional} 回滚。</p>
     */
    @Override
    @Transactional
    public void delete(String shareUuid) {
        // ① 链接存在（含归属校验），否则 404。
        ShareLink link = requireOwnedLink(shareUuid);
        boolean collectionShare = ShareLink.TYPE_COLLECTION.equals(link.getShareType());
        ApplicationRecord record = null;
        ApplicationCollection collection = null;
        List<ApplicationCollectionItem> collectionItems = List.of();
        if (collectionShare) {
            // ② 投递集分享：关联投递集必须存在。
            collection = collectionMapper.selectById(link.getCollectionId());
            if (collection == null) {
                throw BusinessException.notFound(ErrorCodes.COLLECTION_NOT_FOUND, "投递集不存在");
            }
            collectionItems = collectionItemMapper.selectList(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .eq(ApplicationCollectionItem::getCollectionId, collection.getId()));
        } else {
            // ② 单条投递分享：关联投递记录必须存在。
            record = applicationMapper.selectById(link.getApplicationId());
            if (record == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
            }
        }
        // ③ 仅已关闭（停用）的链接允许删除。
        if (Boolean.TRUE.equals(link.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED, "链接仍在启用中，请先关闭再删除");
        }

        List<ShareComment> comments = commentMapper.selectList(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getShareLinkId, link.getId()));

        // 先清理 Redis：每条评论与链接本体的赞踩集合、门禁状态缓存。
        for (ShareComment comment : comments) {
            reactionStore.purge(ShareReactionStore.TARGET_COMMENT, comment.getId());
        }
        reactionStore.purge(ShareReactionStore.TARGET_LINK, link.getId());

        // 删除评论：受影响条数必须与查询到的评论数一致。
        int commentDeleted = commentMapper.delete(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getShareLinkId, link.getId()));
        if (commentDeleted != comments.size()) {
            throw BusinessException.conflict(ErrorCodes.COMMENT_DELETE_FAILED,
                    "评论删除条数与预期不符，已回滚");
        }

        // 删除赞踩明细：链接本体的反应行 + 该链接下所有评论的反应行。
        reactionMapper.delete(Wrappers.<ShareReaction>lambdaQuery()
                .eq(ShareReaction::getTargetType, ShareReactionStore.TARGET_LINK)
                .eq(ShareReaction::getTargetId, link.getId()));
        if (!comments.isEmpty()) {
            reactionMapper.delete(Wrappers.<ShareReaction>lambdaQuery()
                    .eq(ShareReaction::getTargetType, ShareReactionStore.TARGET_COMMENT)
                    .in(ShareReaction::getTargetId,
                            comments.stream().map(ShareComment::getId).toList()));
        }

        // 投递集分享：先删除全部子项，再删除投递集本体，最后删除分享链接。
        if (collectionShare) {
            int itemsDeleted = collectionItemMapper.delete(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .eq(ApplicationCollectionItem::getCollectionId, collection.getId()));
            if (itemsDeleted != collectionItems.size()) {
                throw BusinessException.conflict(ErrorCodes.COLLECTION_ITEM_DELETE_FAILED,
                        "投递集明细删除条数与预期不符，已回滚");
            }
            int collectionDeleted = collectionMapper.deleteById(collection.getId());
            if (collectionDeleted != 1) {
                throw BusinessException.conflict(ErrorCodes.COLLECTION_DELETE_FAILED,
                        "投递集删除失败，已回滚");
            }
        }

        // 删除链接本体：必须恰好删除 1 行，否则抛异常回滚。
        int linkDeleted = linkMapper.deleteById(link.getId());
        if (linkDeleted != 1) {
            throw BusinessException.conflict(ErrorCodes.LINK_DELETE_FAILED,
                    "分享链接删除失败，已回滚");
        }
        // 删除后门禁状态立即失效（TTL 兜底之外的双保险）。
        stateCache.evict(shareUuid);
    }

    @Override
    public ShareLinkDetailVO detail(String shareUuid) {
        ShareLink link = requireOwnedLink(shareUuid);
        ShareLinkDetailVO vo = new ShareLinkDetailVO();
        copyLink(link, vo);

        List<ShareComment> comments = commentMapper.selectList(Wrappers.<ShareComment>lambdaQuery()
                .eq(ShareComment::getShareLinkId, link.getId())
                .orderByAsc(ShareComment::getCreatedAt));
        Set<String> avatarUserIds = avatarResolver.usersWithAvatar(comments.stream()
                .map(ShareComment::getUserId)
                .filter(Objects::nonNull)
                .toList());
        Map<String, SharedCommentVO> byId = new LinkedHashMap<>();
        List<SharedCommentVO> roots = new ArrayList<>();
        for (ShareComment comment : comments) {
            SharedCommentVO item = SharedCommentVO.of(comment);
            if (comment.getUserId() != null && avatarUserIds.contains(comment.getUserId())) {
                item.setAvatarUrl(CommentAvatarResolver.avatarUrl(comment.getId()));
            }
            item.setLikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_LIKE));
            item.setDislikes(reactionStore.count(ShareReactionStore.TARGET_COMMENT,
                    comment.getId(), ShareReactionStore.REACTION_DISLIKE));
            item.setContact(comment.getContact());
            byId.put(comment.getId(), item);
        }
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
        vo.setComments(roots);
        return vo;
    }

    /**
     * 分享操作弹窗信息：严格按「分享记录 → 投递 / 投递集 → 未公开密码」顺序校验，
     * 任一步不通过立即抛异常，由前端提示对应原因。
     */
    @Override
    public ShareLinkInfoVO info(String id) {
        // ① 分享记录存在且属于当前租户。
        ShareLink link = linkMapper.selectById(id);
        if (link == null || !TenantContext.require().equals(link.getTenantId())) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "分享链接不存在");
        }
        // ② 关联的投递记录 / 投递集存在。
        ShareLinkInfoVO vo;
        if (ShareLink.TYPE_COLLECTION.equals(link.getShareType())) {
            ApplicationCollection collection = collectionMapper.selectById(link.getCollectionId());
            if (collection == null) {
                throw BusinessException.notFound(ErrorCodes.COLLECTION_NOT_FOUND, "投递集不存在");
            }
            Long itemCount = collectionItemMapper.selectCount(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .eq(ApplicationCollectionItem::getCollectionId, collection.getId()));
            vo = ShareLinkInfoVO.ofCollection(link, collection, itemCount == null ? 0L : itemCount);
        } else {
            ApplicationRecord record = applicationMapper.selectById(link.getApplicationId());
            if (record == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
            }
            vo = ShareLinkInfoVO.of(link, record);
        }
        // ③ 未公开状态必须有密码且不超过 6 位。
        if (!Boolean.TRUE.equals(link.getIsPublic())) {
            String password = normalizePassword(link.getPassword());
            if (password == null) {
                throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED, "该分享链接未设置访问密码");
            }
            if (password.length() > 6) {
                throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_TOO_LONG, "访问密码最多 6 位");
            }
        }
        return vo;
    }

    private void copyLink(ShareLink link, ShareLinkVO vo) {
        ShareLinkVO source = ShareLinkVO.of(link);
        vo.setId(source.getId());
        vo.setShareType(source.getShareType());
        vo.setApplicationId(source.getApplicationId());
        vo.setCollectionId(source.getCollectionId());
        vo.setShareUuid(source.getShareUuid());
        vo.setIsPublic(source.getIsPublic());
        vo.setPassword(source.getPassword());
        vo.setAllowComment(source.getAllowComment());
        vo.setAllowAnonymousComment(source.getAllowAnonymousComment());
        vo.setEnabled(source.getEnabled());
        vo.setStartAt(source.getStartAt());
        vo.setEndAt(source.getEndAt());
        vo.setTotalLikes(source.getTotalLikes());
        vo.setTotalDislikes(source.getTotalDislikes());
        vo.setCreatedAt(source.getCreatedAt());
    }

    /** 空白密码视为未设置；其余按用户输入原样保存（区分大小写）。 */
    private String normalizePassword(String password) {
        return password == null || password.isBlank() ? null : password;
    }

    private ShareLink requireOwnedLink(String shareUuid) {
        ShareLink link = linkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getShareUuid, shareUuid));
        // share_link 不参与租户拦截，这里显式校验归属。
        if (link == null || !TenantContext.require().equals(link.getTenantId())) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "分享链接不存在");
        }
        return link;
    }
}
