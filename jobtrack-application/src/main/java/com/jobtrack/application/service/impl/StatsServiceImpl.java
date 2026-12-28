package com.jobtrack.application.service.impl;

import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.service.StatsService;
import com.jobtrack.application.service.ApplicationHistoryService;
import com.jobtrack.system.service.SettingService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.jobtrack.application.pojo.vo.DailyStatsVO;
import com.jobtrack.application.pojo.vo.EnhancedStatsVO;
import com.jobtrack.application.pojo.vo.FunnelVO;
import com.jobtrack.application.pojo.vo.GoalVO;
import com.jobtrack.application.pojo.vo.StatsVO;
import com.jobtrack.application.pojo.po.ApplicationChange;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.ResumeMapper;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import com.jobtrack.common.util.FlexibleTimes;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    /** 周投递目标在租户设置表中的键。 */
    public static final String WEEKLY_GOAL_KEY = "stats.weeklyGoal";

    private static final int TOP_LIMIT = 12;

    private final ApplicationRecordMapper applicationMapper;
    private final ResumeMapper resumeMapper;
    private final ApplicationHistoryService historyService;
    private final SettingService settingService;

    /**
     * 概览包含“初筛停留天数”等基于当前时间计算的派生值，不放入长 TTL 缓存，
     * 每次请求重新计算，避免天数滞后。
     */
    public StatsVO stats(String from, String to, Integer year) {
        return computeStats(range(from, to, normalizeYear(year)));
    }

    @Cacheable(cacheNames = CacheNames.DAILY_STATS)
    public DailyStatsVO daily(String from, String to, Integer year) {
        return computeDaily(range(from, to, normalizeYear(year)));
    }

    @Cacheable(cacheNames = CacheNames.FUNNEL)
    public FunnelVO funnel(String from, String to, Integer year) {
        return computeFunnel(range(from, to, normalizeYear(year)));
    }

    /**
     * 统计增强：渠道转化率、城市/岗位/薪资分布、周期指标、
     * 周目标与连续打卡、届别（年度 × 招聘类型）对比。
     * 结果包含周目标等基于当前时间的派生值，不放入长 TTL 缓存。
     */
    public EnhancedStatsVO enhanced(String from, String to, Integer year) {
        List<ApplicationRecord> applications = applications(range(from, to, normalizeYear(year)));
        List<String> ids = applications.stream().map(ApplicationRecord::getId).toList();
        Map<String, List<ApplicationChange>> changes = historyService.loadChanges(ids);

        Map<String, EnhancedStatsVO.ChannelStat> channels = new HashMap<>();
        Map<String, Long> byCity = new HashMap<>();
        Map<String, Long> byPosition = new HashMap<>();
        Map<String, Long> bySalary = new HashMap<>();
        // 届别对比：年度 × 招聘类型 → 聚合数据。
        Map<String, Map<String, EnhancedStatsVO.Cohort>> cohorts = new TreeMap<>(Comparator.reverseOrder());

        double appliedToInterviewTotal = 0;
        long appliedToInterviewCount = 0;
        double appliedToOfferTotal = 0;
        long appliedToOfferCount = 0;
        double interviewToOfferTotal = 0;
        long interviewToOfferCount = 0;

        for (ApplicationRecord application : applications) {
            List<ApplicationChange> timeline = changes.getOrDefault(application.getId(), List.of());
            Map<String, LocalDateTime> firstAt = stageTimeline(application.getStatus(), timeline);
            boolean reachedInterview = firstAt.containsKey(DomainConstants.STATUS_INTERVIEW);
            boolean reachedOffer = firstAt.containsKey(DomainConstants.STATUS_OFFER);

            // 渠道转化：空渠道统一归到「其他」，避免 NPE 与分组碎片化。
            String channel = application.getChannel() == null || application.getChannel().isBlank()
                    ? "其他" : application.getChannel().trim();
            EnhancedStatsVO.ChannelStat stat = channels.computeIfAbsent(channel,
                    key -> new EnhancedStatsVO.ChannelStat());
            stat.setChannel(channel);
            stat.setTotal(stat.getTotal() + 1);
            if (reachedInterview) {
                stat.setInterviews(stat.getInterviews() + 1);
            }
            if (reachedOffer) {
                stat.setOffers(stat.getOffers() + 1);
            }

            // 城市 / 岗位 / 薪资分布：空值统一显示为「未知」。
            mergeDistribution(byCity, application.getCity());
            mergeDistribution(byPosition, application.getPosition());
            mergeDistribution(bySalary, application.getSalary());

            // 周期指标。
            LocalDateTime appliedAt = application.getAppliedAt();
            LocalDateTime interviewAt = firstAt.get(DomainConstants.STATUS_INTERVIEW);
            LocalDateTime offerAt = firstAt.get(DomainConstants.STATUS_OFFER);
            if (appliedAt != null && interviewAt != null) {
                long days = Duration.between(appliedAt, interviewAt).toHours() / 24;
                if (days >= 0) {
                    appliedToInterviewTotal += days;
                    appliedToInterviewCount++;
                }
            }
            if (appliedAt != null && offerAt != null) {
                long days = Duration.between(appliedAt, offerAt).toHours() / 24;
                if (days >= 0) {
                    appliedToOfferTotal += days;
                    appliedToOfferCount++;
                }
            }
            if (interviewAt != null && offerAt != null) {
                long days = Duration.between(interviewAt, offerAt).toHours() / 24;
                if (days >= 0) {
                    interviewToOfferTotal += days;
                    interviewToOfferCount++;
                }
            }

            // 届别对比：按年度（apply_year）+ 招聘类型聚合。
            if (application.getApplyYear() != null) {
                Map<String, EnhancedStatsVO.Cohort> yearRow = cohorts.computeIfAbsent(
                        String.valueOf(application.getApplyYear()), key -> new LinkedHashMap<>());
                EnhancedStatsVO.Cohort cohort = yearRow.computeIfAbsent(application.getCategory(),
                        key -> new EnhancedStatsVO.Cohort());
                cohort.setYear(application.getApplyYear());
                cohort.setCategory(application.getCategory());
                cohort.setTotal(cohort.getTotal() + 1);
                if (reachedInterview) {
                    cohort.setInterviews(cohort.getInterviews() + 1);
                }
                if (reachedOffer) {
                    cohort.setOffers(cohort.getOffers() + 1);
                }
            }
        }

        List<EnhancedStatsVO.ChannelStat> channelStats = new ArrayList<>(channels.values());
        for (EnhancedStatsVO.ChannelStat item : channelStats) {
            item.setInterviewRate(percent(item.getInterviews(), item.getTotal()));
            item.setOfferRate(percent(item.getOffers(), item.getTotal()));
            item.setInterviewToOfferRate(percent(item.getOffers(), item.getInterviews()));
        }
        // 效率优先：面试率 → Offer 率 → 总量降序。
        channelStats.sort(Comparator
                .comparingDouble(EnhancedStatsVO.ChannelStat::getInterviewRate).reversed()
                .thenComparingDouble(EnhancedStatsVO.ChannelStat::getOfferRate).reversed()
                .thenComparingLong(EnhancedStatsVO.ChannelStat::getTotal).reversed()
                .thenComparing(EnhancedStatsVO.ChannelStat::getChannel));

        List<EnhancedStatsVO.Cohort> cohortList = new ArrayList<>();
        for (Map.Entry<String, Map<String, EnhancedStatsVO.Cohort>> yearEntry : cohorts.entrySet()) {
            for (EnhancedStatsVO.Cohort cohort : yearEntry.getValue().values()) {
                cohort.setInterviewRate(percent(cohort.getInterviews(), cohort.getTotal()));
                cohort.setOfferRate(percent(cohort.getOffers(), cohort.getTotal()));
                cohortList.add(cohort);
            }
        }
        cohortList.sort(Comparator
                .comparing(EnhancedStatsVO.Cohort::getYear).reversed()
                .thenComparing(EnhancedStatsVO.Cohort::getCategory));

        EnhancedStatsVO response = new EnhancedStatsVO();
        response.setChannels(channelStats);
        response.setByCity(topN(byCity));
        response.setByPosition(topN(byPosition));
        response.setBySalary(topN(bySalary));
        EnhancedStatsVO.Cycle cycle = new EnhancedStatsVO.Cycle();
        cycle.setAppliedToInterview(appliedToInterviewCount == 0 ? 0
                : round1(appliedToInterviewTotal / appliedToInterviewCount));
        cycle.setAppliedToOffer(appliedToOfferCount == 0 ? 0
                : round1(appliedToOfferTotal / appliedToOfferCount));
        cycle.setInterviewToOffer(interviewToOfferCount == 0 ? 0
                : round1(interviewToOfferTotal / interviewToOfferCount));
        response.setCycle(cycle);
        GoalVO goal = computeGoal(readWeeklyGoal());
        EnhancedStatsVO.Goal goalPart = new EnhancedStatsVO.Goal();
        goalPart.setWeeklyTarget(goal.getWeeklyTarget());
        goalPart.setThisWeek(goal.getThisWeek());
        goalPart.setCompletionRate(goal.getCompletionRate());
        goalPart.setStreakWeeks(goal.getStreakWeeks());
        response.setGoal(goalPart);
        response.setCohorts(cohortList);
        return response;
    }

    /** 分布统计：空值统一为「未知」，返回 Top N。 */
    private void mergeDistribution(Map<String, Long> target, String value) {
        String key = value == null || value.isBlank() ? "未知" : value.trim();
        target.merge(key, 1L, Long::sum);
    }

    private Map<String, Long> topN(Map<String, Long> source) {
        List<Map.Entry<String, Long>> entries = new ArrayList<>(source.entrySet());
        entries.sort(Map.Entry.<String, Long>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : entries) {
            if (result.size() >= TOP_LIMIT) {
                break;
            }
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private StatsVO computeStats(Range range) {
        List<ApplicationRecord> applications = applications(range);
        List<String> ids = applications.stream().map(ApplicationRecord::getId).toList();
        Map<String, List<ApplicationChange>> changes = historyService.loadChanges(ids);

        Map<String, Long> byCategory = new LinkedHashMap<>();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        Map<String, Map<String, Long>> byCategoryStatus = new LinkedHashMap<>();
        for (String category : DomainConstants.CATEGORIES) {
            byCategory.put(category, 0L);
            Map<String, Long> statusMap = new LinkedHashMap<>();
            for (String status : DomainConstants.STATUSES) {
                statusMap.put(status, 0L);
            }
            byCategoryStatus.put(category, statusMap);
        }
        for (String status : DomainConstants.STATUSES) {
            byStatus.put(status, 0L);
        }

        Map<String, Long> byYear = new TreeMap<>(Comparator.reverseOrder());
        long total = 0;
        LocalDateTime now = LocalDateTime.now();
        long screeningCount = 0;
        long screeningDaysSum = 0;
        int screeningMax = 0;

        for (ApplicationRecord application : applications) {
            total++;
            byCategory.computeIfPresent(application.getCategory(), (key, value) -> value + 1);
            byStatus.computeIfPresent(application.getStatus(), (key, value) -> value + 1);
            Map<String, Long> statusMap = byCategoryStatus.get(application.getCategory());
            if (statusMap != null) {
                statusMap.computeIfPresent(application.getStatus(), (key, value) -> value + 1);
            }
            if (application.getApplyYear() != null) {
                byYear.merge(String.valueOf(application.getApplyYear()), 1L, Long::sum);
            }

            if (DomainConstants.STATUS_SCREENING.equals(application.getStatus())) {
                LocalDateTime since = application.getAppliedAt();
                for (ApplicationChange change : changes.getOrDefault(application.getId(), List.of())) {
                    if (DomainConstants.STATUS_SCREENING.equals(change.getStatus())) {
                        since = change.getChangedAt();
                    }
                }
                int days = daysBetween(since, now);
                screeningCount++;
                screeningDaysSum += days;
                screeningMax = Math.max(screeningMax, days);
            }
        }

        Long resumeCount = resumeMapper.selectCount(null);

        StatsVO response = new StatsVO();
        response.setTotal(total);
        response.setResumes(resumeCount == null ? 0 : resumeCount);
        response.setByCategory(byCategory);
        response.setByStatus(byStatus);
        response.setByCategoryStatus(byCategoryStatus);
        response.setByYear(byYear);
        StatsVO.StuckScreening stuck = new StatsVO.StuckScreening();
        stuck.setCount(screeningCount);
        stuck.setAverageDays(screeningCount == 0 ? 0 : (int) (screeningDaysSum / screeningCount));
        stuck.setMaxDays(screeningMax);
        response.setStuckScreening(stuck);
        response.setGoal(computeGoal(readWeeklyGoal()));
        return response;
    }

    private DailyStatsVO computeDaily(Range range) {
        List<ApplicationRecord> applications = applications(range);
        Map<String, DailyStatsVO.DailyStat> counts = new TreeMap<>();
        for (ApplicationRecord application : applications) {
            if (application.getAppliedAt() == null) {
                continue;
            }
            String date = application.getAppliedAt().toLocalDate().toString();
            String key = date + "|" + application.getCategory();
            DailyStatsVO.DailyStat item = counts.get(key);
            if (item == null) {
                item = new DailyStatsVO.DailyStat(date, application.getCategory(), 0);
                counts.put(key, item);
            }
            item.setCount(item.getCount() + 1);
        }
        return new DailyStatsVO(new ArrayList<>(counts.values()));
    }

    private FunnelVO computeFunnel(Range range) {
        List<ApplicationRecord> applications = applications(range);
        List<String> ids = applications.stream().map(ApplicationRecord::getId).toList();
        Map<String, List<ApplicationChange>> changes = historyService.loadChanges(ids);

        Map<String, Long> reached = new HashMap<>();
        Map<String, CompanyStat> companies = new HashMap<>();
        double interviewDaysTotal = 0;
        long interviewDaysCount = 0;
        double offerIntervalTotal = 0;
        long offerIntervalCount = 0;

        for (ApplicationRecord application : applications) {
            List<ApplicationChange> timeline = changes.getOrDefault(application.getId(), List.of());
            Map<String, LocalDateTime> firstAt = stageTimeline(application.getStatus(), timeline);

            for (String stage : DomainConstants.STAGE_ORDER) {
                if (firstAt.containsKey(stage)) {
                    reached.merge(stage, 1L, Long::sum);
                }
            }

            LocalDateTime interviewAt = firstAt.get(DomainConstants.STATUS_INTERVIEW);
            if (interviewAt != null && application.getAppliedAt() != null) {
                long days = Duration.between(application.getAppliedAt(), interviewAt).toHours() / 24;
                if (days >= 0) {
                    interviewDaysTotal += days;
                    interviewDaysCount++;
                }
                LocalDateTime offerAt = firstAt.get(DomainConstants.STATUS_OFFER);
                if (offerAt != null) {
                    long interval = Duration.between(interviewAt, offerAt).toHours() / 24;
                    if (interval >= 0) {
                        offerIntervalTotal += interval;
                        offerIntervalCount++;
                    }
                }
            }

            String company = application.getCompanyName() == null
                    || application.getCompanyName().isBlank()
                    ? "—" : application.getCompanyName().trim();
            CompanyStat stat = companies.computeIfAbsent(company, key -> new CompanyStat());
            stat.total++;
            if (firstAt.containsKey(DomainConstants.STATUS_INTERVIEW)
                    || firstAt.containsKey(DomainConstants.STATUS_OFFER)) {
                stat.interviews++;
            }
            if (firstAt.containsKey(DomainConstants.STATUS_OFFER)) {
                stat.offers++;
            }
        }

        long total = applications.size();
        List<FunnelVO.FunnelStage> stages = new ArrayList<>();
        stages.add(new FunnelVO.FunnelStage("applied", total, percent(total, total)));
        for (String stage : DomainConstants.STAGE_ORDER) {
            long count = reached.getOrDefault(stage, 0L);
            stages.add(new FunnelVO.FunnelStage(stage, count, percent(count, total)));
        }

        List<FunnelVO.CompanyFunnel> companyFunnels = new ArrayList<>();
        for (Map.Entry<String, CompanyStat> entry : companies.entrySet()) {
            CompanyStat stat = entry.getValue();
            FunnelVO.CompanyFunnel funnel = new FunnelVO.CompanyFunnel();
            funnel.setCompany(entry.getKey());
            funnel.setTotal(stat.total);
            funnel.setInterviews(stat.interviews);
            funnel.setOffers(stat.offers);
            funnel.setInterviewRate(percent(stat.interviews, stat.total));
            funnel.setOfferRate(percent(stat.offers, stat.total));
            funnel.setInterviewToOfferRate(percent(stat.offers, stat.interviews));
            companyFunnels.add(funnel);
        }
        companyFunnels.sort(Comparator
                .comparingLong(FunnelVO.CompanyFunnel::getTotal).reversed()
                .thenComparing(FunnelVO.CompanyFunnel::getCompany));
        if (companyFunnels.size() > 12) {
            // 必须复制成普通 ArrayList：subList 视图（ArrayList$SubList）不可序列化，
            // 放进 Redis 缓存后读取会反序列化失败，导致漏斗缓存每次失效。
            companyFunnels = new ArrayList<>(companyFunnels.subList(0, 12));
        }

        FunnelVO response = new FunnelVO();
        response.setTotal(total);
        response.setStages(stages);
        response.setCompanies(companyFunnels);
        response.setInterviewCount(reached.getOrDefault(DomainConstants.STATUS_INTERVIEW, 0L));
        response.setOfferCount(reached.getOrDefault(DomainConstants.STATUS_OFFER, 0L));
        if (interviewDaysCount > 0) {
            response.setAverageDaysToInterview(round1(interviewDaysTotal / interviewDaysCount));
        }
        if (offerIntervalCount > 0) {
            response.setAverageInterviewToOffer(round1(offerIntervalTotal / offerIntervalCount));
        }
        return response;
    }

    /**
     * 查询周投递目标；target 非空时先更新（0 表示清除目标），再返回最新打卡状态。
     */
    public GoalVO weeklyGoal(Integer target) {
        if (target != null) {
            if (target < 0 || target > 500) {
                throw BusinessException.badRequest(ErrorCodes.INVALID_WEEKLY_GOAL, "周投递目标需在 0-500 之间，0 表示未设置");
            }
            settingService.put(WEEKLY_GOAL_KEY, String.valueOf(target));
        }
        return computeGoal(readWeeklyGoal());
    }

    private int readWeeklyGoal() {
        String value = settingService.get(WEEKLY_GOAL_KEY, "0");
        try {
            int parsed = Integer.parseInt(value == null ? "0" : value.trim());
            return Math.max(parsed, 0);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    /**
     * 周目标与连续打卡：
     * <ul>
     *   <li>本周按「周一 00:00」起算（服务器时间）；</li>
     *   <li>完成率 = 本周已投递 / 目标；</li>
     *   <li>streak：本周已达标则计入，否则从上一周开始往前数连续达标周数。</li>
     * </ul>
     */
    private GoalVO computeGoal(int target) {
        LocalDate monday = LocalDate.now().with(DayOfWeek.MONDAY);
        List<LocalDateTime> appliedTimes = appliedAtSince(monday.minusWeeks(52).atStartOfDay());

        long thisWeek = appliedTimes.stream()
                .filter(time -> !time.isBefore(monday.atStartOfDay()))
                .count();
        double completion = target <= 0 ? 0 : percent(thisWeek, target);

        int streak = 0;
        if (target > 0 && weekCount(appliedTimes, monday) >= target) {
            streak++;
        }
        LocalDate cursor = monday.minusWeeks(1);
        while (target > 0 && !cursor.isBefore(monday.minusWeeks(52))
                && weekCount(appliedTimes, cursor) >= target) {
            streak++;
            cursor = cursor.minusWeeks(1);
        }
        return new GoalVO(target, thisWeek, completion, streak);
    }

    private long weekCount(List<LocalDateTime> appliedTimes, LocalDate monday) {
        LocalDateTime start = monday.atStartOfDay();
        LocalDateTime end = start.plusDays(7);
        return appliedTimes.stream().filter(time -> !time.isBefore(start) && time.isBefore(end)).count();
    }

    /** 只取 applied_at 一列，减少一次统计查询的传输量。 */
    private List<LocalDateTime> appliedAtSince(LocalDateTime from) {
        QueryWrapper<ApplicationRecord> query = new QueryWrapper<>();
        query.select("applied_at").ge("applied_at", from);
        List<ApplicationRecord> records = applicationMapper.selectList(query);
        return records.stream()
                .map(ApplicationRecord::getAppliedAt)
                .filter(time -> time != null)
                .toList();
    }

    /**
     * 计算一条投递实际到达过的阶段。
     *
     * <p>旧逻辑直接按“当前状态必经链路”补全阶段，导致所有被淘汰的记录都被算作
     * 到达过面试，初筛数量因此接近累计投递。这里改为只采信真实时间线：
     * 淘汰记录不再反向推断面试/笔试，但仍按实际到达的最高阶段补齐前置阶段，
     * 保证漏斗数量单调递减。</p>
     */
    private Map<String, LocalDateTime> stageTimeline(String currentStatus, List<ApplicationChange> timeline) {
        int currentRank = ApplicationHistoryServiceImpl.timelineStatusRank(currentStatus);
        boolean currentTerminal = ApplicationHistoryServiceImpl.isTerminal(currentStatus);
        Map<String, LocalDateTime> firstAt = new HashMap<>();
        for (ApplicationChange change : timeline) {
            String status = change.getStatus();
            if (status == null) {
                continue;
            }
            // 终态互斥：当前为 Offer 时不采信历史中的淘汰，反之亦然。
            if (currentTerminal && ApplicationHistoryServiceImpl.isTerminal(status)
                    && !status.equals(currentStatus)) {
                continue;
            }
            // 当前状态回退后，不再统计高于当前状态的历史阶段。
            if (ApplicationHistoryServiceImpl.timelineStatusRank(status) > currentRank) {
                continue;
            }
            firstAt.putIfAbsent(status, change.getChangedAt());
        }

        int furthest = -1;
        for (int index = 0; index < DomainConstants.STAGE_ORDER.size(); index++) {
            String stage = DomainConstants.STAGE_ORDER.get(index);
            if (stage.equals(currentStatus) || firstAt.containsKey(stage)) {
                furthest = index;
            }
        }
        if (furthest >= 0) {
            for (int index = 0; index <= furthest; index++) {
                firstAt.putIfAbsent(DomainConstants.STAGE_ORDER.get(index), null);
            }
        }
        return firstAt;
    }

    private List<ApplicationRecord> applications(Range range) {
        var query = Wrappers.<ApplicationRecord>lambdaQuery();
        if (range.year != null) {
            // 年度筛选与投递列表保持一致，按记录自身的 apply_year 过滤，
            // 而不是把年度换算成 applied_at 的起止时间。
            query.eq(ApplicationRecord::getApplyYear, range.year);
        } else {
            if (range.from != null) {
                query.ge(ApplicationRecord::getAppliedAt, range.from);
            }
            if (range.to != null) {
                query.le(ApplicationRecord::getAppliedAt, range.to);
            }
        }
        query.orderByAsc(ApplicationRecord::getAppliedAt).orderByAsc(ApplicationRecord::getId);
        return applicationMapper.selectList(query);
    }

    private Range range(String from, String to, Integer year) {
        LocalDateTime fromTime = parse(from);
        LocalDateTime toTime = parse(to);
        if (fromTime != null && toTime != null && toTime.isBefore(fromTime)) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "结束时间必须晚于开始时间");
        }
        // 只有未指定自定义时间范围时才使用年度筛选；两者互斥，年度优先按 apply_year。
        Integer yearFilter = fromTime == null && toTime == null ? year : null;
        return new Range(fromTime, toTime, yearFilter);
    }

    private Integer normalizeYear(Integer year) {
        if (year == null || year <= 0) {
            return null;
        }
        if (year < 2000 || year > 2100) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_YEAR, "年度需在 2000-2100 之间");
        }
        return year;
    }

    private LocalDateTime parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return FlexibleTimes.parse(value);
        } catch (IllegalArgumentException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_RANGE, "日期格式不正确");
        }
    }

    private int daysBetween(LocalDateTime start, LocalDateTime end) {
        if (start == null) {
            return 0;
        }
        long days = Duration.between(start, end).toDays();
        return days < 0 ? 0 : (int) days;
    }

    private double percent(long part, long total) {
        if (total <= 0) {
            return 0;
        }
        return round1(part * 100.0 / total);
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private record Range(LocalDateTime from, LocalDateTime to, Integer year) {
    }

    private static final class CompanyStat {
        private long total;
        private long interviews;
        private long offers;
    }
}
