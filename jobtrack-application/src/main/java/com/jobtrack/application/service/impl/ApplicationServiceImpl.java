package com.jobtrack.application.service.impl;

import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.service.ApplicationEventSyncResult;
import com.jobtrack.application.service.ApplicationService;
import com.jobtrack.application.service.TrashService;
import com.jobtrack.application.service.ApplicationHistoryService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.application.pojo.vo.ApplicationChangeVO;
import com.jobtrack.application.pojo.vo.ApplicationSuggestVO;
import com.jobtrack.application.pojo.vo.DuplicateGroupVO;
import com.jobtrack.application.pojo.dto.ApplicationDTO;
import com.jobtrack.application.pojo.dto.ApplicationUpdateDTO;
import com.jobtrack.application.pojo.vo.HistoryVO;
import com.jobtrack.application.pojo.vo.YearListVO;
import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationCollectionItem;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.mapper.ApplicationChangeMapper;
import com.jobtrack.application.mapper.ApplicationCollectionItemMapper;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.PendingEventMapper;
import com.jobtrack.application.mapper.ShareLinkMapper;
import com.jobtrack.application.pojo.po.ShareLink;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.FlexibleTimes;
import com.jobtrack.system.config.DatabaseDialect;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ApplicationServiceImpl implements ApplicationService {

    private final ApplicationRecordMapper applicationMapper;
    private final ApplicationChangeMapper changeMapper;
    private final PendingEventMapper pendingEventMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final ApplicationCollectionItemMapper collectionItemMapper;
    private final ApplicationHistoryService historyService;
    private final TrashService trashService;
    private final RequestRecordGuard requestGuard;
    private final CacheManager cacheManager;
    private final DatabaseDialect databaseDialect;

    /**
     * 投递列表走缓存，但只缓存数据库字段；statusDays 等时间相对值在读取时另行计算。
     *
     * <p>如果把停留天数一起写入缓存，没有写操作时天数会一直停在缓存时的值，
     * 默认 24 小时 TTL 会造成最长一天的数据滞后。因此这里手动管理缓存，
     * 每次读取都从缓存取出原始记录并复制一份后再补算天数。</p>
     */
    public PageResult<ApplicationRecord> list(String search, String category, String status,
                                              String channel, String priority, Integer year,
                                              String from, String to, int page, int pageSize) {
        int currentPage = Math.max(page, 1);
        int currentSize = Math.min(Math.max(pageSize, 1), 100);
        Integer normalizedYear = normalizeYear(year);
        String key = cacheKey(search, category, status, channel, priority, normalizedYear,
                from, to, currentPage, currentSize);
        Cache cache = cacheManager.getCache(CacheNames.APPLICATIONS);
        PageResult<ApplicationRecord> cached = null;
        if (cache != null) {
            try {
                @SuppressWarnings("unchecked")
                PageResult<ApplicationRecord> value = cache.get(key, PageResult.class);
                cached = value;
            } catch (RuntimeException ignored) {
                // 缓存损坏时回退数据库，避免影响列表查询。
            }
        }
        if (cached == null) {
            cached = queryPage(search, category, status, channel, priority, normalizedYear,
                    from, to, currentPage, currentSize);
            if (cache != null) {
                try {
                    cache.put(key, cached);
                } catch (RuntimeException ignored) {
                    // 缓存写入失败不影响本次查询。
                }
            }
        }
        // 复制后再补算派生字段，保证缓存中的原始记录不被修改。
        List<ApplicationRecord> items = cached.getItems() == null
                ? List.of() : cached.getItems().stream().map(this::copyRecord).toList();
        historyService.attachStatusDays(items);
        return PageResult.of(items, cached.getTotal(), cached.getPage(), cached.getPageSize());
    }

    private ApplicationRecord copyRecord(ApplicationRecord source) {
        ApplicationRecord copy = new ApplicationRecord();
        BeanUtils.copyProperties(source, copy);
        return copy;
    }

    /** 手动清理列表缓存，避免自定义缓存与 @CacheEvict 在代理差异下失效。 */
    private void evictListCache() {
        Cache cache = cacheManager.getCache(CacheNames.APPLICATIONS);
        if (cache != null) {
            cache.clear();
        }
    }

    private String cacheKey(String search, String category, String status, String channel,
                            String priority, Integer year, String from, String to,
                            int page, int pageSize) {
        return String.join("\u0001",
                "v4",
                search == null ? "" : search,
                category == null ? "" : category,
                status == null ? "" : status,
                channel == null ? "" : channel,
                priority == null ? "" : priority,
                year == null ? "" : String.valueOf(year),
                from == null ? "" : from,
                to == null ? "" : to,
                String.valueOf(page),
                String.valueOf(pageSize));
    }

    /**
     * 年度选项同样走缓存，页面打开时只查一次数据库。
     */
    @Cacheable(cacheNames = CacheNames.APPLICATION_YEARS)
    public YearListVO years() {
        QueryWrapper<ApplicationRecord> query = new QueryWrapper<>();
        query.select("DISTINCT apply_year").isNotNull("apply_year").orderByDesc("apply_year");
        List<Object> values = applicationMapper.selectObjs(query);
        List<Integer> years = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof Number number) {
                years.add(number.intValue());
            } else if (value != null) {
                years.add(Integer.parseInt(String.valueOf(value)));
            }
        }
        return new YearListVO(years);
    }

    private PageResult<ApplicationRecord> queryPage(String search, String category, String status,
                                                    String channel, String priority, Integer year,
                                                    String from, String to, int page, int pageSize) {
        QueryWrapper<ApplicationRecord> query = new QueryWrapper<>();
        String normalizedCategory = normalizeFilter(category);
        String normalizedStatus = normalizeFilter(status);
        if (!normalizedCategory.isEmpty()) {
            requireCategory(normalizedCategory);
            query.eq("category", normalizedCategory);
        }
        if (!normalizedStatus.isEmpty()) {
            requireStatus(normalizedStatus);
            query.eq("status", normalizedStatus);
        }
        if (channel != null && !channel.isBlank()) {
            query.eq("channel", channel.trim());
        }
        if (priority != null && !priority.isBlank()) {
            query.eq("priority", priority.trim());
        }
        if (year != null) {
            query.eq("apply_year", year);
        }
        if (search != null && !search.isBlank()) {
            // 备注全文搜索：覆盖公司、岗位、链接、备注，以及城市、渠道、
            // 薪资与联系人，一次关键字即可命中所有文本字段。
            // MySQL 使用 ngram 全文索引实现中文分词查询，其余情况退化为子串匹配。
            String keyword = search.trim();
            if (databaseDialect.useFullText(keyword)) {
                query.apply("MATCH(company_name, link, job_title, notes, city, channel, salary, "
                        + "contact_name, contact_info) AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword);
            } else {
                String like = "%" + keyword.toLowerCase() + "%";
                query.and(wrapper -> wrapper
                        .apply("LOWER(company_name) LIKE {0}", like)
                        .or().apply("LOWER(link) LIKE {0}", like)
                        .or().apply("LOWER(job_title) LIKE {0}", like)
                        .or().apply("LOWER(notes) LIKE {0}", like)
                        .or().apply("LOWER(city) LIKE {0}", like)
                        .or().apply("LOWER(channel) LIKE {0}", like)
                        .or().apply("LOWER(salary) LIKE {0}", like)
                        .or().apply("LOWER(contact_name) LIKE {0}", like)
                        .or().apply("LOWER(contact_info) LIKE {0}", like));
            }
        }
        LocalDateTime fromTime = parseOptional(from);
        LocalDateTime toTime = parseOptional(to);
        if (fromTime != null && toTime != null && toTime.isBefore(fromTime)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "结束时间必须晚于开始时间");
        }
        if (fromTime != null) {
            query.ge("applied_at", fromTime);
        }
        if (toTime != null) {
            query.le("applied_at", toTime);
        }
        query.orderByDesc("pinned").orderByDesc("applied_at").orderByDesc("id");

        Page<ApplicationRecord> result = applicationMapper.selectPage(new Page<>(page, pageSize), query);
        return PageResult.of(result.getRecords(), result.getTotal(), page, pageSize);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.APPLICATION_YEARS,
            CacheNames.STATS, CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public ApplicationRecord create(ApplicationDTO request, String requestId) {
        String normalizedRequestId = requestGuard.normalizeOptional(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        ApplicationRecord record = new ApplicationRecord();
        String category = normalizeFilter(request.getCategory());
        requireCategory(category);
        record.setCategory(category);
        record.setCompanyName(requireCompany(request.getCompanyName()));
        record.setLink(requireLink(request.getLink()));
        record.setPosition(trimToNull(request.getPosition()));
        String status = normalizeFilter(request.getStatus());
        requireStatus(status);
        record.setStatus(status);
        record.setChannel(trimToNull(request.getChannel()));
        record.setCity(trimToNull(request.getCity()));
        record.setSalary(trimToNull(request.getSalary()));
        record.setContact(trimToNull(request.getContact()));
        record.setContactInfo(trimToNull(request.getContactInfo()));
        record.setWorkMode(trimToNull(request.getWorkMode()));
        record.setPriority(trimToNull(request.getPriority()));
        record.setInterviewRound(request.getInterviewRound());
        record.setNextActionAt(parseOptionalDateTime(request.getNextActionAt(), ErrorCodes.INVALID_NEXT_ACTION));
        record.setNotes(trimToNull(request.getNotes()));
        record.setPinned(Boolean.TRUE.equals(request.getPinned()));
        LocalDateTime appliedAt = parseOptionalDateTime(request.getAppliedAt(), ErrorCodes.INVALID_APPLIED_AT);
        if (appliedAt == null) {
            appliedAt = LocalDateTime.now();
        }
        record.setAppliedAt(appliedAt);
        Integer requestedYear = normalizeYear(request.getYear());
        if (requestedYear == null) {
            throw BusinessException.badRequest(ErrorCodes.YEAR_REQUIRED, "请选择年度");
        }
        record.setApplyYear(requestedYear);
        applicationMapper.insert(record);

        // 时间线始终从“待定”开始，再记录真实状态。
        historyService.recordStatusChange(record.getId(), DomainConstants.STATUS_PENDING, record.getAppliedAt());
        historyService.recordStatusChange(record.getId(), record.getStatus(), record.getAppliedAt());
        historyService.attachStatusDays(List.of(record));
        evictListCache();
        requestGuard.record(normalizedRequestId, "application", record.getId(), "application.create");
        return record;
    }

    public ApplicationRecord get(String id) {
        Cache cache = cacheManager.getCache(CacheNames.APPLICATIONS);
        String key = "detail:v1:" + id;
        ApplicationRecord cached = null;
        if (cache != null) {
            try {
                cached = cache.get(key, ApplicationRecord.class);
            } catch (RuntimeException ignored) {
                // 缓存损坏时回退数据库。
            }
        }
        if (cached == null) {
            ApplicationRecord record = applicationMapper.selectById(id);
            if (record == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
            }
            if (cache != null) {
                try {
                    cache.put(key, copyRecord(record));
                } catch (RuntimeException ignored) {
                    // 缓存写入失败不影响本次查询。
                }
            }
            cached = record;
        }
        // 复制后再补算派生天数，保证缓存中的原始记录不被修改。
        ApplicationRecord result = copyRecord(cached);
        historyService.attachStatusDays(java.util.List.of(result));
        return result;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.APPLICATION_YEARS,
            CacheNames.STATS, CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public ApplicationRecord update(String id, ApplicationUpdateDTO request, String requestId) {
        String normalizedRequestId = requestGuard.normalizeOptional(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        // 修改前先确认记录存在，不存在时返回 404，避免把业务校验错误当成服务异常。
        ApplicationRecord record = applicationMapper.selectById(id);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        String previousStatus = record.getStatus();

        // PUT 为整体更新：选填字段为空表示清空，因此无条件覆盖，
        // 配合实体的 updateStrategy = ALWAYS 才能把 NULL 真正写回数据库。
        String category = normalizeFilter(request.getCategory());
        requireCategory(category);
        record.setCategory(category);
        record.setCompanyName(requireCompany(request.getCompanyName()));
        record.setLink(requireLink(request.getLink()));
        record.setPosition(trimToNull(request.getPosition()));
        String status = normalizeFilter(request.getStatus());
        requireStatus(status);
        record.setStatus(status);
        record.setChannel(trimToNull(request.getChannel()));
        record.setCity(trimToNull(request.getCity()));
        record.setSalary(trimToNull(request.getSalary()));
        record.setContact(trimToNull(request.getContact()));
        record.setContactInfo(trimToNull(request.getContactInfo()));
        record.setWorkMode(trimToNull(request.getWorkMode()));
        record.setPriority(trimToNull(request.getPriority()));
        record.setInterviewRound(request.getInterviewRound());
        record.setNextActionAt(parseOptionalDateTime(request.getNextActionAt(), ErrorCodes.INVALID_NEXT_ACTION));
        record.setNotes(trimToNull(request.getNotes()));
        // pinned 为可选字段：未提供时保持原值，避免旧客户端编辑时静默取消置顶。
        if (request.getPinned() != null) {
            record.setPinned(request.getPinned());
        }
        Integer requestedYear = normalizeYear(request.getYear());
        if (requestedYear == null) {
            throw BusinessException.badRequest(ErrorCodes.YEAR_REQUIRED, "请选择年度");
        }
        record.setApplyYear(requestedYear);

        applicationMapper.updateById(record);
        if (!record.getStatus().equals(previousStatus)) {
            historyService.updateStatusChange(record.getId(), previousStatus, record.getStatus(),
                    LocalDateTime.now());
        }
        ApplicationRecord reloaded = applicationMapper.selectById(id);
        if (reloaded == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        historyService.attachStatusDays(List.of(reloaded));
        evictListCache();
        requestGuard.record(normalizedRequestId, "application", record.getId(), "application.update");
        return reloaded;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.APPLICATION_YEARS,
            CacheNames.STATS, CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.TRASH, CacheNames.DASHBOARD, CacheNames.CALENDAR,
            CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public void delete(String id, String requestId) {
        String normalizedRequestId = requestGuard.normalizeOptional(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        // 删除前确认记录存在，不存在（或属于其他租户）时返回 404。
        ApplicationRecord record = applicationMapper.selectById(id);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        // 删除条件：没有与该投递序号关联的待处理事项、分享链接方可删除。
        requireNoReferences(List.of(record.getId()));
        trashService.moveToTrash(record);
        evictListCache();
        requestGuard.record(normalizedRequestId, "application", id, "application.delete");
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.APPLICATION_YEARS,
            CacheNames.STATS, CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.TRASH, CacheNames.DASHBOARD, CacheNames.CALENDAR,
            CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public int batchDelete(List<String> ids) {
        List<String> unique = uniqueIds(ids);
        if (unique.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择一条记录");
        }
        if (unique.size() > 2000) {
            throw BusinessException.badRequest(ErrorCodes.TOO_MANY_IDS, "一次最多删除 2000 条记录");
        }
        List<ApplicationRecord> records = applicationMapper.selectByIds(unique);
        int deleted = 0;
        for (ApplicationRecord record : records) {
            // 删除条件：没有与该投递序号关联的待处理事项、分享链接方可删除。
            requireNoReferences(List.of(record.getId()));
            trashService.moveToTrash(record);
            deleted++;
        }
        evictListCache();
        return deleted;
    }

    /**
     * 删除前置条件：与投递序号关联的待处理事项、分享链接必须先清理，
     * 否则删除后它们会指向不存在的投递记录。
     *
     * <p>share_link 不参与租户拦截器，这里显式按 tenant_id 过滤。</p>
     */
    private void requireNoReferences(List<String> ids) {
        Long pendingCount = pendingEventMapper.selectCount(Wrappers.<PendingEvent>lambdaQuery()
                .in(PendingEvent::getApplicationId, ids));
        if (pendingCount != null && pendingCount > 0) {
            throw BusinessException.badRequest(ErrorCodes.APPLICATION_HAS_PENDING_EVENTS,
                    "存在与该投递关联的待处理事项，请先处理后再删除");
        }
        Long linkCount = shareLinkMapper.selectCount(Wrappers.<ShareLink>lambdaQuery()
                .in(ShareLink::getApplicationId, ids)
                .eq(ShareLink::getTenantId, TenantContext.require()));
        if (linkCount != null && linkCount > 0) {
            throw BusinessException.badRequest(ErrorCodes.APPLICATION_HAS_SHARE_LINKS,
                    "存在与该投递关联的分享链接，请先删除分享链接后再删除");
        }
        Long collectionCount = collectionItemMapper.selectCount(
                Wrappers.<ApplicationCollectionItem>lambdaQuery()
                        .in(ApplicationCollectionItem::getApplicationId, ids));
        if (collectionCount != null && collectionCount > 0) {
            throw BusinessException.badRequest(ErrorCodes.APPLICATION_IN_COLLECTION,
                    "该投递仍存在于投递集中，请先从投递集移除后再删除");
        }
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public int batchStatus(List<String> ids, String status) {
        List<String> unique = uniqueIds(ids);
        if (unique.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择一条记录");
        }
        String normalized = statusOrDefault(status, "");
        List<ApplicationRecord> records = applicationMapper.selectByIds(unique);
        int updated = 0;
        for (ApplicationRecord record : records) {
            if (normalized.equals(record.getStatus())) {
                continue;
            }
            String previous = record.getStatus();
            record.setStatus(normalized);
            applicationMapper.updateById(record);
            historyService.updateStatusChange(record.getId(), previous, normalized, LocalDateTime.now());
            updated++;
        }
        evictListCache();
        return updated;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public int batchCategory(List<String> ids, String category) {
        List<String> unique = uniqueIds(ids);
        if (unique.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择一条记录");
        }
        String normalized = categoryOrDefault(category, "");
        int updated = applicationMapper.update(null, Wrappers.<ApplicationRecord>lambdaUpdate()
                .in(ApplicationRecord::getId, unique)
                .set(ApplicationRecord::getCategory, normalized)
                .set(ApplicationRecord::getUpdatedAt, LocalDateTime.now()));
        evictListCache();
        return updated;
    }

    /**
     * 同公司同岗位重复投递检测。
     *
     * <p>分组键为「企业名称小写 + 岗位小写（可空）」，岗位为空的记录只与
     * 其他同企业且岗位为空的记录合并成组。结果按组内条数降序、企业名称升序，
     * 供台账顶部提示用户合并或清理重复投递。</p>
     */
    @Cacheable(cacheNames = CacheNames.APPLICATIONS)
    public List<DuplicateGroupVO> duplicates() {
        QueryWrapper<ApplicationRecord> query = new QueryWrapper<>();
        query.select("id", "company_name", "job_title", "status", "category", "apply_year", "applied_at")
                .orderByAsc("applied_at");
        List<ApplicationRecord> records = applicationMapper.selectList(query);

        Map<String, List<ApplicationRecord>> groups = new LinkedHashMap<>();
        for (ApplicationRecord record : records) {
            String company = record.getCompanyName() == null ? "" : record.getCompanyName().trim();
            String position = record.getPosition() == null ? "" : record.getPosition().trim();
            String key = company.toLowerCase() + "\u0002" + position.toLowerCase();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(record);
        }

        List<DuplicateGroupVO> result = new ArrayList<>();
        for (List<ApplicationRecord> group : groups.values()) {
            if (group.size() <= 1) {
                continue;
            }
            ApplicationRecord first = group.get(0);
            DuplicateGroupVO vo = new DuplicateGroupVO();
            vo.setCompanyName(first.getCompanyName());
            vo.setPosition(first.getPosition());
            List<DuplicateGroupVO.DuplicateItem> items = new ArrayList<>();
            for (ApplicationRecord record : group) {
                DuplicateGroupVO.DuplicateItem item = new DuplicateGroupVO.DuplicateItem();
                item.setId(record.getId());
                item.setCompanyName(record.getCompanyName());
                item.setPosition(record.getPosition());
                item.setStatus(record.getStatus());
                item.setCategory(record.getCategory());
                item.setYear(record.getApplyYear());
                item.setAppliedAt(record.getAppliedAt());
                items.add(item);
            }
            vo.setItems(items);
            result.add(vo);
        }
        result.sort(Comparator
                .comparingInt((DuplicateGroupVO vo) -> vo.getItems().size()).reversed()
                .thenComparing(DuplicateGroupVO::getCompanyName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    @Cacheable(cacheNames = CacheNames.APPLICATIONS)
    public List<String> companySuggestions(String search) {
        QueryWrapper<ApplicationRecord> query = new QueryWrapper<>();
        query.select("DISTINCT company_name");
        if (search != null && !search.isBlank()) {
            String keyword = search.trim();
            if (databaseDialect.useFullText(keyword)) {
                query.apply("MATCH(company_name) AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword);
            } else {
                query.apply("LOWER(company_name) LIKE {0}", "%" + keyword.toLowerCase() + "%");
            }
        }
        query.orderByAsc("company_name").last("LIMIT 20");
        List<Object> values = applicationMapper.selectObjs(query);
        List<String> names = new ArrayList<>();
        for (Object value : values) {
            if (value != null) {
                names.add(String.valueOf(value));
            }
        }
        return names;
    }

    /** 公司搜索联想：匹配企业名称，按年度降序分页返回下拉展示所需字段（只读事务）。 */
    @Cacheable(cacheNames = CacheNames.APPLICATIONS)
    @Transactional(readOnly = true)
    public PageResult<ApplicationSuggestVO> suggest(String search, int page, int pageSize) {
        int currentPage = Math.max(page, 1);
        int currentSize = Math.min(Math.max(pageSize, 1), 50);
        QueryWrapper<ApplicationRecord> query = new QueryWrapper<>();
        query.select("id", "company_name", "category", "apply_year", "status", "link");
        if (search != null && !search.isBlank()) {
            String keyword = search.trim();
            if (databaseDialect.useFullText(keyword)) {
                query.apply("MATCH(company_name) AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword);
            } else {
                query.apply("LOWER(company_name) LIKE {0}", "%" + keyword.toLowerCase() + "%");
            }
        }
        query.orderByDesc("apply_year").orderByDesc("applied_at").orderByDesc("id");
        Page<ApplicationRecord> result = applicationMapper.selectPage(
                new Page<>(currentPage, currentSize), query);
        List<ApplicationSuggestVO> items = new ArrayList<>();
        for (ApplicationRecord record : result.getRecords()) {
            items.add(ApplicationSuggestVO.of(record));
        }
        return PageResult.of(items, result.getTotal(), currentPage, currentSize);
    }

    /**
     * 待处理事项关联投递时同步状态（新增事项场景）：
     * 事项状态优先级高于投递表当前状态时提升状态；低于或相同时不改动投递状态。
     * 笔试 / 面试无论是否提升状态，都为本次事项新建一条独立的时间线记录
     * （支持同一投递多轮笔试 / 面试），并返回该记录编号供事项回写。
     * 传播级别 REQUIRED：被事项新增调用时与外层共用同一事务，
     * 任意一步失败整体回滚。
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public boolean syncEventStatus(String applicationId, String status) {
        return syncEventStatusWithResult(applicationId, status).synced();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public ApplicationEventSyncResult syncEventStatusWithResult(String applicationId, String status) {
        ApplicationRecord record = applicationMapper.selectById(applicationId);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "关联的投递记录不存在");
        }
        int currentRank = ApplicationHistoryServiceImpl.timelineStatusRank(record.getStatus());
        int targetRank = ApplicationHistoryServiceImpl.timelineStatusRank(status);
        boolean synced = false;
        if (targetRank > currentRank) {
            record.setStatus(status);
            applicationMapper.updateById(record);
            synced = true;
        }
        LocalDateTime now = LocalDateTime.now();
        String changeId;
        if (ApplicationHistoryServiceImpl.isRepeatableStatus(status)) {
            // 每一轮笔试 / 面试都对应独立的时间线节点，即使投递已处于更高阶段也保留本轮记录。
            changeId = createEventChange(applicationId, status, now).getId();
        } else {
            changeId = ensureEventChangeForStatus(applicationId, status, now);
        }
        evictListCache();
        return new ApplicationEventSyncResult(synced, changeId);
    }

    /**
     * 待处理事项关联投递时同步状态（修改事项场景）：事项状态优先级高于
     * 投递当前状态时直接提升并记录；低于时仅当本次修改确实把事项类型调低、
     * 投递状态仍停留在原事项阶段且没有其他事项关联时才回退。
     * 对应投递记录（application_changes 行）原地修改类型与时间，保留编号；
     * 笔试 / 面试支持多轮，同一状态允许多条记录，不再因状态相同而删除本轮记录。
     * 传播级别 REQUIRED：被事项修改调用时与外层共用同一事务，失败整体回滚。
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public boolean syncEventStatusOnUpdate(String applicationId, String status) {
        return syncEventStatusOnUpdate(applicationId, status, null);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public boolean syncEventStatusOnUpdate(String applicationId, String status,
                                           String previousEventType) {
        return syncEventStatusOnUpdateWithResult(applicationId, status, previousEventType, null)
                .synced();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public ApplicationEventSyncResult syncEventStatusOnUpdateWithResult(
            String applicationId, String status, String previousEventType,
            String existingChangeId) {
        ApplicationRecord record = applicationMapper.selectById(applicationId);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "关联的投递记录不存在");
        }
        boolean typeChanged = previousEventType != null && !previousEventType.equals(status);
        LocalDateTime now = LocalDateTime.now();
        String ownedChangeId = null;
        ApplicationChange linked = findChangeById(existingChangeId);
        if (linked != null && !applicationId.equals(linked.getApplicationId())) {
            linked = null;
        }
        if (linked != null) {
            if (status.equals(linked.getStatus())) {
                ownedChangeId = isEventOwned(linked) ? linked.getId() : null;
            } else if (typeChanged) {
                if (isEventOwned(linked)) {
                    // 原地修改对应投递记录的状态，保留记录编号；同状态多轮互不影响。
                    linked.setStatus(status);
                    linked.setChangedAt(now);
                    changeMapper.updateById(linked);
                    ownedChangeId = linked.getId();
                }
            } else {
                ownedChangeId = isEventOwned(linked) ? linked.getId() : null;
            }
        }
        if (ownedChangeId == null
                && ApplicationHistoryServiceImpl.isRepeatableStatus(status)) {
            // 旧数据或类型切换后没有关联记录的笔试 / 面试事项：补建独立的时间线节点。
            ownedChangeId = createEventChange(applicationId, status, now).getId();
        }
        if (typeChanged) {
            // 当前事务里 pending_events 已更新为新类型，清理不再被剩余事项支撑的旧 event 记录。
            Set<String> supportedStatuses = pendingEventMapper.selectList(
                            Wrappers.<PendingEvent>lambdaQuery()
                                    .eq(PendingEvent::getApplicationId, applicationId))
                    .stream()
                    .map(PendingEvent::getEventType)
                    .collect(java.util.stream.Collectors.toSet());
            for (ApplicationChange change : historyService.loadChanges(applicationId)) {
                boolean eventSourced = ApplicationHistoryServiceImpl.SOURCE_EVENT.equals(change.getSource());
                if (!eventSourced || supportedStatuses.contains(change.getStatus())) {
                    continue;
                }
                Long referenced = pendingEventMapper.selectCount(new QueryWrapper<PendingEvent>()
                        .eq("application_change_id", change.getId()));
                if (referenced == null || referenced == 0) {
                    changeMapper.deleteById(change.getId());
                }
            }
        }
        int previousRank = previousEventType == null
                ? -1 : ApplicationHistoryServiceImpl.timelineStatusRank(previousEventType);
        int currentRank = ApplicationHistoryServiceImpl.timelineStatusRank(record.getStatus());
        int targetRank = ApplicationHistoryServiceImpl.timelineStatusRank(status);
        boolean levelRaised = previousEventType != null && targetRank > previousRank;
        boolean levelLowered = previousEventType != null && targetRank < previousRank;
        boolean synced = false;
        boolean canApply = false;
        if (levelRaised) {
            // 修改后的事项级别高于原事项级别：投递状态低于新级别时更新为对应状态；
            // 投递已处于更高阶段时保持不回退。
            canApply = targetRank > currentRank;
        } else if (levelLowered) {
            // 事项级别调低：仅当投递状态仍停留在原事项阶段（未被人工推进到更高阶段），
            // 且该投递只关联本事项时才回退到新事项对应的状态。
            if (typeChanged && targetRank < currentRank && currentRank <= previousRank) {
                // 当前事务里事项的关联列已更新完成，条数包含本事项。
                Long linkedCount = pendingEventMapper.selectCount(new QueryWrapper<PendingEvent>()
                        .eq("application_id", applicationId));
                canApply = linkedCount != null && linkedCount == 1;
            }
        } else {
            // 类型未变化或首次关联投递：允许把低于事项状态的投递补齐到对应状态。
            canApply = targetRank > currentRank;
        }
        if (canApply) {
            record.setStatus(status);
            applicationMapper.updateById(record);
            synced = true;
            if (ownedChangeId == null) {
                ownedChangeId = ensureEventChangeForStatus(applicationId, status, now);
            }
            evictListCache();
        } else if (typeChanged || ownedChangeId != null) {
            evictListCache();
        }
        return new ApplicationEventSyncResult(synced, ownedChangeId);
    }

    private ApplicationChange findChangeById(String changeId) {
        if (changeId == null || changeId.isBlank()) {
            return null;
        }
        return changeMapper.selectById(changeId);
    }

    private ApplicationChange findChangeByStatus(String applicationId, String status) {
        List<ApplicationChange> existing = changeMapper.selectList(
                Wrappers.<ApplicationChange>lambdaQuery()
                        .eq(ApplicationChange::getApplicationId, applicationId)
                        .eq(ApplicationChange::getStatus, status)
                        .orderByDesc(ApplicationChange::getChangedAt)
                        .orderByDesc(ApplicationChange::getId));
        return existing.isEmpty() ? null : existing.get(0);
    }

    private boolean isEventOwned(ApplicationChange change) {
        return change != null
                && ApplicationHistoryServiceImpl.SOURCE_EVENT.equals(change.getSource());
    }

    private ApplicationChange createEventChange(String applicationId, String status,
                                                LocalDateTime when) {
        ApplicationChange change = new ApplicationChange();
        change.setApplicationId(applicationId);
        change.setStatus(status);
        change.setSource(ApplicationHistoryServiceImpl.SOURCE_EVENT);
        change.setChangedAt(when);
        changeMapper.insert(change);
        return change;
    }

    /** 确保目标状态存在一条记录；不存在则创建 event 来源记录，已存在 manual 记录时不占用。 */
    private String ensureEventChangeForStatus(String applicationId, String status,
                                              LocalDateTime when) {
        ApplicationChange existing = findChangeByStatus(applicationId, status);
        if (existing != null) {
            if (isEventOwned(existing)) {
                existing.setChangedAt(when);
                changeMapper.updateById(existing);
                return existing.getId();
            }
            return null;
        }
        return createEventChange(applicationId, status, when).getId();
    }

    /**
     * 事项删除后的状态回退（数据模型见 ApplicationChange.source）：
     * <ol>
     *   <li>按 applicationChangeId 删除对应的投递记录（application_changes 行）；</li>
     *   <li>清理已不被任何剩余事项支撑的 event 来源状态记录
     *       （用户手动补全的 manual 记录永不自动删除）；</li>
     *   <li>投递表状态已推进到更高阶段时保持不变；</li>
     *   <li>按「剩余关联事项的最高状态优先级」与「手动时间线记录」重新计算目标状态，
     *       而不是扫描残留历史记录，无任何事项支撑时回到基线。</li>
     * </ol>
     * 传播级别 REQUIRED：被事项删除调用时与外层共用同一事务，
     * 状态回退失败时事项删除一并回滚。
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public void detachEventStatus(String applicationId, String eventType) {
        detachEventStatus(applicationId, eventType, null);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public void detachEventStatus(String applicationId, String eventType,
                                  String applicationChangeId) {
        ApplicationRecord record = applicationMapper.selectById(applicationId);
        if (record == null) {
            return; // 投递已被删除或属于其他租户，无事可做。
        }
        int removedRank = ApplicationHistoryServiceImpl.timelineStatusRank(eventType);
        // 删除后仍关联这条投递的剩余事项：事项行已在同一事务中删除，这里查到的即剩余关联。
        List<PendingEvent> remaining = pendingEventMapper.selectList(
                Wrappers.<PendingEvent>lambdaQuery()
                        .eq(PendingEvent::getApplicationId, applicationId));
        Set<String> supportedStatuses = remaining.stream()
                .map(PendingEvent::getEventType)
                .collect(java.util.stream.Collectors.toSet());
        // 优先按事项保存的投递记录编号精确删除对应 application_changes 行。
        if (applicationChangeId != null && !applicationChangeId.isBlank()) {
            ApplicationChange linked = findChangeById(applicationChangeId);
            if (linked != null && applicationId.equals(linked.getApplicationId())) {
                Long stillReferenced = pendingEventMapper.selectCount(new QueryWrapper<PendingEvent>()
                        .eq("application_change_id", applicationChangeId));
                if (stillReferenced == null || stillReferenced == 0) {
                    // 每条笔试 / 面试事项拥有独立记录：只移除被删事项自己的节点，
                    // 同状态的其他轮次保留在时间线中。
                    changeMapper.deleteById(linked.getId());
                }
            }
        }
        // 清理不再被剩余事项支撑的 event 来源记录（同一状态可能残留早前同步的旧阶段）。
        for (ApplicationChange change : historyService.loadChanges(applicationId)) {
            boolean eventSourced = ApplicationHistoryServiceImpl.SOURCE_EVENT.equals(change.getSource());
            if (eventSourced && !supportedStatuses.contains(change.getStatus())) {
                changeMapper.deleteById(change.getId());
            }
        }
        // 当前状态已推进到更高阶段（如 offer）时保持不变。
        if (ApplicationHistoryServiceImpl.timelineStatusRank(record.getStatus()) > removedRank) {
            evictListCache();
            return;
        }
        // 目标状态 = max(剩余事项对应的状态, 手动时间线记录中不高于被删事项的状态)，基线为待定。
        String rollback = DomainConstants.STATUS_PENDING;
        int bestRank = 0;
        for (PendingEvent event : remaining) {
            int rank = ApplicationHistoryServiceImpl.timelineStatusRank(event.getEventType());
            if (rank > bestRank) {
                bestRank = rank;
                rollback = event.getEventType();
            }
        }
        for (ApplicationChange change : historyService.loadChanges(applicationId)) {
            if (ApplicationHistoryServiceImpl.SOURCE_EVENT.equals(change.getSource())) {
                continue; // 事项来源记录必须由剩余事项支撑，上面已处理。
            }
            int rank = ApplicationHistoryServiceImpl.timelineStatusRank(change.getStatus());
            if (rank <= removedRank && rank > bestRank) {
                bestRank = rank;
                rollback = change.getStatus();
            }
        }
        if (rollback.equals(record.getStatus())) {
            evictListCache();
            return;
        }
        record.setStatus(rollback);
        applicationMapper.updateById(record);
        evictListCache();
    }

    public HistoryVO history(String id) {
        Cache cache = cacheManager.getCache(CacheNames.APPLICATIONS);
        String key = "history:v1:" + id;
        HistorySnapshot snapshot = null;
        if (cache != null) {
            try {
                snapshot = cache.get(key, HistorySnapshot.class);
            } catch (RuntimeException ignored) {
                // 缓存损坏时回退数据库。
            }
        }
        if (snapshot == null) {
            ApplicationRecord record = applicationMapper.selectById(id);
            if (record == null) {
                throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
            }
            snapshot = new HistorySnapshot(record, historyService.loadChanges(id));
            if (cache != null) {
                try {
                    cache.put(key, snapshot);
                } catch (RuntimeException ignored) {
                    // 缓存写入失败不影响本次查询。
                }
            }
        }
        // 停留天数按当前时间实时计算，缓存只保存原始记录与时间线。
        return historyService.history(snapshot.getRecord(), snapshot.getChanges());
    }

    /** 投递详情与时间线的缓存快照：只保留原始数据，派生天数在读取时重算。 */
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class HistorySnapshot implements java.io.Serializable {
        private ApplicationRecord record;
        private List<ApplicationChange> changes;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.STATS,
            CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public List<ApplicationChangeVO> appendHistory(String id, String status, String changedAt) {
        ApplicationRecord record = applicationMapper.selectById(id);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        String normalized = normalizeFilter(status);
        requireStatus(normalized);
        LocalDateTime when = LocalDateTime.now();
        if (changedAt != null && !changedAt.isBlank()) {
            try {
                when = FlexibleTimes.parse(changedAt);
            } catch (IllegalArgumentException exception) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_DATE, "日期格式不正确");
            }
        }
        historyService.recordStatusChange(id, normalized, when);
        List<ApplicationChange> changes = historyService.reconcile(record, historyService.loadChanges(id));
        List<ApplicationChangeVO> views = new ArrayList<>();
        for (ApplicationChange change : changes) {
            views.add(ApplicationChangeVO.of(change));
        }
        ApplicationHistoryServiceImpl.assignRounds(changes, views);
        return views;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.APPLICATIONS, CacheNames.APPLICATION_YEARS,
            CacheNames.STATS, CacheNames.DAILY_STATS, CacheNames.FUNNEL,
            CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY, CacheNames.SHARE_LINKS}, allEntries = true)
    public HistoryVO deleteHistory(String id, String changeId) {
        ApplicationRecord record = applicationMapper.selectById(id);
        if (record == null) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "投递记录不存在");
        }
        if (changeId == null || changeId.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "时间线记录编号不正确");
        }
        ApplicationChange change = changeMapper.selectById(changeId);
        if (change == null || !id.equals(change.getApplicationId())) {
            throw BusinessException.notFound(ErrorCodes.NOT_FOUND, "时间线记录不存在");
        }
        // 以当前展示的时间线顺序判断是否删的是最后/最新一条，删除后回退到它的上一条状态。
        List<ApplicationChange> timeline = historyService.reconcile(
                record, historyService.loadChanges(id));
        int deleteIndex = -1;
        for (int index = 0; index < timeline.size(); index++) {
            if (id.equals(timeline.get(index).getApplicationId())
                    && change.getId().equals(timeline.get(index).getId())) {
                deleteIndex = index;
                break;
            }
        }
        boolean deletingLatest = deleteIndex >= 0 && deleteIndex == timeline.size() - 1;
        String previousStatus = DomainConstants.STATUS_PENDING;
        if (deletingLatest && deleteIndex > 0 && timeline.get(deleteIndex - 1).getStatus() != null) {
            previousStatus = timeline.get(deleteIndex - 1).getStatus();
        }
        int affected = changeMapper.deleteById(change.getId());
        if (affected != 1) {
            throw BusinessException.internal(ErrorCodes.DELETE_FAILED, "删除失败，请稍后重试");
        }
        // 解除待处理事项对已删除时间线记录的引用，避免悬空关联。
        pendingEventMapper.update(null, Wrappers.<PendingEvent>lambdaUpdate()
                .eq(PendingEvent::getApplicationChangeId, change.getId())
                .set(PendingEvent::getApplicationChangeId, null));
        if (deletingLatest && !previousStatus.equals(record.getStatus())) {
            record.setStatus(previousStatus);
            applicationMapper.updateById(record);
        }
        evictListCache();
        ApplicationRecord refreshed = applicationMapper.selectById(id);
        return historyService.history(refreshed == null ? record : refreshed);
    }

    private Integer normalizeYear(Integer year) {
        if (year == null) {
            return null;
        }
        if (year <= 0) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_YEAR, "年度必须为正整数");
        }
        return year;
    }

    private LocalDateTime parseOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return FlexibleTimes.parse(value);
        } catch (IllegalArgumentException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "日期格式不正确");
        }
    }

    /** 解析可选的日期时间；支持 ISO-8601（含 Z / 偏移量）、yyyy-MM-dd HH:mm:ss 与纯日期。 */
    private LocalDateTime parseOptionalDateTime(String value, String code) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return FlexibleTimes.parse(value);
        } catch (IllegalArgumentException exception) {
            throw BusinessException.badRequest(code,
                    "日期格式不正确，支持 ISO-8601、yyyy-MM-dd HH:mm:ss 或 yyyy-MM-dd");
        }
    }

    private String requireCompany(String value) {
        String company = value == null ? "" : value.trim();
        if (company.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.COMPANY_REQUIRED, "请输入公司名称");
        }
        if (company.length() > 255) {
            throw BusinessException.badRequest(ErrorCodes.COMPANY_TOO_LONG, "公司名称不能超过 255 个字符");
        }
        return company;
    }

    /**
     * 链接原样保存，不自动补全 http/https；但必填。
     */
    private String requireLink(String value) {
        String link = value == null ? "" : value.trim();
        if (link.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.LINK_REQUIRED, "请输入投递链接");
        }
        if (link.length() > 2048) {
            throw BusinessException.badRequest(ErrorCodes.LINK_TOO_LONG, "投递链接不能超过 2048 个字符");
        }
        return link;
    }

    private String categoryOrDefault(String value, String fallback) {
        String normalized = normalizeFilter(value);
        if (normalized.isEmpty() || normalized.equals(fallback)) {
            if (fallback == null || fallback.isEmpty()) {
                throw BusinessException.badRequest(ErrorCodes.CATEGORY_REQUIRED, "请选择投递类型");
            }
            return fallback;
        }
        requireCategory(normalized);
        return normalized;
    }

    private String statusOrDefault(String value, String fallback) {
        String normalized = normalizeFilter(value);
        if (normalized.isEmpty()) {
            if (fallback == null || fallback.isEmpty()) {
                throw BusinessException.badRequest(ErrorCodes.STATUS_REQUIRED, "请选择状态");
            }
            return fallback;
        }
        requireStatus(normalized);
        return normalized;
    }

    private void requireCategory(String value) {
        if (!DomainConstants.isValidCategory(value)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_CATEGORY,
                    "投递类型不存在，请选择春招、秋招、实习或社招");
        }
    }

    private void requireStatus(String value) {
        if (!DomainConstants.isValidStatus(value)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_STATUS,
                    "投递状态不存在，请选择待定、初筛、笔试、面试、Offer 或淘汰");
        }
    }

    private String normalizeFilter(String value) {
        if (value == null) {
            return "";
        }
        String normalized = DomainConstants.normalize(value);
        return "all".equals(normalized) ? "" : normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<String> uniqueIds(List<String> ids) {
        Set<String> unique = new LinkedHashSet<>();
        if (ids != null) {
            for (String id : ids) {
                if (id != null && !id.isBlank()) {
                    unique.add(id);
                }
            }
        }
        return new ArrayList<>(unique);
    }
}
