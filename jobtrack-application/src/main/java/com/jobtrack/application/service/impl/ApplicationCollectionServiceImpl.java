package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.dto.ApplicationCollectionCreateDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionItemAddDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.application.pojo.vo.ApplicationCollectionItemVO;
import com.jobtrack.application.pojo.vo.ApplicationCollectionVO;
import com.jobtrack.application.service.ApplicationCollectionService;
import com.jobtrack.application.service.ApplicationHistoryService;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 投递集实现。
 *
 * <p>投递集父表已合并进 share_link：share_type = collection 的行就是投递集，
 * 子项 application_collection_item.collection_id 关联 share_link.id。</p>
 */
@Service
@RequiredArgsConstructor
public class ApplicationCollectionServiceImpl implements ApplicationCollectionService {

    private static final String TYPE_COLLECTION = ShareLink.TYPE_COLLECTION;

    private final ApplicationCollectionItemMapper itemMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final ApplicationHistoryService historyService;
    private final ShareLinkStateCache stateCache;
    private final RequestRecordGuard requestGuard;

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public ApplicationCollectionVO create(ApplicationCollectionCreateDTO request, String headerRequestId) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);
        String name = requireName(request.getName());
        LocalDateTime startAt = request.getStartAt();
        LocalDateTime endAt = request.getEndAt();
        if (startAt == null || endAt == null) {
            throw BusinessException.badRequest(ErrorCodes.RANGE_REQUIRED, "请选择有效期");
        }
        if (!endAt.isAfter(startAt)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "结束时间必须晚于开始时间");
        }
        boolean isPublic = Boolean.TRUE.equals(request.getIsPublic());
        String password = normalizePassword(request.getPassword());
        if (!isPublic && password == null) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED, "非公开投递集必须设置访问密码");
        }
        boolean allowComment = Boolean.TRUE.equals(request.getAllowComment());
        boolean allowAnonymous = Boolean.TRUE.equals(request.getAllowAnonymousComment());
        if (allowAnonymous && !allowComment) {
            throw BusinessException.badRequest(ErrorCodes.ANONYMOUS_REQUIRES_COMMENT,
                    "开启匿名评论前请先开启评论");
        }
        List<String> applicationIds = normalizeIds(request.getApplicationIds());
        if (applicationIds.size() < 2) {
            throw BusinessException.badRequest(ErrorCodes.TOO_FEW_APPLICATIONS,
                    "请至少选择 2 条不同的投递记录");
        }

        // 校验投递记录真实存在（投递表参与租户拦截，自动限定当前工作区）。
        List<ApplicationRecord> records = applicationMapper.selectByIds(applicationIds);
        Map<String, ApplicationRecord> recordMap = new HashMap<>();
        for (ApplicationRecord record : records) {
            recordMap.put(record.getId(), record);
        }
        for (String applicationId : applicationIds) {
            if (!recordMap.containsKey(applicationId)) {
                throw BusinessException.notFound(ErrorCodes.APPLICATION_NOT_FOUND,
                        "投递记录不存在：" + applicationId);
            }
        }

        String tenantId = TenantContext.require();
        ShareLink collection = new ShareLink();
        collection.setTenantId(tenantId);
        collection.setName(name);
        collection.setShareUuid(UUID.randomUUID().toString());
        collection.setShareType(TYPE_COLLECTION);
        collection.setApplicationId(null);
        collection.setIsPublic(isPublic);
        collection.setPassword(isPublic ? null : password);
        collection.setAllowComment(allowComment);
        collection.setAllowAnonymousComment(allowAnonymous);
        collection.setEnabled(true);
        collection.setStartAt(startAt);
        collection.setEndAt(endAt);
        collection.setTotalLikes(0L);
        collection.setTotalDislikes(0L);
        int inserted;
        try {
            inserted = shareLinkMapper.insert(collection);
        } catch (DuplicateKeyException exception) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "该请求已处理成功，请勿重复提交");
        }
        if (inserted != 1) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_INSERT_FAILED, "投递集创建失败，请稍后重试");
        }

        int order = 0;
        for (String applicationId : applicationIds) {
            ApplicationCollectionItem item = new ApplicationCollectionItem();
            item.setTenantId(tenantId);
            item.setCollectionId(collection.getId());
            item.setApplicationId(applicationId);
            item.setSortOrder(order++);
            int itemInserted = itemMapper.insert(item);
            if (itemInserted != 1) {
                throw BusinessException.internal(ErrorCodes.COLLECTION_ITEM_INSERT_FAILED,
                        "投递集明细写入失败，已回滚");
            }
        }
        stateCache.evict(collection.getShareUuid());
        requestGuard.record(requestId, "collection", collection.getId(), "collection.create");
        return ApplicationCollectionVO.of(collection, applicationIds.size());
    }

    @Override
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
    public List<ApplicationCollectionVO> list() {
        List<ShareLink> collections = shareLinkMapper.selectList(
                Wrappers.<ShareLink>lambdaQuery()
                        .eq(ShareLink::getTenantId, TenantContext.require())
                        .eq(ShareLink::getShareType, TYPE_COLLECTION)
                        .orderByDesc(ShareLink::getCreatedAt));
        List<ApplicationCollectionVO> result = new ArrayList<>();
        for (ShareLink collection : collections) {
            result.add(ApplicationCollectionVO.of(collection, countItems(collection.getId())));
        }
        return result;
    }

    @Override
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
    public ApplicationCollectionVO get(String id) {
        ShareLink collection = requireCollection(id);
        return ApplicationCollectionVO.of(collection, countItems(collection.getId()));
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public ApplicationCollectionVO update(String id, ApplicationCollectionUpdateDTO request,
                                          String headerRequestId) {
        return updateInternal(id, request, headerRequestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public ApplicationCollectionVO updateAsAdmin(String id, ApplicationCollectionUpdateDTO request,
                                                 String headerRequestId) {
        return updateInternal(id, request, headerRequestId, true);
    }

    private ApplicationCollectionVO updateInternal(String id, ApplicationCollectionUpdateDTO request,
                                                   String headerRequestId,
                                                   boolean ignoreEnabledLock) {
        String requestId = requestGuard.normalizeRequired(headerRequestId);
        requestGuard.checkUnused(requestId);

        ShareLink collection = requireCollection(id);
        String name = requireName(request.getName());
        LocalDateTime startAt = request.getStartAt();
        LocalDateTime endAt = request.getEndAt();
        if (startAt == null || endAt == null) {
            throw BusinessException.badRequest(ErrorCodes.RANGE_REQUIRED, "请选择有效期");
        }
        if (!endAt.isAfter(startAt)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "结束时间必须晚于开始时间");
        }
        boolean isPublic = Boolean.TRUE.equals(request.getIsPublic());
        String password = normalizePassword(request.getPassword());
        if (!isPublic && password == null) {
            throw BusinessException.badRequest(ErrorCodes.SHARE_PASSWORD_REQUIRED, "非公开投递集必须设置访问密码");
        }
        boolean allowComment = Boolean.TRUE.equals(request.getAllowComment());
        boolean allowAnonymous = Boolean.TRUE.equals(request.getAllowAnonymousComment());
        if (allowAnonymous && !allowComment) {
            throw BusinessException.badRequest(ErrorCodes.ANONYMOUS_REQUIRES_COMMENT,
                    "开启匿名评论前请先开启评论");
        }

        // 已开启的投递集禁止修改；需先在分享管理页关闭链接；管理员代管不受限制。
        if (!ignoreEnabledLock && Boolean.TRUE.equals(collection.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED,
                    "分享链接已开启，请先关闭后再修改或删除");
        }

        collection.setName(name);
        collection.setStartAt(startAt);
        collection.setEndAt(endAt);
        collection.setIsPublic(isPublic);
        collection.setPassword(isPublic ? null : password);
        collection.setAllowComment(allowComment);
        collection.setAllowAnonymousComment(allowAnonymous);
        collection.setUpdatedAt(LocalDateTime.now());
        int updated;
        try {
            updated = shareLinkMapper.updateById(collection);
        } catch (DuplicateKeyException exception) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "该请求已处理成功，请勿重复提交");
        }
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_UPDATE_FAILED,
                    "投递集修改失败，已回滚");
        }
        stateCache.evict(collection.getShareUuid());
        requestGuard.record(requestId, "collection", collection.getId(), "collection.update");
        return ApplicationCollectionVO.of(collection, countItems(collection.getId()));
    }

    @Override
    @Cacheable(cacheNames = CacheNames.SHARE_LINKS)
    public PageResult<ApplicationCollectionItemVO> items(String id, String search, String category,
                                                         int page, int pageSize) {
        ShareLink collection = requireCollection(id);
        int currentPage = Math.max(page, 1);
        int currentSize = Math.min(Math.max(pageSize, 1), 100);

        List<ApplicationCollectionItem> items = itemMapper.selectList(
                Wrappers.<ApplicationCollectionItem>lambdaQuery()
                        .eq(ApplicationCollectionItem::getCollectionId, collection.getId())
                        .orderByAsc(ApplicationCollectionItem::getSortOrder)
                        .orderByAsc(ApplicationCollectionItem::getCreatedAt));
        List<ApplicationCollectionItemVO> all = new ArrayList<>();
        if (!items.isEmpty()) {
            List<String> applicationIds = items.stream()
                    .map(ApplicationCollectionItem::getApplicationId).toList();
            Map<String, ApplicationRecord> records = new LinkedHashMap<>();
            for (ApplicationRecord record : applicationMapper.selectByIds(applicationIds)) {
                records.put(record.getId(), record);
            }
            List<ApplicationRecord> ordered = new ArrayList<>();
            for (ApplicationCollectionItem item : items) {
                ApplicationRecord record = records.get(item.getApplicationId());
                if (record != null) {
                    ordered.add(record);
                }
            }
            historyService.attachStatusDays(ordered);
            String keyword = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
            String normalizedCategory = category == null ? "" : category.trim();
            for (ApplicationCollectionItem item : items) {
                ApplicationRecord record = records.get(item.getApplicationId());
                if (record == null) {
                    continue;
                }
                if (!normalizedCategory.isEmpty() && !normalizedCategory.equals(record.getCategory())) {
                    continue;
                }
                if (!keyword.isEmpty() && !matches(record, keyword)) {
                    continue;
                }
                all.add(ApplicationCollectionItemVO.of(item, record));
            }
        }

        int total = all.size();
        int from = Math.min((currentPage - 1) * currentSize, total);
        int to = Math.min(from + currentSize, total);
        return PageResult.of(new ArrayList<>(all.subList(from, to)), total,
                currentPage, currentSize);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public int addItems(String id, ApplicationCollectionItemAddDTO request, String headerRequestId) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        List<String> applicationIds = normalizeIds(request.getApplicationIds());
        if (applicationIds.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择 1 条投递记录");
        }
        ShareLink collection = requireCollection(id);
        // ① 批量查出投递记录，避免循环 selectById。
        Map<String, ApplicationRecord> records = new HashMap<>();
        for (ApplicationRecord record : applicationMapper.selectByIds(applicationIds)) {
            records.put(record.getId(), record);
        }
        for (String applicationId : applicationIds) {
            if (!records.containsKey(applicationId)) {
                throw BusinessException.notFound(ErrorCodes.APPLICATION_NOT_FOUND,
                        "投递记录不存在：" + applicationId);
            }
        }
        // ② 一次查出已有子项与最大排序号，避免循环 selectCount / nextSortOrder。
        List<ApplicationCollectionItem> existingItems = itemMapper.selectList(
                Wrappers.<ApplicationCollectionItem>lambdaQuery()
                        .eq(ApplicationCollectionItem::getCollectionId, collection.getId())
                        .in(ApplicationCollectionItem::getApplicationId, applicationIds));
        Set<String> existingIds = new LinkedHashSet<>();
        int nextOrder = 0;
        for (ApplicationCollectionItem item : existingItems) {
            existingIds.add(item.getApplicationId());
            if (item.getSortOrder() != null) {
                nextOrder = Math.max(nextOrder, item.getSortOrder() + 1);
            }
        }
        if (!existingIds.isEmpty()) {
            String applicationId = existingIds.iterator().next();
            ApplicationRecord record = records.get(applicationId);
            throw BusinessException.conflict(ErrorCodes.APPLICATION_ALREADY_IN_COLLECTION,
                    "该投递已在投递集中：" + (record == null ? applicationId : record.getCompanyName()));
        }
        // ③ 补齐已存在子项之后的排序号，再批量插入。
        ApplicationCollectionItem last = itemMapper.selectOne(
                Wrappers.<ApplicationCollectionItem>lambdaQuery()
                        .eq(ApplicationCollectionItem::getCollectionId, collection.getId())
                        .orderByDesc(ApplicationCollectionItem::getSortOrder)
                        .last("LIMIT 1"));
        if (last != null && last.getSortOrder() != null) {
            nextOrder = Math.max(nextOrder, last.getSortOrder() + 1);
        }
        List<ApplicationCollectionItem> items = new ArrayList<>(applicationIds.size());
        for (String applicationId : applicationIds) {
            ApplicationCollectionItem item = new ApplicationCollectionItem();
            item.setTenantId(TenantContext.require());
            item.setCollectionId(collection.getId());
            item.setApplicationId(applicationId);
            item.setSortOrder(nextOrder++);
            items.add(item);
        }
        int inserted = 0;
        try {
            for (ApplicationCollectionItem item : items) {
                inserted += itemMapper.insert(item);
            }
        } catch (DuplicateKeyException exception) {
            String applicationId = applicationIds.get(0);
            ApplicationRecord record = records.get(applicationId);
            throw BusinessException.conflict(ErrorCodes.APPLICATION_ALREADY_IN_COLLECTION,
                    "该投递已在投递集中：" + (record == null ? applicationId : record.getCompanyName()));
        }
        if (inserted != items.size()) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_ITEM_INSERT_FAILED,
                    "新增投递失败，已回滚");
        }
        requestGuard.record(requestId, "collection", collection.getId(), "collection.items.add");
        return inserted;
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public void removeItem(String id, String itemId, String headerRequestId) {
        removeItemInternal(id, itemId, headerRequestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = CacheNames.SHARE_LINKS, allEntries = true)
    public void removeItemAsAdmin(String id, String itemId, String headerRequestId) {
        removeItemInternal(id, itemId, headerRequestId, true);
    }

    private void removeItemInternal(String id, String itemId, String headerRequestId,
                                    boolean ignoreEnabledLock) {
        String requestId = requestGuard.normalizeOptional(headerRequestId);
        requestGuard.checkUnused(requestId);
        // ① 投递集必须存在。
        ShareLink collection = requireCollection(id);
        // ② 子项记录必须存在。
        ApplicationCollectionItem item = itemMapper.selectById(itemId);
        if (item == null) {
            throw BusinessException.notFound(ErrorCodes.COLLECTION_ITEM_NOT_FOUND, "投递集明细不存在");
        }
        // ③ 子项必须属于该投递集。
        if (!collection.getId().equals(item.getCollectionId())) {
            throw BusinessException.notFound(ErrorCodes.COLLECTION_ITEM_MISMATCH,
                    "该投递不属于此投递集");
        }
        // ④ 公开链接已开启时禁止删除，避免公开页内容与投递集不一致；管理员代管不受限制。
        if (!ignoreEnabledLock && Boolean.TRUE.equals(collection.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED,
                    "公开链接已开启，请先关闭后再删除投递");
        }
        int deleted = itemMapper.deleteById(item.getId());
        if (deleted != 1) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_ITEM_DELETE_FAILED,
                    "删除投递失败，已回滚");
        }
        requestGuard.record(requestId, "collection", collection.getId(), "collection.item.remove");
    }

    private ShareLink requireCollection(String id) {
        if (id == null || id.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "投递集编号不正确");
        }
        ShareLink collection = shareLinkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getId, id)
                .eq(ShareLink::getShareType, TYPE_COLLECTION));
        if (collection == null) {
            throw BusinessException.notFound(ErrorCodes.COLLECTION_NOT_FOUND, "投递集不存在");
        }
        return collection;
    }

    private long countItems(String collectionId) {
        Long count = itemMapper.selectCount(Wrappers.<ApplicationCollectionItem>lambdaQuery()
                .eq(ApplicationCollectionItem::getCollectionId, collectionId));
        return count == null ? 0L : count;
    }

    private int nextSortOrder(String collectionId) {
        ApplicationCollectionItem last = itemMapper.selectOne(
                Wrappers.<ApplicationCollectionItem>lambdaQuery()
                        .eq(ApplicationCollectionItem::getCollectionId, collectionId)
                        .orderByDesc(ApplicationCollectionItem::getSortOrder)
                        .last("LIMIT 1"));
        return last == null || last.getSortOrder() == null ? 0 : last.getSortOrder() + 1;
    }

    private boolean matches(ApplicationRecord record, String keyword) {
        return contains(record.getCompanyName(), keyword)
                || contains(record.getPosition(), keyword)
                || contains(record.getLink(), keyword)
                || contains(record.getNotes(), keyword)
                || contains(record.getCity(), keyword)
                || contains(record.getChannel(), keyword)
                || contains(record.getSalary(), keyword)
                || contains(record.getContact(), keyword);
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private String requireName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.NAME_REQUIRED, "请输入投递集名称");
        }
        if (name.length() > 128) {
            throw BusinessException.badRequest(ErrorCodes.NAME_TOO_LONG, "投递集名称不能超过 128 个字符");
        }
        return name;
    }

    private List<String> normalizeIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String id : ids) {
            if (id != null && !id.isBlank()) {
                unique.add(id.trim());
            }
        }
        return new ArrayList<>(unique);
    }

    private String normalizePassword(String password) {
        return password == null || password.isBlank() ? null : password;
    }
}
