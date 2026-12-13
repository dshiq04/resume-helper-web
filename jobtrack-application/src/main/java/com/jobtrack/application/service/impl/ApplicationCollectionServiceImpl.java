package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationCollectionMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.dto.ApplicationCollectionCreateDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionItemAddDTO;
import com.jobtrack.application.pojo.dto.ApplicationCollectionUpdateDTO;
import com.jobtrack.application.pojo.po.ApplicationCollection;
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
 * <p>生成流程：Spring Validation 校验请求格式 → 功能代码校验业务规则 →
 * 校验投递真实存在 → 插入投递集（受影响行数必须为 1）→ 插入父子关系 →
 * 在 share_link 写入对外分享记录。任一步失败由 {@code @Transactional} 回滚。</p>
 *
 * <p>编辑流程：父表保存投递集基本信息，子表 application_collection_item
 * 保存集合成员；新增与删除都会校验投递、投递集、父子关系是否存在，
 * 并校验受影响行数是否为 1。</p>
 */
@Service
@RequiredArgsConstructor
public class ApplicationCollectionServiceImpl implements ApplicationCollectionService {

    private final ApplicationCollectionMapper collectionMapper;
    private final ApplicationCollectionItemMapper itemMapper;
    private final ApplicationRecordMapper applicationMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final ApplicationHistoryService historyService;
    private final ShareLinkStateCache stateCache;

    @Override
    @Transactional
    public ApplicationCollectionVO create(ApplicationCollectionCreateDTO request) {
        String requestId = request.getRequestId() == null ? "" : request.getRequestId().trim();
        // Spring Validation 已保证非空和 UUID 格式，这里保留防御性校验。
        if (requestId.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED, "缺少唯一请求标识");
        }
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

