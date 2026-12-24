package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.JobFairCompanyMapper;
import com.jobtrack.application.mapper.JobFairCompanyPositionMapper;
import com.jobtrack.application.mapper.JobFairMapper;
import com.jobtrack.application.mapper.JobFairShareMapper;
import com.jobtrack.application.pojo.dto.JobFairCompanyCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairCompanyUpdateDTO;
import com.jobtrack.application.pojo.dto.JobFairCreateDTO;
import com.jobtrack.application.pojo.dto.JobFairPositionDTO;
import com.jobtrack.application.pojo.dto.JobFairUpdateDTO;
import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.JobFairCompany;
import com.jobtrack.application.pojo.po.JobFairCompanyPosition;
import com.jobtrack.application.pojo.po.JobFairShare;
import com.jobtrack.application.pojo.vo.JobFairCompanyVO;
import com.jobtrack.application.pojo.vo.JobFairVO;
import com.jobtrack.application.service.JobFairService;
import com.jobtrack.common.api.PageResult;
import com.jobtrack.common.context.TenantContext;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.system.config.DatabaseDialect;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 招聘会与意向企业实现。
 *
 * <p>所有新增、修改、删除操作都先从请求头读取 requestId，并查询统一
 * {@code request_record}：已存在成功记录说明同一请求此前已经成功执行，
 * 直接返回 409 拒绝重复执行。业务修改成功后写入请求记录，与业务写入处于同一事务，
 * 失败时一起回滚。</p>
 *
 * <p>新增招聘会：校验请求格式 → 校验必填与时间范围 → 插入并检查受影响行数是否为 1。
 * 意向企业：新增与修改还要求招聘会存在且尚未开始；修改与删除会校验企业记录
 * 存在且属于该招聘会。所有写操作都检查受影响行数，不符合预期即抛出异常并回滚。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JobFairServiceImpl implements JobFairService {

    private final JobFairMapper jobFairMapper;
    private final JobFairCompanyMapper companyMapper;
    private final JobFairCompanyPositionMapper companyPositionMapper;
    private final JobFairShareMapper shareMapper;
    private final RequestRecordGuard requestGuard;
    private final CacheManager cacheManager;
    private final DatabaseDialect databaseDialect;

    @Override
    public PageResult<JobFairVO> list(String search, String province, String city,
                                      String district, String type, int page, int pageSize) {
        int currentPage = Math.max(page, 1);
        int currentSize = Math.min(Math.max(pageSize, 1), 100);
        String keyword = trimToNull(search);
        // 省市区筛选：只传省份时筛全省，继续选择市 / 区时逐级收窄。
        String provinceFilter = trimToNull(province);
        String cityFilter = trimToNull(city);
        String districtFilter = trimToNull(district);
        String fairType = normalizeFairType(type);
        String key = cacheKey("list:v4", keyword, provinceFilter, cityFilter, districtFilter,
                fairType, currentPage, currentSize);
        Cache cache = cacheManager.getCache(CacheNames.JOB_FAIRS);
        PageResult<JobFairVO> cached = null;
        if (cache != null) {
            try {
                @SuppressWarnings("unchecked")
                PageResult<JobFairVO> value = cache.get(key, PageResult.class);
                cached = value;
            } catch (RuntimeException exception) {
                log.warn("招聘会列表缓存读取失败，回退数据库: {}", exception.getMessage());
            }
        }
        if (cached == null) {
            LambdaQueryWrapper<JobFair> query = Wrappers.lambdaQuery();
            if (keyword != null) {
                if (databaseDialect.useFullText(keyword)) {
                    query.apply("MATCH(name, province, city, district, address, remarks) "
                            + "AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword);
                } else {
                    query.and(wrapper -> wrapper
                            .like(JobFair::getName, keyword)
                            .or().like(JobFair::getProvince, keyword)
                            .or().like(JobFair::getCity, keyword)
                            .or().like(JobFair::getDistrict, keyword)
                            .or().like(JobFair::getAddress, keyword)
                            .or().like(JobFair::getRemarks, keyword));
                }
            }
            if (provinceFilter != null) {
                query.eq(JobFair::getProvince, provinceFilter);
            }
            if (cityFilter != null) {
                query.eq(JobFair::getCity, cityFilter);
            }
            if (districtFilter != null) {
                query.eq(JobFair::getDistrict, districtFilter);
            }
            if (fairType != null) {
                query.eq(JobFair::getType, fairType);
            }
            query.orderByDesc(JobFair::getCreatedAt);

            Page<JobFair> result = jobFairMapper.selectPage(
                    new Page<>(currentPage, currentSize), query);
            Map<String, JobFairShare> shares = sharesByFair(result.getRecords());
            List<JobFairVO> items = new ArrayList<>();
            for (JobFair fair : result.getRecords()) {
                JobFairVO vo = JobFairVO.of(fair, companyCountOf(fair), null);
                JobFairShare share = shares.get(fair.getId());
                vo.setPublicLinkEnabled(share != null && Boolean.TRUE.equals(share.getEnabled()));
                vo.setShareUuid(share == null ? null : share.getShareUuid());
                items.add(vo);
            }
            cached = PageResult.of(items, result.getTotal(), currentPage, currentSize);
            if (cache != null) {
                try {
                    cache.put(key, cached);
                } catch (RuntimeException exception) {
                    log.warn("招聘会列表缓存写入失败: {}", exception.getMessage());
                }
            }
        }
        // 状态按当前时间实时刷新，避免缓存命中后跨状态节点仍展示旧状态。
        if (cached.getItems() != null) {
            LocalDateTime now = LocalDateTime.now();
            for (JobFairVO item : cached.getItems()) {
                item.setStatus(JobFairVO.resolveStatus(item.getStartAt(), item.getEndAt(), now));
            }
        }
        return cached;
    }

    @Override
    public JobFairVO detail(String id) {
        Cache cache = cacheManager.getCache(CacheNames.JOB_FAIR_DETAIL);
        String key = "detail:v2:" + id;
        JobFairVO cached = null;
        if (cache != null) {
            try {
                cached = cache.get(key, JobFairVO.class);
            } catch (RuntimeException exception) {
                log.warn("招聘会详情缓存读取失败，回退数据库: {}", exception.getMessage());
            }
        }
        if (cached == null) {
            JobFair fair = requireFair(id);
            List<JobFairCompany> companies = companyMapper.selectList(
                    Wrappers.<JobFairCompany>lambdaQuery()
                            .eq(JobFairCompany::getJobFairId, fair.getId())
                            .orderByAsc(JobFairCompany::getCreatedAt)
                            .orderByAsc(JobFairCompany::getId));
            Map<String, List<JobFairCompanyPosition>> positionMap = positionsByCompany(companies);
            List<JobFairCompanyVO> companyVOs = new ArrayList<>();
            for (JobFairCompany company : companies) {
                companyVOs.add(JobFairCompanyVO.of(company,
                        positionMap.getOrDefault(company.getId(), List.of())));
            }
            JobFairVO vo = JobFairVO.of(fair, companyCountOf(fair), companyVOs);
            JobFairShare share = shareMapper.selectOne(Wrappers.<JobFairShare>lambdaQuery()
                    .eq(JobFairShare::getTenantId, TenantContext.require())
                    .eq(JobFairShare::getJobFairId, fair.getId()));
            vo.setPublicLinkEnabled(share != null && Boolean.TRUE.equals(share.getEnabled()));
            vo.setShareUuid(share == null ? null : share.getShareUuid());
            if (cache != null) {
                try {
                    cache.put(key, vo);
                } catch (RuntimeException exception) {
                    log.warn("招聘会详情缓存写入失败: {}", exception.getMessage());
                }
            }
            cached = vo;
        }
        cached.setStatus(JobFairVO.resolveStatus(cached.getStartAt(), cached.getEndAt(),
                LocalDateTime.now()));
        return cached;
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairVO create(JobFairCreateDTO request, String requestId) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);

        JobFair fair = new JobFair();
        fair.setTenantId(TenantContext.require());
        fair.setType(JobFair.TYPE_NORMAL);
        fair.setCompanyCount(0);
        applyFairFields(fair, request);

        int inserted = jobFairMapper.insert(fair);
        if (inserted != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_INSERT_FAILED,
                    "招聘会创建失败，请稍后重试");
        }
        requestGuard.record(normalizedRequestId, "job_fair", fair.getId(), "job_fair.create");
        return JobFairVO.of(fair, 0, List.of());
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairVO update(String id, JobFairUpdateDTO request, String requestId) {
        return updateInternal(id, request, requestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairVO updateAsAdmin(String id, JobFairUpdateDTO request, String requestId) {
        return updateInternal(id, request, requestId, true);
    }

    private JobFairVO updateInternal(String id, JobFairUpdateDTO request, String requestId,
                                     boolean ignorePublicLink) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        // 只有「未开始」可以修改；即将开始（开始前 1 天内）、进行中、已结束都拒绝。
        // 管理员代管时不受状态限制，便于直接修改他人内容。
        if (!ignorePublicLink) {
            String status = JobFairVO.resolveStatus(fair.getStartAt(), fair.getEndAt(),
                    LocalDateTime.now());
            if (!JobFairVO.STATUS_NOT_STARTED.equals(status)) {
                throw BusinessException.conflict(ErrorCodes.JOB_FAIR_UPDATE_FORBIDDEN,
                        "招聘会即将开始、进行中或已结束，不能修改基本信息");
            }
        }
        // 公开链接启用期间禁止修改基本信息，避免访客看到的内容在分享过程中变化。
        // 管理员代管时忽略该限制，便于处置违规内容。
        if (!ignorePublicLink && isPublicLinkEnabled(fair.getId())) {
            throw BusinessException.conflict(ErrorCodes.JOB_FAIR_PUBLIC_LINK_ENABLED,
                    "公开链接已开启，请先关闭公开链接后再修改招聘会基本信息");
        }

        applyFairFields(fair, request);
        fair.setUpdatedAt(LocalDateTime.now());

        int updated = jobFairMapper.updateById(fair);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_UPDATE_FAILED,
                    "招聘会修改失败，已回滚");
        }
        requestGuard.record(normalizedRequestId, "job_fair", fair.getId(), "job_fair.update");
        return JobFairVO.of(fair, companyCountOf(fair), null);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public void delete(String id, String requestId) {
        deleteInternal(id, requestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public void deleteAsAdmin(String id, String requestId) {
        deleteInternal(id, requestId, true);
    }

    private void deleteInternal(String id, String requestId, boolean ignorePublicLink) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        // 私人投递的链接始终启用但仅本人可见，删除时直接连同专属链接一起清理。
        if (!ignorePublicLink && !JobFair.TYPE_PRIVATE.equals(fair.getType())) {
            assertPublicLinkDisabled(fair.getId());
        }
        deleteFairData(fair);
        requestGuard.record(normalizedRequestId, "job_fair", fair.getId(), "job_fair.delete");
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public int batchDelete(List<String> ids, String requestId) {
        return batchDeleteInternal(ids, requestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public int batchDeleteAsAdmin(List<String> ids, String requestId) {
        return batchDeleteInternal(ids, requestId, true);
    }

    private int batchDeleteInternal(List<String> ids, String requestId,
                                    boolean ignorePublicLink) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        List<String> normalized = normalizeIds(ids);
        if (normalized.isEmpty()) {
            throw BusinessException.badRequest(ErrorCodes.IDS_REQUIRED, "请至少选择一场招聘会");
        }
        // 先收集实际存在的招聘会并统一检查公开链接，避免部分删除后才发现被禁止。
        List<JobFair> fairs = new ArrayList<>();
        for (String id : normalized) {
            // 批量删除跳过不存在或不属于当前工作区的记录，与投递批量删除保持一致。
            JobFair fair = jobFairMapper.selectById(id);
            if (fair != null) {
                fairs.add(fair);
            }
        }
        if (!ignorePublicLink) {
            Map<String, JobFairShare> shares = sharesByFair(fairs);
            for (JobFair fair : fairs) {
                if (JobFair.TYPE_PRIVATE.equals(fair.getType())) {
                    continue;
                }
                JobFairShare share = shares.get(fair.getId());
                if (share != null && Boolean.TRUE.equals(share.getEnabled())) {
                    throw BusinessException.conflict(ErrorCodes.JOB_FAIR_PUBLIC_LINK_ENABLED,
                            "所选招聘会中存在已开启的公开链接，请先关闭链接后再删除");
                }
            }
        }
        for (JobFair fair : fairs) {
            deleteFairData(fair);
        }
        requestGuard.record(normalizedRequestId, "job_fair",
                requestGuard.joinTargetIds(fairs.stream().map(JobFair::getId).toList()),
                "job_fair.batch_delete");
        return fairs.size();
    }

    @Cacheable(cacheNames = CacheNames.JOB_FAIR_COMPANIES)
    @Override
    public List<JobFairCompanyVO> companies(String id, String search) {
        JobFair fair = requireFair(id);
        LambdaQueryWrapper<JobFairCompany> query = Wrappers.<JobFairCompany>lambdaQuery()
                .eq(JobFairCompany::getJobFairId, fair.getId());
        String keyword = trimToNull(search);
        if (keyword != null) {
            if (databaseDialect.useFullText(keyword)) {
                query.and(wrapper -> wrapper
                        .apply("MATCH(company_name, booth, industry, contact, contact_phone, remark) "
                                + "AGAINST ({0} IN NATURAL LANGUAGE MODE)", keyword)
                        .or().exists("SELECT 1 FROM job_fair_company_position p"
                                        + " WHERE p.company_id = job_fair_company.id"
                                        + " AND MATCH(p.position, p.location, p.salary)"
                                        + " AGAINST ({0} IN NATURAL LANGUAGE MODE)",
                                keyword));
            } else {
                String like = "%" + keyword + "%";
                query.and(wrapper -> wrapper
                        .like(JobFairCompany::getCompanyName, keyword)
                        .or().like(JobFairCompany::getBooth, keyword)
                        .or().like(JobFairCompany::getIndustry, keyword)
                        .or().exists("SELECT 1 FROM job_fair_company_position p"
                                        + " WHERE p.company_id = job_fair_company.id"
                                        + " AND (p.position LIKE {0} OR p.location LIKE {0}"
                                        + " OR p.salary LIKE {0})",
                                like)
                        .or().like(JobFairCompany::getContact, keyword)
                        .or().like(JobFairCompany::getContactPhone, keyword)
                        .or().like(JobFairCompany::getRemark, keyword));
            }
        }
        query.orderByAsc(JobFairCompany::getCreatedAt)
                .orderByAsc(JobFairCompany::getId);
        List<JobFairCompany> companies = companyMapper.selectList(query);
        Map<String, List<JobFairCompanyPosition>> positionMap = positionsByCompany(companies);
        List<JobFairCompanyVO> result = new ArrayList<>();
        for (JobFairCompany company : companies) {
            result.add(JobFairCompanyVO.of(company,
                    positionMap.getOrDefault(company.getId(), List.of())));
        }
        return result;
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairCompanyVO addCompany(String id, JobFairCompanyCreateDTO request,
                                       String requestId) {
        return addCompanyInternal(id, request, requestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairCompanyVO addCompanyAsAdmin(String id, JobFairCompanyCreateDTO request,
                                              String requestId) {
        return addCompanyInternal(id, request, requestId, true);
    }

    private JobFairCompanyVO addCompanyInternal(String id, JobFairCompanyCreateDTO request,
                                                String requestId, boolean ignorePublicLink) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        assertCompanyEditable(fair, ignorePublicLink);

        JobFairCompany company = new JobFairCompany();
        company.setTenantId(TenantContext.require());
        company.setType(fairTypeOf(fair));
        company.setIsFaired(false);
        company.setJobFairId(fair.getId());
        applyCompanyFields(company, request);

        int inserted = companyMapper.insert(company);
        if (inserted != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_INSERT_FAILED,
                    "意向企业新增失败，已回滚");
        }
        List<JobFairCompanyPosition> positions = savePositions(fair, company,
                resolvePositions(request));
        // 企业数量同步到主表；更新失败时抛异常，连同企业插入一起回滚。
        changeCompanyCount(fair.getId(), 1);
        requestGuard.record(normalizedRequestId, "job_fair_company", company.getId(),
                "job_fair.company.create");
        return JobFairCompanyVO.of(company, positions);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairCompanyVO updateCompany(String id, String companyId,
                                          JobFairCompanyUpdateDTO request, String requestId) {
        return updateCompanyInternal(id, companyId, request, requestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairCompanyVO updateCompanyAsAdmin(String id, String companyId,
                                                 JobFairCompanyUpdateDTO request,
                                                 String requestId) {
        return updateCompanyInternal(id, companyId, request, requestId, true);
    }

    private JobFairCompanyVO updateCompanyInternal(String id, String companyId,
                                                   JobFairCompanyUpdateDTO request,
                                                   String requestId, boolean ignorePublicLink) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        assertCompanyEditable(fair, ignorePublicLink);
        JobFairCompany company = requireCompany(companyId, fair.getId());

        applyCompanyFields(company, request);
        company.setUpdatedAt(LocalDateTime.now());

        int updated = companyMapper.updateById(company);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_UPDATE_FAILED,
                    "意向企业修改失败，已回滚");
        }
        // 岗位整体替换：先清理旧岗位，再按本次提交顺序重新写入。
        companyPositionMapper.delete(Wrappers.<JobFairCompanyPosition>lambdaQuery()
                .eq(JobFairCompanyPosition::getCompanyId, company.getId()));
        List<JobFairCompanyPosition> positions = savePositions(fair, company,
                resolvePositions(request));
        requestGuard.record(normalizedRequestId, "job_fair_company", company.getId(),
                "job_fair.company.update");
        return JobFairCompanyVO.of(company, positions);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public void deleteCompany(String id, String companyId, String requestId) {
        deleteCompanyInternal(id, companyId, requestId, false);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public void deleteCompanyAsAdmin(String id, String companyId, String requestId) {
        deleteCompanyInternal(id, companyId, requestId, true);
    }

    private void deleteCompanyInternal(String id, String companyId, String requestId,
                                       boolean ignorePublicLink) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        // 公开链接开启时禁止删除，避免公开页数据与台账不一致。
        if (!ignorePublicLink && isPublicLinkEnabled(fair.getId())) {
            throw BusinessException.conflict(ErrorCodes.JOB_FAIR_PUBLIC_LINK_ENABLED,
                    "公开链接已开启，请先关闭公开链接后再删除意向企业");
        }
        JobFairCompany company = requireCompany(companyId, fair.getId());
        int deleted = companyMapper.deleteById(company.getId());
        if (deleted != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_DELETE_FAILED,
                    "意向企业删除失败，已回滚");
        }
        // 岗位是企业的子表，删除企业时一并清理。
        companyPositionMapper.delete(Wrappers.<JobFairCompanyPosition>lambdaQuery()
                .eq(JobFairCompanyPosition::getCompanyId, company.getId()));
        // 企业数量同步到主表；更新失败时抛异常，连同企业删除一起回滚。
        changeCompanyCount(fair.getId(), -1);
        requestGuard.record(normalizedRequestId, "job_fair_company", company.getId(),
                "job_fair.company.delete");
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairCompanyVO setCompanyFaired(String id, String companyId, boolean faired,
                                             String requestId) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        assertPrivateFair(fair);
        JobFairCompany company = requireCompany(companyId, fair.getId());
        LocalDateTime now = LocalDateTime.now();
        company.setIsFaired(faired);
        company.setUpdatedAt(now);
        int updated = companyMapper.updateById(company);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_UPDATE_FAILED,
                    "企业投递状态更新失败，已回滚");
        }
        companyPositionMapper.update(null, Wrappers.<JobFairCompanyPosition>lambdaUpdate()
                .eq(JobFairCompanyPosition::getCompanyId, company.getId())
                .set(JobFairCompanyPosition::getIsFaired, faired)
                .set(JobFairCompanyPosition::getUpdatedAt, now));
        requestGuard.record(normalizedRequestId, "job_fair_company", company.getId(),
                faired ? "job_fair.company.faired" : "job_fair.company.unfaired");
        List<JobFairCompanyPosition> positions = companyPositionMapper.selectList(
                Wrappers.<JobFairCompanyPosition>lambdaQuery()
                        .eq(JobFairCompanyPosition::getCompanyId, company.getId())
                        .orderByAsc(JobFairCompanyPosition::getSortOrder)
                        .orderByAsc(JobFairCompanyPosition::getCreatedAt)
                        .orderByAsc(JobFairCompanyPosition::getId));
        return JobFairCompanyVO.of(company, positions);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.CALENDAR, CacheNames.DASHBOARD_DAY,
            CacheNames.JOB_FAIRS, CacheNames.JOB_FAIR_DETAIL, CacheNames.JOB_FAIR_COMPANIES,
            CacheNames.JOB_FAIR_SHARE}, allEntries = true)
    public JobFairCompanyVO setPositionFaired(String id, String companyId, String positionId,
                                              boolean faired, String requestId) {
        String normalizedRequestId = requestGuard.normalizeRequired(requestId);
        requestGuard.checkUnused(normalizedRequestId);
        JobFair fair = requireFair(id);
        assertPrivateFair(fair);
        JobFairCompany company = requireCompany(companyId, fair.getId());
        if (positionId == null || positionId.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "意向岗位编号不正确");
        }
        JobFairCompanyPosition position = companyPositionMapper.selectById(positionId);
        if (position == null
                || !company.getId().equals(position.getCompanyId())
                || !fair.getId().equals(position.getJobFairId())) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_COMPANY_NOT_FOUND,
                    "意向岗位不存在或不属于该企业");
        }
        LocalDateTime now = LocalDateTime.now();
        position.setIsFaired(faired);
        position.setUpdatedAt(now);
        int updated = companyPositionMapper.updateById(position);
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_UPDATE_FAILED,
                    "岗位投递状态更新失败，已回滚");
        }
        List<JobFairCompanyPosition> positions = companyPositionMapper.selectList(
                Wrappers.<JobFairCompanyPosition>lambdaQuery()
                        .eq(JobFairCompanyPosition::getCompanyId, company.getId())
                        .orderByAsc(JobFairCompanyPosition::getSortOrder)
                        .orderByAsc(JobFairCompanyPosition::getCreatedAt)
                        .orderByAsc(JobFairCompanyPosition::getId));
        boolean allFaired = !positions.isEmpty()
                && positions.stream().allMatch(item -> Boolean.TRUE.equals(item.getIsFaired()));
        if (!Objects.equals(Boolean.TRUE.equals(company.getIsFaired()), allFaired)) {
            company.setIsFaired(allFaired);
            company.setUpdatedAt(now);
            int companyUpdated = companyMapper.updateById(company);
            if (companyUpdated != 1) {
                throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_UPDATE_FAILED,
                        "企业投递状态同步失败，已回滚");
            }
        }
        requestGuard.record(normalizedRequestId, "job_fair_company", company.getId(),
                faired ? "job_fair.position.faired" : "job_fair.position.unfaired");
        return JobFairCompanyVO.of(company, positions);
    }

    private void assertPrivateFair(JobFair fair) {
        if (!JobFair.TYPE_PRIVATE.equals(fair.getType())) {
            throw BusinessException.badRequest(ErrorCodes.JOB_FAIR_PRIVATE_NOT_SUPPORTED,
                    "只有私人投递支持标记投递状态");
        }
    }

    /** 公开链接启用或招聘会开始后（含进行中与已结束）不允许新增、修改意向企业；管理员代管不受限制。 */
    private void assertCompanyEditable(JobFair fair, boolean ignorePublicLink) {
        if (ignorePublicLink) {
            return;
        }
        if (isPublicLinkEnabled(fair.getId())) {
            throw BusinessException.conflict(ErrorCodes.JOB_FAIR_PUBLIC_LINK_ENABLED,
                    "公开链接已开启，请先关闭公开链接后再维护意向企业");
        }
        if (fair.getStartAt() != null && !LocalDateTime.now().isBefore(fair.getStartAt())) {
            throw BusinessException.conflict(ErrorCodes.JOB_FAIR_CLOSED,
                    "招聘会已开始或已结束，不能继续维护意向企业");
        }
    }

    private void applyFairFields(JobFair fair, JobFairCreateDTO request) {
        String name = requireText(request.getName(), ErrorCodes.NAME_REQUIRED,
                "请输入招聘会名称", 128, ErrorCodes.NAME_TOO_LONG,
                "招聘会名称不能超过 128 个字符");
        String province = requireText(request.getProvince(), ErrorCodes.LOCATION_REQUIRED,
                "请选择省份", 64, ErrorCodes.LOCATION_REQUIRED,
                "省份不能超过 64 个字符");
        String city = requireText(request.getCity(), ErrorCodes.LOCATION_REQUIRED,
                "请选择城市", 64, ErrorCodes.LOCATION_REQUIRED,
                "城市不能超过 64 个字符");
        String district = requireText(request.getDistrict(), ErrorCodes.LOCATION_REQUIRED,
                "请选择区县", 64, ErrorCodes.LOCATION_REQUIRED,
                "区县不能超过 64 个字符");
        String address = requireText(request.getAddress(), ErrorCodes.ADDRESS_REQUIRED,
                "请输入详细地点", 255, ErrorCodes.ADDRESS_REQUIRED,
                "详细地点不能超过 255 个字符");
        if (request.getStartAt() == null || request.getEndAt() == null) {
            throw BusinessException.badRequest(ErrorCodes.RANGE_REQUIRED, "请选择招聘会起止时间");
        }
        if (!request.getEndAt().isAfter(request.getStartAt())) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE,
                    "结束时间必须晚于开始时间");
        }
        if (request.getExpectedCompanyCount() != null && request.getExpectedCompanyCount() < 0) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                    "预期企业数量不能为负数");
        }
        String remarks = trimToNull(request.getRemarks());
        if (remarks != null && remarks.length() > 1000) {
            throw BusinessException.badRequest(ErrorCodes.TEXT_TOO_LONG,
                    "备注不能超过 1000 个字符");
        }

        fair.setName(name);
        fair.setProvince(province);
        fair.setCity(city);
        fair.setDistrict(district);
        fair.setAddress(address);
        fair.setExpectedCompanyCount(request.getExpectedCompanyCount());
        fair.setStartAt(request.getStartAt());
        fair.setEndAt(request.getEndAt());
        fair.setRemarks(remarks);
    }

    private void applyCompanyFields(JobFairCompany company, JobFairCompanyCreateDTO request) {
        String companyName = requireText(request.getCompanyName(), ErrorCodes.COMPANY_REQUIRED,
                "请输入企业名称", 128, ErrorCodes.COMPANY_TOO_LONG,
                "企业名称不能超过 128 个字符");
        String booth = requireText(request.getBooth(), ErrorCodes.BOOTH_REQUIRED,
                "请输入展位", 64, ErrorCodes.BOOTH_REQUIRED,
                "展位不能超过 64 个字符");
        String industry = optionalText(request.getIndustry(), 64, "行业不能超过 64 个字符");
        String contact = optionalText(request.getContact(), 64, "联系人不能超过 64 个字符");
        String contactPhone = optionalText(request.getContactPhone(), 64,
                "联系电话不能超过 64 个字符");
        String remark = optionalText(request.getRemark(), 500, "备注不能超过 500 个字符");

        company.setCompanyName(companyName);
        company.setBooth(booth);
        company.setIndustry(industry);
        // 旧的单岗位字段继续保存第一个岗位名称，方便旧版本客户端读取。
        List<JobFairPositionDTO> positions = resolvePositions(request);
        company.setPosition(positions.isEmpty() ? null : positions.get(0).getPosition());
        company.setContact(contact);
        company.setContactPhone(contactPhone);
        company.setRemark(remark);
    }

    /** 新客户端使用 positions；旧客户端只传 position 时转换成一个岗位。 */
    private List<JobFairPositionDTO> resolvePositions(JobFairCompanyCreateDTO request) {
        List<JobFairPositionDTO> positions = request.getPositions();
        if (positions == null || positions.isEmpty()) {
            String legacy = trimToNull(request.getPosition());
            if (legacy == null) {
                return List.of();
            }
            JobFairPositionDTO single = new JobFairPositionDTO();
            single.setPosition(legacy);
            return List.of(single);
        }
        return resolvePositionsFromList(positions);
    }

    /** 按提交顺序保存企业下的岗位，返回写入后的列表。 */
    private List<JobFairCompanyPosition> savePositions(JobFair fair, JobFairCompany company,
                                                       List<JobFairPositionDTO> positions) {
        List<JobFairCompanyPosition> saved = new ArrayList<>();
        int sortOrder = 0;
        for (JobFairPositionDTO item : positions) {
            JobFairCompanyPosition position = new JobFairCompanyPosition();
            position.setTenantId(TenantContext.require());
            position.setType(fairTypeOf(fair));
            position.setIsFaired(false);
            position.setJobFairId(fair.getId());
            position.setCompanyId(company.getId());
            position.setPosition(item.getPosition());
            position.setLocation(item.getLocation());
            position.setSalary(item.getSalary());
            position.setRequirement(item.getRequirement());
            position.setSortOrder(sortOrder);
            int inserted = companyPositionMapper.insert(position);
            if (inserted != 1) {
                throw BusinessException.internal(ErrorCodes.JOB_FAIR_COMPANY_INSERT_FAILED,
                        "意向岗位保存失败，已回滚");
            }
            saved.add(position);
            sortOrder += 1;
        }
        return saved;
    }

    /** 修改企业时请求可能为 null，单独抽出列表归一化逻辑供新增与修改复用。 */
    private List<JobFairPositionDTO> resolvePositionsFromList(List<JobFairPositionDTO> positions) {
        if (positions == null) {
            return List.of();
        }
        if (positions.size() > 50) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                    "意向岗位最多 50 个");
        }
        List<JobFairPositionDTO> normalized = new ArrayList<>();
        for (JobFairPositionDTO item : positions) {
            if (item == null) {
                continue;
            }
            String position = optionalText(item.getPosition(), 128,
                    "岗位名称不能超过 128 个字符");
            String location = optionalText(item.getLocation(), 128,
                    "工作地点不能超过 128 个字符");
            String salary = optionalText(item.getSalary(), 64, "薪资不能超过 64 个字符");
            String requirement = optionalText(item.getRequirement(), 1000,
                    "岗位要求不能超过 1000 个字符");
            if (position == null && location == null && salary == null && requirement == null) {
                continue;
            }
            if (position == null) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                        "请填写岗位名称");
            }
            JobFairPositionDTO normalizedItem = new JobFairPositionDTO();
            normalizedItem.setPosition(position);
            normalizedItem.setLocation(location);
            normalizedItem.setSalary(salary);
            normalizedItem.setRequirement(requirement);
            normalized.add(normalizedItem);
        }
        return normalized;
    }

    /** 批量加载招聘会下所有企业的岗位，按企业 ID 分组，避免逐条查询。 */
    private Map<String, List<JobFairCompanyPosition>> positionsByCompany(
            List<JobFairCompany> companies) {
        Map<String, List<JobFairCompanyPosition>> result = new HashMap<>();
        if (companies == null || companies.isEmpty()) {
            return result;
        }
        List<String> companyIds = new ArrayList<>();
        for (JobFairCompany company : companies) {
            if (company != null && company.getId() != null) {
                companyIds.add(company.getId());
            }
        }
        if (companyIds.isEmpty()) {
            return result;
        }
        List<JobFairCompanyPosition> positions = companyPositionMapper.selectList(
                Wrappers.<JobFairCompanyPosition>lambdaQuery()
                        .in(JobFairCompanyPosition::getCompanyId, companyIds)
                        .orderByAsc(JobFairCompanyPosition::getSortOrder)
                        .orderByAsc(JobFairCompanyPosition::getCreatedAt)
                        .orderByAsc(JobFairCompanyPosition::getId));
        for (JobFairCompanyPosition position : positions) {
            result.computeIfAbsent(position.getCompanyId(), key -> new ArrayList<>())
                    .add(position);
        }
        return result;
    }

    private String requireText(String value, String emptyCode, String emptyMessage,
                               int maxLength, String tooLongCode, String tooLongMessage) {
        String text = trimToNull(value);
        if (text == null) {
            throw BusinessException.badRequest(emptyCode, emptyMessage);
        }
        if (text.length() > maxLength) {
            throw BusinessException.badRequest(tooLongCode, tooLongMessage);
        }
        return text;
    }

    private String optionalText(String value, int maxLength, String message) {
        String text = trimToNull(value);
        if (text != null && text.length() > maxLength) {
            throw BusinessException.badRequest(ErrorCodes.TEXT_TOO_LONG, message);
        }
        return text;
    }

    /** 公开链接处于启用状态时，禁止修改或删除招聘会基本信息。 */
    private void assertPublicLinkDisabled(String jobFairId) {
        if (isPublicLinkEnabled(jobFairId)) {
            throw BusinessException.conflict(ErrorCodes.JOB_FAIR_PUBLIC_LINK_ENABLED,
                    "公开链接已开启，请先关闭公开链接后再删除招聘会");
        }
    }

    private boolean isPublicLinkEnabled(String jobFairId) {
        JobFairShare share = shareMapper.selectOne(Wrappers.<JobFairShare>lambdaQuery()
                .eq(JobFairShare::getTenantId, TenantContext.require())
                .eq(JobFairShare::getJobFairId, jobFairId));
        return share != null && Boolean.TRUE.equals(share.getEnabled());
    }

    /** 批量查询当前租户下指定招聘会的公开 / 私人链接设置。 */
    private Map<String, JobFairShare> sharesByFair(List<JobFair> fairs) {
        Map<String, JobFairShare> result = new HashMap<>();
        if (fairs == null || fairs.isEmpty()) {
            return result;
        }
        List<String> ids = new ArrayList<>();
        for (JobFair fair : fairs) {
            if (fair != null && fair.getId() != null) {
                ids.add(fair.getId());
            }
        }
        if (ids.isEmpty()) {
            return result;
        }
        List<JobFairShare> shares = shareMapper.selectList(Wrappers.<JobFairShare>lambdaQuery()
                .eq(JobFairShare::getTenantId, TenantContext.require())
                .in(JobFairShare::getJobFairId, ids));
        for (JobFairShare share : shares) {
            result.put(share.getJobFairId(), share);
        }
        return result;
    }

    /** 列表默认返回全部类型；显式传 normal / private 时按类型过滤。 */
    private String normalizeFairType(String type) {
        String value = trimToNull(type);
        if (value == null || "all".equalsIgnoreCase(value)) {
            return null;
        }
        if (JobFair.TYPE_NORMAL.equalsIgnoreCase(value)) {
            return JobFair.TYPE_NORMAL;
        }
        if (JobFair.TYPE_PRIVATE.equalsIgnoreCase(value)) {
            return JobFair.TYPE_PRIVATE;
        }
        throw BusinessException.badRequest(ErrorCodes.INVALID_PARAMS,
                "招聘会类型只能是 normal 或 private");
    }

    private String fairTypeOf(JobFair fair) {
        return JobFair.TYPE_PRIVATE.equals(fair.getType())
                ? JobFair.TYPE_PRIVATE : JobFair.TYPE_NORMAL;
    }

    private JobFair requireFair(String id) {
        if (id == null || id.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "招聘会编号不正确");
        }
        JobFair fair = jobFairMapper.selectById(id);
        if (fair == null) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_NOT_FOUND, "招聘会不存在");
        }
        return fair;
    }

    private JobFairCompany requireCompany(String companyId, String jobFairId) {
        if (companyId == null || companyId.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_ID, "意向企业编号不正确");
        }
        JobFairCompany company = companyMapper.selectById(companyId);
        if (company == null) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_COMPANY_NOT_FOUND,
                    "意向企业不存在");
        }
        if (!jobFairId.equals(company.getJobFairId())) {
            throw BusinessException.notFound(ErrorCodes.JOB_FAIR_COMPANY_MISMATCH,
                    "该意向企业不属于此招聘会");
        }
        return company;
    }

    private void deleteFairData(JobFair fair) {
        // 先清理子表与专属链接再删招聘会；招聘会删除失败会连同子表一起回滚。
        companyPositionMapper.delete(Wrappers.<JobFairCompanyPosition>lambdaQuery()
                .eq(JobFairCompanyPosition::getJobFairId, fair.getId()));
        companyMapper.delete(Wrappers.<JobFairCompany>lambdaQuery()
                .eq(JobFairCompany::getJobFairId, fair.getId()));
        shareMapper.delete(Wrappers.<JobFairShare>lambdaQuery()
                .eq(JobFairShare::getTenantId, TenantContext.require())
                .eq(JobFairShare::getJobFairId, fair.getId()));
        int deleted = jobFairMapper.deleteById(fair.getId());
        if (deleted != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_DELETE_FAILED,
                    "招聘会删除失败，已回滚");
        }
    }

    private long countCompanies(String jobFairId) {
        Long count = companyMapper.selectCount(Wrappers.<JobFairCompany>lambdaQuery()
                .eq(JobFairCompany::getJobFairId, jobFairId));
        return count == null ? 0L : count;
    }

    /** 优先使用主表同步的企业数量；旧数据为空时回源子表统计。 */
    private long companyCountOf(JobFair fair) {
        return fair.getCompanyCount() == null
                ? countCompanies(fair.getId())
                : Math.max(fair.getCompanyCount(), 0);
    }

    /** 企业新增 / 删除后同步主表 company_count，失败时由事务整体回滚。 */
    private void changeCompanyCount(String jobFairId, int delta) {
        int updated = jobFairMapper.update(null, Wrappers.<JobFair>lambdaUpdate()
                .eq(JobFair::getId, jobFairId)
                .setSql("company_count = GREATEST(COALESCE(company_count, 0) + "
                        + delta + ", 0)"));
        if (updated != 1) {
            throw BusinessException.internal(ErrorCodes.JOB_FAIR_UPDATE_FAILED,
                    "招聘会企业数量同步失败，已回滚");
        }
    }

    private List<String> normalizeIds(List<String> ids) {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        if (ids != null) {
            for (String id : ids) {
                String value = trimToNull(id);
                if (value != null) {
                    unique.add(value);
                }
            }
        }
        return new ArrayList<>(unique);
    }

    private String cacheKey(String prefix, Object... values) {
        StringBuilder builder = new StringBuilder(prefix);
        for (Object value : values) {
            String text = value == null ? "" : String.valueOf(value);
            builder.append('|').append(text.length()).append(':').append(text);
        }
        return builder.toString();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }
}
