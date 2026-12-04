package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.po.PendingEvent;
import com.jobtrack.application.pojo.vo.CalendarDayVO;
import com.jobtrack.application.pojo.vo.CalendarDayDetailVO;
import com.jobtrack.application.pojo.vo.CalendarMonthVO;
import com.jobtrack.application.pojo.vo.DashboardVO;
import com.jobtrack.application.pojo.vo.PendingEventVO;
import com.jobtrack.application.pojo.vo.SummarySnapshot;
import com.jobtrack.application.service.DashboardService;
import com.jobtrack.application.service.PendingEventService;
import com.jobtrack.common.api.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 投递台账仪表盘：概览 + 待处理事项 + 日历，一个接口组装返回。
 */
@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;
    private final PendingEventService pendingEventService;

    /**
     * 仪表盘聚合接口：问候语与服务器时间由服务端计算（不使用客户端时间），
     * 概览与日历来自 Spring Cache，待处理事项的状态在返回前按服务器时间推导。
     */
    @GetMapping("/dashboard")
    public Result<DashboardVO> dashboard(@RequestParam(required = false) String month) {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        SummarySnapshot snapshot = dashboardService.summary(today);
        CalendarMonthVO calendar = dashboardService.calendar(
                month == null || month.isBlank() ? today.format(DateTimeFormatter.ofPattern("yyyy-MM")) : month);

        DashboardVO vo = new DashboardVO();
        vo.setServerTime(now.toString());
        vo.setGreeting(greeting(now.getHour()));
        vo.setToday(today.toString());
        vo.setSummary(new DashboardVO.SummaryPart(snapshot.getCategoryCounts(), snapshot.getTodayCount()));
        List<PendingEventVO> pending = new ArrayList<>();
        for (PendingEvent event : snapshot.getPendingItems()) {
            pending.add(PendingEventVO.of(event, now));
        }
        vo.setPending(pending);
        vo.setCalendar(calendar);
        return Result.success(vo);
    }

    /** 日历单日详情：点击某一天后查看，缓存内容为原始记录，状态按服务器时间推导。 */
    @GetMapping("/dashboard/calendar/{date}")
    public Result<CalendarDayDetailVO> calendarDay(@PathVariable String date) {
        CalendarDayVO day = dashboardService.calendarDay(date);
        LocalDateTime now = LocalDateTime.now();
        List<PendingEventVO> items = new ArrayList<>();
        for (PendingEvent event : day.getItems()) {
            items.add(PendingEventVO.of(event, now));
        }
        return Result.success(new CalendarDayDetailVO(day.getDate(), items));
    }

    @PostMapping("/pending-events")
    public Result<PendingEventVO> createPendingEvent(@Valid @RequestBody PendingEventDTO request) {
        return Result.success(pendingEventService.create(request));
    }

    @GetMapping("/pending-events/{id}")
    public Result<PendingEventVO> pendingEvent(@PathVariable String id) {
        return Result.success(pendingEventService.get(id));
    }

    @PutMapping("/pending-events/{id}")
    public Result<PendingEventVO> updatePendingEvent(@PathVariable String id,
                                             @Valid @RequestBody PendingEventUpdateDTO request) {
        return Result.success(pendingEventService.update(id, request));
    }

    @DeleteMapping("/pending-events/{id}")
    public Result<Map<String, Object>> deletePendingEvent(@PathVariable String id) {
        pendingEventService.delete(id);
        return Result.success(Map.of("deleted", 1));
    }

    /** 服务器时间推导问候：05-11 早上、12-17 中午、其余晚上。 */
    private String greeting(int hour) {
        if (hour >= 5 && hour < 12) {
            return "morning";
        }
        if (hour >= 12 && hour < 18) {
            return "noon";
        }
        return "evening";
    }
}