        // requestId 唯一索引：重复提交直接拒绝，避免用户连续点击生成多份投递集。
        Long existing = collectionMapper.selectCount(
                new QueryWrapper<ApplicationCollection>().eq("request_id", requestId));
        if (existing != null && existing > 0) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "请勿重复提交，请关闭后重新打开");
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

        ApplicationCollection collection = new ApplicationCollection();
        collection.setTenantId(TenantContext.require());
        collection.setRequestId(requestId);
        collection.setName(name);
        collection.setIsPublic(isPublic);
        collection.setPassword(isPublic ? null : password);
        collection.setAllowComment(allowComment);
        collection.setAllowAnonymousComment(allowAnonymous);
        collection.setEnabled(true);
        collection.setStartAt(startAt);
        collection.setEndAt(endAt);
        collection.setTotalLikes(0L);
        collection.setTotalDislikes(0L);

        int collectionInserted;
        try {
            collectionInserted = collectionMapper.insert(collection);
        } catch (DuplicateKeyException exception) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST, "请勿重复提交，请关闭后重新打开");
        }
        if (collectionInserted != 1) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_INSERT_FAILED, "投递集创建失败，请稍后重试");
        }

        int order = 0;
        for (String applicationId : applicationIds) {
            ApplicationCollectionItem item = new ApplicationCollectionItem();
            item.setTenantId(TenantContext.require());
            item.setCollectionId(collection.getId());
            item.setApplicationId(applicationId);
            item.setSortOrder(order++);
            int itemInserted = itemMapper.insert(item);
            if (itemInserted != 1) {
                throw BusinessException.internal(ErrorCodes.COLLECTION_ITEM_INSERT_FAILED,
                        "投递集明细写入失败，已回滚");
            }
        }

        ShareLink link = new ShareLink();
        link.setTenantId(TenantContext.require());
        link.setShareUuid(UUID.randomUUID().toString());
        link.setShareType(ShareLink.TYPE_COLLECTION);
        link.setApplicationId(null);
        link.setCollectionId(collection.getId());
        link.setIsPublic(isPublic);
        link.setPassword(isPublic ? null : password);
        link.setAllowComment(allowComment);
        link.setAllowAnonymousComment(allowAnonymous);
        link.setEnabled(true);
        link.setStartAt(startAt);
        link.setEndAt(endAt);
        link.setTotalLikes(0L);
        link.setTotalDislikes(0L);
        int linkInserted = shareLinkMapper.insert(link);
        if (linkInserted != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_INSERT_FAILED,
                    "分享链接写入失败，已回滚");
        }
        stateCache.evict(link.getShareUuid());
        return ApplicationCollectionVO.of(collection, link.getId(), link.getShareUuid(),
                applicationIds.size());
    }

    @Override
    public List<ApplicationCollectionVO> list() {
        List<ApplicationCollection> collections = collectionMapper.selectList(
                Wrappers.<ApplicationCollection>lambdaQuery()
                        .orderByDesc(ApplicationCollection::getCreatedAt));
        List<ApplicationCollectionVO> result = new ArrayList<>();
        for (ApplicationCollection collection : collections) {
            result.add(toVO(collection));
        }
        return result;
    }

    @Override
    public ApplicationCollectionVO get(String id) {
        return toVO(requireCollection(id));
    }

    @Override
    @Transactional
    public ApplicationCollectionVO update(String id, ApplicationCollectionUpdateDTO request) {
        // 修改请求使用一次性 UUID：命中已有记录说明是重复提交，直接拒绝。
        String requestId = request.getRequestId() == null ? "" : request.getRequestId().trim();
        if (requestId.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.REQUEST_ID_REQUIRED, "缺少唯一请求标识");
        }
        Long duplicate = collectionMapper.selectCount(
                new QueryWrapper<ApplicationCollection>().eq("request_id", requestId));
        if (duplicate != null && duplicate > 0) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "请勿重复提交，请重新打开编辑窗口");
        }

        ApplicationCollection collection = requireCollection(id);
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

        // 关联分享链接已开启时禁止修改投递集；需先在分享管理页关闭链接。
        ShareLink link = shareLinkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getCollectionId, collection.getId()));
        if (link == null) {
            throw BusinessException.notFound(ErrorCodes.SHARE_LINK_NOT_FOUND, "投递集分享链接不存在");
        }
        if (Boolean.TRUE.equals(link.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED,
                    "分享链接已开启，请先关闭后再修改或删除");
        }

        collection.setRequestId(requestId);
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
            updated = collectionMapper.updateById(collection);
        } catch (DuplicateKeyException exception) {
            throw BusinessException.conflict(ErrorCodes.DUPLICATE_REQUEST,
                    "请勿重复提交，请重新打开编辑窗口");
        }
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_UPDATE_FAILED,
                    "投递集修改失败，已回滚");
        }

        // 同步分享链接：有效地址继续沿用，只更新访问规则与有效期。
        link.setStartAt(startAt);
        link.setEndAt(endAt);
        link.setIsPublic(isPublic);
        link.setPassword(isPublic ? null : password);
        link.setAllowComment(allowComment);
        link.setAllowAnonymousComment(allowAnonymous);
        link.setUpdatedAt(LocalDateTime.now());
        int linkUpdated = shareLinkMapper.updateById(link);
        if (linkUpdated != 1) {
            throw BusinessException.internal(ErrorCodes.SHARE_LINK_UPDATE_FAILED,
                    "分享链接修改失败，已回滚");
        }
        stateCache.evict(link.getShareUuid());
        return ApplicationCollectionVO.of(collection, link.getId(), link.getShareUuid(),
                countItems(collection.getId()));
    }

    @Override
    public PageResult<ApplicationCollectionItemVO> items(String id, String search, String category,
                                                         int page, int pageSize) {
        ApplicationCollection collection = requireCollection(id);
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
    public int addItems(String id, ApplicationCollectionItemAddDTO request) {
        List<String> applicationIds = normalizeIds(request.getApplicationIds());
        if (applicationIds.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择 1 条投递记录");
        }
        int inserted = 0;
        for (String applicationId : applicationIds) {
            // ① 投递记录必须真实存在。
            ApplicationRecord record = applicationMapper.selectById(applicationId);
            if (record == null) {
                throw BusinessException.notFound(ErrorCodes.APPLICATION_NOT_FOUND,
                        "投递记录不存在：" + applicationId);
            }
            // ② 投递集必须存在且属于当前租户。
            ApplicationCollection collection = collectionMapper.selectById(id);
            if (collection == null) {
                throw BusinessException.notFound(ErrorCodes.COLLECTION_NOT_FOUND, "投递集不存在");
            }
            // ③ 该投递不能已经在该投递集中。
            Long existing = itemMapper.selectCount(Wrappers.<ApplicationCollectionItem>lambdaQuery()
                    .eq(ApplicationCollectionItem::getCollectionId, collection.getId())
                    .eq(ApplicationCollectionItem::getApplicationId, applicationId));
            if (existing != null && existing > 0) {
                throw BusinessException.conflict(ErrorCodes.APPLICATION_ALREADY_IN_COLLECTION,
                        "该投递已在投递集中：" + record.getCompanyName());
            }
            ApplicationCollectionItem item = new ApplicationCollectionItem();
            item.setTenantId(TenantContext.require());
            item.setCollectionId(collection.getId());
            item.setApplicationId(applicationId);
            item.setSortOrder(nextSortOrder(collection.getId()));
            int affected;
            try {
                affected = itemMapper.insert(item);
            } catch (DuplicateKeyException exception) {
                throw BusinessException.conflict(ErrorCodes.APPLICATION_ALREADY_IN_COLLECTION,
                        "该投递已在投递集中：" + record.getCompanyName());
            }
            if (affected != 1) {
                throw BusinessException.internal(ErrorCodes.COLLECTION_ITEM_INSERT_FAILED,
                        "新增投递失败，已回滚");
            }
            inserted++;
        }
        return inserted;
    }

    @Override
    @Transactional
    public void removeItem(String id, String itemId) {
        // ① 投递集必须存在。
        ApplicationCollection collection = requireCollection(id);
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
        // ④ 公开链接已开启时禁止删除，避免公开页内容与投递集不一致。
        ShareLink link = shareLinkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getCollectionId, collection.getId()));
        if (link != null && Boolean.TRUE.equals(link.getEnabled())) {
            throw BusinessException.badRequest(ErrorCodes.LINK_NOT_CLOSED,
                    "公开链接已开启，请先关闭后再删除投递");
        }
        int deleted = itemMapper.deleteById(item.getId());
        if (deleted != 1) {
            throw BusinessException.internal(ErrorCodes.COLLECTION_ITEM_DELETE_FAILED,
                    "删除投递失败，已回滚");
        }
    }

    private ApplicationCollectionVO toVO(ApplicationCollection collection) {
        ShareLink link = shareLinkMapper.selectOne(Wrappers.<ShareLink>lambdaQuery()
                .eq(ShareLink::getTenantId, TenantContext.require())
                .eq(ShareLink::getCollectionId, collection.getId()));
        return ApplicationCollectionVO.of(collection,
                link == null ? null : link.getId(),
                link == null ? null : link.getShareUuid(),
                countItems(collection.getId()));
    }

    private ApplicationCollection requireCollection(String id) {
        if (id == null || id.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "投递集编号不正确");
        }
        ApplicationCollection collection = collectionMapper.selectById(id);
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
