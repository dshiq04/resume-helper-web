package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.CommentRecordMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.mapper.ShareReactionMapper;
import com.jobtrack.application.pojo.dto.ShareLinkCreateDTO;
import com.jobtrack.application.pojo.dto.ShareLinkUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.CommentRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.po.ShareReaction;
import com.jobtrack.application.pojo.vo.ShareLinkDetailVO;
import com.jobtrack.application.pojo.vo.ShareLinkInfoVO;
import com.jobtrack.application.pojo.vo.ShareLinkManageVO;
import com.jobtrack.application.pojo.vo.SharedCommentVO;
import com.jobtrack.application.pojo.vo.ShareLinkVO;
import com.jobtrack.application.service.ShareLinkService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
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
 * <p>share_link / comment_record / share_reaction 不参与租户拦截器
 * （公开接口无租户上下文），因此这里所有归属校验都显式按 tenant_id 过滤。
 * 投递集已合并进 share_link：share_type = collection 的记录既是投递集也是分享入口。</p>
 */
@Service
@RequiredArgsConstructor
public class ShareLinkServiceImpl implements ShareLinkService {

    private final ShareLinkMapper linkMapper;
    private final CommentRecordMapper commentMapper;
    private final ShareReactionMapper reactionMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationCollectionItemMapper collectionItemMapper;
    private final ShareReactionStore reactionStore;
    private final ShareLinkStateCache stateCache;
    private final CommentAvatarResolver avatarResolver;
    private final RequestRecordGuard requestGuard;

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public ShareLinkVO create(String applicationId, ShareLinkCreateDTO request, String headerRequestId) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);

        ApplicationRecord record = applicationMapper.selectById(applicationId);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        // 一个投递条目只能生成一条分享链接：已有记录时直接拒绝，避免重复生成。
        Long existingLinks = linkMapper.selectCount(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getApplicationId, applicationId)
                .eq(ShareLink::getShareType, ShareLink.TYPE_APPLICATION));
        if (existingLinks != null && existingLinks > 0) {
            throw BusinessException.conflict(ErrorCodes.SHARE_LINK_ALREADY_EXISTS,
                    "该投递已生成分享链接，一个投递只能生成一条链接");
        }
        boolean isPublic = request.getIsPublic() == null || request.getIsPublic();
        String password = normalizePassword(request.getPassword());
        if (!isPublic && password == null) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED, "非公开链接必须设置访问密码");
        }
        ShareLink link = new ShareLink();
        link.setTenantId(TenantContext.require());
        link.setShareUuid(UUID.randomUUID().toString());
        link.setShareType(ShareLink.TYPE_APPLICATION);
        link.setApplicationId(applicationId);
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
            // 并发提交不同 requestId 时由 (tenant_id, application_id) 唯一索引兜底。
            throw BusinessException.conflict(ErrorCodes.SHARE_LINK_ALREADY_EXISTS,
                    "该投递已生成分享链接，一个投递只能生成一条链接");
        }
        if (inserted != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_INSERT_FAILED,
                    "分享链接生成失败，请稍后重试");
        }
        requestGuard.record(requestId, "share_link", link.getId(), "share_link.create");
        // 防御性清理：理论上新 uuid 不会有旧状态缓存。
        stateCache.evict(link.getShareUuid());
        return ShareLinkVO.of(link);
    }

    @Override
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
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
     * 附投递摘要与合并后的赞/踩计数、评论条数；支持关键字、状态、类型筛选与分页。
     * 关键字通过 ngram 全文索引匹配企业名称 / 投递集名称。
     */
    @Override
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
    public PageResult<ShareLinkManageVO> listAll(int page, int pageSize,
                                                 String search, String status, String type) {
        int currentPage = Math.max(1, page);
        int currentSize = Math.min(Math.max(1, pageSize), 100);
        String keyword = normalizeSearch(search);
        Boolean enabled = normalizeEnabledFilter(status);
        String shareType = normalizeShareTypeFilter(type);
        Page<ShareLink> pageResult = linkMapper.selectManagePage(
                new Page<>(currentPage, currentSize),
                TenantContext.require(),
                keyword,
                enabled,
                shareType);
        List<ShareLink> links = pageResult.getRecords();
        if (links.isEmpty()) {
            return PageResult.of(List.of(), pageResult.getTotal(), currentPage, currentSize);
        }
        List<String> linkIds = links.stream().map(ShareLink::getId).toList();

        Set<String> applicationIds = new HashSet<>();
        Set<String> collectionIds = new HashSet<>();
        for (ShareLink link : links) {
            if (ShareLink.TYPE_COLLECTION.equals(link.getShareType())) {
                collectionIds.add(link.getId());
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
        Map<String, Long> collectionItemCounts = new HashMap<>();
        if (!collectionIds.isEmpty()) {
            for (ApplicationCollectionItem item : collectionItemMapper.selectList(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .in(ApplicationCollectionItem::getCollectionId, collectionIds)
                            .select(ApplicationCollectionItem::getCollectionId))) {
                collectionItemCounts.merge(item.getCollectionId(), 1L, Long::sum);
            }
        }
        // 评论计数：只统计当前页链接 ID 集合，避免扫描租户下全部评论。
        Map<String, Long> commentCounts = new HashMap<>();
        for (CommentRecord comment : commentMapper.selectList(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTenantId, TenantContext.require())
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK)
                .eq(CommentRecord::getEnabled, true)
                .in(CommentRecord::getTargetId, linkIds)
                .select(CommentRecord::getTargetId))) {
            commentCounts.merge(comment.getTargetId(), 1L, Long::sum);
        }
        // 赞/踩计数：一次查询 + 批量读取 Redis，避免每条链接 2 次 SQL。
        Map<String, long[]> reactionCounts = reactionStore.countByTargets(
                ShareReactionStore.TARGET_LINK, linkIds);

        List<ShareLinkManageVO> result = new ArrayList<>();
        for (ShareLink link : links) {
            ShareLinkManageVO vo = new ShareLinkManageVO();
            copyLink(link, vo);
            if (ShareLink.TYPE_COLLECTION.equals(link.getShareType())) {
                String collectionName = link.getName();
                if (collectionName != null) {
                    vo.setCollectionName(collectionName);
                    vo.setName(collectionName);
                    vo.setCompanyName(collectionName);
                    vo.setPosition(collectionName);
                }
                vo.setCollectionItemCount(collectionItemCounts.getOrDefault(link.getId(), 0L));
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
            long[] counts = reactionCounts.get(link.getId());
            vo.setTotalLikes(counts == null ? 0L : counts[0]);
            vo.setTotalDislikes(counts == null ? 0L : counts[1]);
            vo.setCommentCount(commentCounts.getOrDefault(link.getId(), 0L));
            result.add(vo);
        }
        return PageResult.of(result, pageResult.getTotal(), currentPage, currentSize);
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
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public ShareLinkVO update(String shareUuid, ShareLinkUpdateDTO request, String headerRequestId) {
        return updateInternal(shareUuid, request, headerRequestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public ShareLinkVO updateAsAdmin(String shareUuid, ShareLinkUpdateDTO request,
                                     String headerRequestId) {
        return updateInternal(shareUuid, request, headerRequestId, true);
    }

    private ShareLinkVO updateInternal(String shareUuid, ShareLinkUpdateDTO request,
                                       String headerRequestId, boolean ignoreEnabledLock) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);

        ShareLink link = requireOwnedLink(shareUuid);
        // 已开启的链接禁止修改；仅允许本次请求将 enabled 置为 false 以关闭链接；管理员代管不受限制。
        if (!ignoreEnabledLock && Boolean.TRUE.equals(link.getEnabled())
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
        link.setUpdatedAt(LocalDateTime.now());
        int updated;
        try {
            updated = linkMapper.updateById(link);
        } catch (DuplicateKeyException exception) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "该请求已处理成功，请勿重复提交");
        }
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_UPDATE_FAILED,
                    "分享链接修改失败，请稍后重试");
        }
        requestGuard.record(requestId, "share_link", link.getId(), "share_link.update");
        stateCache.evict(shareUuid);
        return ShareLinkVO.of(link);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public void revoke(String shareUuid, String headerRequestId) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        ShareLink link = requireOwnedLink(shareUuid);
        link.setEnabled(false);
        link.setUpdatedAt(LocalDateTime.now());
        int updated = linkMapper.updateById(link);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_UPDATE_FAILED,
                    "分享链接关闭失败，请稍后重试");
        }
        requestGuard.record(requestId, "share_link", link.getId(), "share_link.revoke");
        // 关闭后立即失效，公开访问的 Redis 门禁状态同步清除。
        stateCache.evict(shareUuid);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public Map<String, Object> batchRevoke(List<String> uuids, String headerRequestId) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        List<String> normalized = normalizeUuids(uuids);
        List<String> changed = new ArrayList<>();
        for (String uuid : normalized) {
            ShareLink link = requireOwnedLink(uuid);
            if (!Boolean.TRUE.equals(link.getEnabled())) {
                // 已关闭的链接幂等跳过，不重复写库。
                continue;
            }
            link.setEnabled(false);
            link.setUpdatedAt(LocalDateTime.now());
            int updated = linkMapper.updateById(link);
            if (updated != 1) {
                throw BusinessException.internal(ErrorCodes.SHARE_LINK_UPDATE_FAILED,
                        "分享链接关闭失败，请稍后重试");
            }
            stateCache.evict(uuid);
            changed.add(link.getId());
        }
        if (!changed.isEmpty() || requestId != null) {
            requestGuard.record(requestId, "share_link", requestGuard.joinTargetIds(changed),
                    "share_link.batch.revoke");
        }
        return Map.of("revoked", changed.size());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public Map<String, Object> batchReopen(List<String> uuids, String headerRequestId) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        List<String> normalized = normalizeUuids(uuids);
        List<String> changed = new ArrayList<>();
        for (String uuid : normalized) {
            ShareLink link = requireOwnedLink(uuid);
            if (Boolean.TRUE.equals(link.getEnabled())) {
                continue;
            }
            if (!Boolean.TRUE.equals(link.getIsPublic())
                    && normalizePassword(link.getPassword()) == null) {
                throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED,
                        "非公开链接必须设置访问密码");
            }
            link.setEnabled(true);
            link.setUpdatedAt(LocalDateTime.now());
            int updated = linkMapper.updateById(link);
            if (updated != 1) {
                throw BusinessException.internal(ErrorCodes.SHARE_LINK_UPDATE_FAILED,
                        "分享链接重新开启失败，请稍后重试");
            }
            stateCache.evict(uuid);
            changed.add(link.getId());
        }
        if (!changed.isEmpty() || requestId != null) {
            requestGuard.record(requestId, "share_link", requestGuard.joinTargetIds(changed),
                    "share_link.batch.reopen");
        }
        return Map.of("reopened", changed.size());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public Map<String, Object> batchDelete(List<String> uuids, String headerRequestId) {
        return batchDeleteInternal(uuids, headerRequestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public Map<String, Object> batchDeleteAsAdmin(List<String> uuids, String headerRequestId) {
        return batchDeleteInternal(uuids, headerRequestId, true);
    }

    private Map<String, Object> batchDeleteInternal(List<String> uuids, String headerRequestId,
                                                    boolean ignoreEnabledLock) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        List<String> normalized = normalizeUuids(uuids);
        List<String> deleted = new ArrayList<>();
        for (String uuid : normalized) {
            ShareLink link = requireOwnedLink(uuid);
            deleteInternal(link, ignoreEnabledLock);
            deleted.add(link.getId());
        }
        requestGuard.record(requestId, "share_link", requestGuard.joinTargetIds(deleted),
                "share_link.batch.delete");
        return Map.of("deleted", deleted.size());
    }

    private List<String> normalizeUuids(List<String> uuids) {
        if (uuids == null) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择 1 条分享链接");
        }
        List<String> result = uuids.stream()
                .filter(uuid -> uuid != null && !uuid.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (result.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择 1 条分享链接");
        }
        if (result.size() > 200) {
            throw BusinessException.badRequest(ErrorCodes.TOO_MANY_IDS, "单次最多操作 200 条分享链接");
        }
        return result;
    }

    /**
     * 删除分享链接（硬删除）：连带删除评论、赞踩明细与投递集子项，并清理 Redis 中的
     * 门禁状态缓存与赞踩集合。
     */
    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public void delete(String shareUuid, String headerRequestId) {
        deleteInternal(shareUuid, headerRequestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public void deleteAsAdmin(String shareUuid, String headerRequestId) {
        deleteInternal(shareUuid, headerRequestId, true);
    }

    private void deleteInternal(String shareUuid, String headerRequestId,
                                boolean ignoreEnabledLock) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        // ① 链接存在（含归属校验），否则 404。
        ShareLink link = requireOwnedLink(shareUuid);
        deleteInternal(link, ignoreEnabledLock);
        requestGuard.record(requestId, "share_link", link.getId(), "share_link.delete");
    }

    /** 删除单条链接的业务实现（不含 requestId 记录，供单条与批量接口复用）。 */
    private void deleteInternal(ShareLink link, boolean ignoreEnabledLock) {
        String shareUuid = link.getShareUuid();
        boolean collectionShare = ShareLink.TYPE_COLLECTION.equals(link.getShareType());
        if (!collectionShare) {
            // 单条投递分享：关联投递记录必须存在。
            ApplicationRecord record = applicationMapper.selectById(link.getApplicationId());
            if (record == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
            }
        }
        // ② 仅已关闭（停用）的链接允许删除；管理员代管不受限制。
        if (!ignoreEnabledLock && Boolean.TRUE.equals(link.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED, "链接仍在启用中，请先关闭再删除");
        }

        List<CommentRecord> comments = commentMapper.selectList(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK)
                .eq(CommentRecord::getTargetId, link.getId()));

        // 先清理 Redis：每条评论与链接本体的赞踩集合、门禁状态缓存。
        for (CommentRecord comment : comments) {
            reactionStore.purge(ShareReactionStore.TARGET_COMMENT, comment.getId());
        }
        reactionStore.purge(ShareReactionStore.TARGET_LINK, link.getId());

        // 删除评论：受影响条数必须与查询到的评论数一致。
        int commentDeleted = commentMapper.delete(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK)
                .eq(CommentRecord::getTargetId, link.getId()));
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
                            comments.stream().map(CommentRecord::getId).toList()));
        }

        // 投递集分享：先删除全部子项，再删除 share_link 记录本体。
        if (collectionShare) {
            List<ApplicationCollectionItem> collectionItems = collectionItemMapper.selectList(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .eq(ApplicationCollectionItem::getCollectionId, link.getId()));
            int itemsDeleted = collectionItemMapper.delete(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .eq(ApplicationCollectionItem::getCollectionId, link.getId()));
            if (itemsDeleted != collectionItems.size()) {
                throw BusinessException.conflict(ErrorCodes.COLLECTION_ITEM_DELETE_FAILED,
                        "投递集明细删除条数与预期不符，已回滚");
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
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
    public ShareLinkDetailVO detail(String shareUuid) {
        ShareLink link = requireOwnedLink(shareUuid);
        ShareLinkDetailVO vo = new ShareLinkDetailVO();
        copyLink(link, vo);

        List<CommentRecord> comments = commentMapper.selectList(Wrappers.<CommentRecord>lambdaQuery()
                .eq(CommentRecord::getTargetType, CommentRecord.TARGET_SHARE_LINK)
                .eq(CommentRecord::getTargetId, link.getId())
                .orderByAsc(CommentRecord::getCreatedAt));
        Set<String> avatarUserIds = avatarResolver.usersWithAvatar(comments.stream()
                .map(CommentRecord::getUserId)
                .filter(Objects::nonNull)
                .toList());
        Map<String, SharedCommentVO> byId = new LinkedHashMap<>();
        List<SharedCommentVO> roots = new ArrayList<>();
        // 一次性统计当前链接全部评论的赞/踩，避免每条评论 2 次查询。
        Map<String, long[]> commentReactions = reactionStore.countByTargets(
                ShareReactionStore.TARGET_COMMENT,
                comments.stream().map(CommentRecord::getId).toList());
        for (CommentRecord comment : comments) {
            SharedCommentVO item = SharedCommentVO.of(comment);
            if (comment.getUserId() != null && avatarUserIds.contains(comment.getUserId())) {
                item.setAvatarUrl(CommentAvatarResolver.avatarUrl(comment.getId()));
            }
            long[] counts = commentReactions.get(comment.getId());
            item.setLikes(counts == null ? 0L : counts[0]);
            item.setDislikes(counts == null ? 0L : counts[1]);
            item.setContact(comment.getContact());
            byId.put(comment.getId(), item);
        }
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
        vo.setComments(roots);
        return vo;
    }

    /**
     * 分享操作弹窗信息：严格按「分享记录 → 投递 / 投递集 → 未公开密码」顺序校验，
     * 任一步不通过立即抛异常，由前端提示对应原因。
     */
    @Override
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
    public ShareLinkInfoVO info(String id) {
        // ① 分享记录存在且属于当前租户。
        ShareLink link = linkMapper.selectById(id);
        if (link == null || !TenantContext.require().equals(link.getTenantId())) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "分享链接不存在");
        }
        // ② 关联的投递记录 / 投递集存在。
        ShareLinkInfoVO vo;
        if (ShareLink.TYPE_COLLECTION.equals(link.getShareType())) {
            Long itemCount = collectionItemMapper.selectCount(
                    Wrappers.<ApplicationCollectionItem>lambdaQuery()
                            .eq(ApplicationCollectionItem::getCollectionId, link.getId()));
            vo = ShareLinkInfoVO.ofCollection(link, itemCount == null ? 0L : itemCount);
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

    /** 关键字去首尾空白；空字符串视为不筛选。 */
    private String normalizeSearch(String search) {
        return search == null || search.isBlank() ? null : search.trim();
    }

    /** 状态筛选：enabled / disabled（兼容 open / closed），空值或 all 表示不筛选。 */
    private Boolean normalizeEnabledFilter(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String value = status.trim().toLowerCase();
        if ("all".equals(value)) {
            return null;
        }
        if ("enabled".equals(value) || "open".equals(value) || "true".equals(value)) {
            return Boolean.TRUE;
        }
        if ("disabled".equals(value) || "closed".equals(value) || "false".equals(value)) {
            return Boolean.FALSE;
        }
        throw BusinessException.badRequest(ErrorCodes.INVALID_STATUS, "无效的分享状态筛选");
    }

    /** 类型筛选：application / collection，空值或 all 表示不筛选。 */
    private String normalizeShareTypeFilter(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        String value = type.trim().toLowerCase();
        if ("all".equals(value)) {
            return null;
        }
        if (ShareLink.TYPE_APPLICATION.equals(value) || ShareLink.TYPE_COLLECTION.equals(value)) {
            return value;
        }
        throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS, "无效的分享类型筛选");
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
