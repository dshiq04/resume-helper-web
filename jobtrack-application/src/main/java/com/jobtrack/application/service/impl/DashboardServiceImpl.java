package com.jobtrack.application.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jobtrack.application.config.CacheNames;
import com.jobtrack.application.mapper.ApplicationRecordMapper;
import com.jobtrack.application.mapper.JobFairMapper;
import com.jobtrack.application.mapper.PendingEventMapper;
import com.jobtrack.application.pojo.po.ApplicationRecord;
import com.jobtrack.application.pojo.po.JobFair;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.pojo.vo.CalendarDayVO;
import com.jobtrack.application.pojo.vo.CalendarItemVO;
import com.jobtrack.application.pojo.vo.CalendarMonthVO;
import com.jobtrack.application.pojo.vo.SummarySnapshot;
import com.jobtrack.application.service.DashboardService;
import com.jobtrack.common.constant.DomainConstants;
import com.jobtrack.common.exception.BusinessException;
import com.jobtrack.common.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仪表盘查询实现。
 *
 * <p>概览、日历月视图与单日详情都写入 Spring Cache（Redis，租户隔离），
 * 待处理事项与投递记录的写操作会按需清理对应缓存。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private static final int PENDING_LIMIT = 50;

    /** 已结束的事项保留展示 7 天（结束时间在最近 7 天内），未来的事项全部展示。 */
    private static final int PENDING_WINDOW_DAYS = 7;

    private final ApplicationRecordMapper applicationMapper;
    private final PendingEventMapper pendingEventMapper;
    private final JobFairMapper jobFairMapper;

    @Override
    // 缓存键加 v3：招聘会增加 type 字段，私人投递不进入普通招聘会的待处理事项。
    @Cacheable(cacheNames = CacheNames.DASHBOARD, key = "'v3:' + #today")
    public SummarySnapshot summary(LocalDate today) {
        if (today == null) {
            today = LocalDate.now();
        }

        // 各招聘类型投递数量：一次 group by 查询。
        QueryWrapper<ApplicationRecord> categoryQuery = new QueryWrapper<>();
        categoryQuery.select("category", "COUNT(*) AS cnt").groupBy("category");
        List<Map<String, Object>> rows = applicationMapper.selectMaps(categoryQuery);
        Map<String, Long> categoryCounts = new LinkedHashMap<>();
        for (String category : DomainConstants.CATEGORIES) {
            categoryCounts.put(category, 0L);
        }
        for (Map<String, Object> row : rows) {
            Object key = row.get("category");
            Object value = row.get("cnt");
            if (key != null && value instanceof Number number) {
                categoryCounts.merge(String.valueOf(key), number.longValue(), Long::sum);
            }
        }

        // 服务器时间「今天」已投递的企业数量。
        QueryWrapper<ApplicationRecord> todayQuery = new QueryWrapper<>();
        todayQuery.ge("applied_at", today.atStartOfDay()).lt("applied_at", today.plusDays(1).atStartOfDay());
        Long todayCount = applicationMapper.selectCount(todayQuery);

        // 待处理的投递 / 笔试 / 面试：结束时间在 7 天内的事项——
        // 未来的（含进行中）全部展示，已结束的保留 7 天，按起始时间升序。
        QueryWrapper<PendingEvent> pendingQuery = new QueryWrapper<>();
        pendingQuery.in("event_type", DomainConstants.EVENT_TYPES)
                .ge("end_at", LocalDateTime.now().minusDays(PENDING_WINDOW_DAYS))
                .orderByAsc("start_at")
                .last("LIMIT " + PENDING_LIMIT);
        List<PendingEvent> pendingItems = pendingEventMapper.selectList(pendingQuery);

        // 招聘会同样作为待处理事项展示：取同一时间窗口，控制器统一按开始时间排序后合并。
        QueryWrapper<JobFair> fairQuery = new QueryWrapper<>();
        fairQuery.eq("type", JobFair.TYPE_NORMAL)
                .ge("end_at", LocalDateTime.now().minusDays(PENDING_WINDOW_DAYS))
                .orderByAsc("start_at")
                .last("LIMIT " + PENDING_LIMIT);
        List<JobFair> pendingJobFairs = jobFairMapper.selectList(fairQuery);

        return new SummarySnapshot(categoryCounts, todayCount == null ? 0L : todayCount,
                today.toString(), pendingItems, pendingJobFairs);
    }

    @Override
    @Cacheable(cacheNames = CacheNames.CALENDAR, key = "'v3:' + (#month == null ? '' : #month)")
    public CalendarMonthVO calendar(String month) {
        YearMonth yearMonth = parseMonth(month);
        LocalDate firstDay = yearMonth.atDay(1);
        LocalDate lastDay = yearMonth.atEndOfMonth();

        QueryWrapper<PendingEvent> query = new QueryWrapper<>();
        query.ge("start_at", firstDay.atStartOfDay()).lt("start_at", lastDay.plusDays(1).atStartOfDay());
        List<PendingEvent> events = pendingEventMapper.selectList(query);

        Map<String, List<CalendarItemVO>> days = new LinkedHashMap<>();
        for (PendingEvent event : events) {
            LocalDateTime startAt = event.getStartAt();
            if (startAt == null) {
                continue;
            }
            String key = startAt.toLocalDate().toString();
            days.computeIfAbsent(key, ignored -> new ArrayList<>()).add(CalendarItemVO.of(event));
        }

        // 招聘会也进入日历：与待处理事项一样按开始时间归入日期单元格。
        QueryWrapper<JobFair> fairQuery = new QueryWrapper<>();
        fairQuery.eq("type", JobFair.TYPE_NORMAL)
                .ge("start_at", firstDay.atStartOfDay())
                .lt("start_at", lastDay.plusDays(1).atStartOfDay());
        List<JobFair> fairs = jobFairMapper.selectList(fairQuery);
        for (JobFair fair : fairs) {
            LocalDateTime startAt = fair.getStartAt();
            if (startAt == null) {
                continue;
            }
            String key = startAt.toLocalDate().toString();
            days.computeIfAbsent(key, ignored -> new ArrayList<>()).add(CalendarItemVO.of(fair));
        }
        for (List<CalendarItemVO> items : days.values()) {
            items.sort(Comparator.comparing(CalendarItemVO::getStartAt));
        }
        return new CalendarMonthVO(yearMonth.toString(), days);
    }

    @Override
    @Cacheable(cacheNames = CacheNames.DASHBOARD_DAY, key = "'v3:' + #date")
    public CalendarDayVO calendarDay(String date) {
        LocalDate day = parseDate(date);
        QueryWrapper<PendingEvent> query = new QueryWrapper<>();
        query.ge("start_at", day.atStartOfDay()).lt("start_at", day.plusDays(1).atStartOfDay())
                .orderByAsc("start_at");
        List<PendingEvent> events = pendingEventMapper.selectList(query);

        QueryWrapper<JobFair> fairQuery = new QueryWrapper<>();
        fairQuery.eq("type", JobFair.TYPE_NORMAL)
                .ge("start_at", day.atStartOfDay()).lt("start_at", day.plusDays(1).atStartOfDay())
                .orderByAsc("start_at");
        List<JobFair> jobFairs = jobFairMapper.selectList(fairQuery);
        return new CalendarDayVO(day.toString(), new ArrayList<>(events), jobFairs);
    }

    private YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.from(LocalDate.now());
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_MONTH, "月份格式不正确，应为 yyyy-MM");
        }
    }

    private LocalDate parseDate(String date) {
        if (date == null || date.isBlank()) {
            throw BusinessException.badRequest(ErrorCodes.DATE_REQUIRED, "请选择日期");
        }
        try {
            return LocalDate.parse(date.trim());
        } catch (DateTimeParseException exception) {
            throw BusinessException.badRequest(ErrorCodes.INVALID_DATE, "日期格式不正确，应为 yyyy-MM-dd");
        }
    }
}
