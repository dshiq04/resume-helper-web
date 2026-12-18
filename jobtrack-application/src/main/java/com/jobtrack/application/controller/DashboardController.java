package com.jobtrack.application.controller;

import com.jobtrack.application.pojo.dto.PendingEventDTO;
import com.jobtrack.application.pojo.dto.PendingEventUpdateDTO;
import com.jobtrack.application.pojo.po.JobFair;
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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 投递台账仪表盘：概览 + 待处理事项 + 日历，一个接口组装返回。
 */
@Tag(name = "投递仪表盘", description = """
        首页所需的一次性聚合数据：问候语与服务器时间、投递概览、待处理事项清单与月度日历，
        一个接口组装返回，避免前端串行请求。

        同组接口还负责待处理事项（待定 / 笔试 / 面试）的增删改查。
        事项与投递台账联动：「待定」且未关联投递时会自动新建一条正式投递；
        「笔试 / 面试」且关联了投递时会按优先级同步提升投递状态。

        概览与日历来自 Spring Cache，事项状态在返回前按服务器时间实时推导，
        因此所有事项写操作都会清理仪表盘、日历与单日缓存。""")
@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class DashboardController {

    private final DashboardService dashboardService;
    private final PendingEventService pendingEventService;

    /**
     * 仪表盘聚合接口：问候语与服务器时间由服务端计算（不使用客户端时间），
     * 概览与日历来自 Spring Cache，待处理事项的状态在返回前按服务器时间推导。
     */
    @Operation(summary = "查询仪表盘聚合数据", operationId = "getDashboard", description = """
            仪表盘聚合接口：问候语与服务器时间由服务端计算（不使用客户端时间），
            概览与日历来自 Spring Cache，待处理事项的状态在返回前按服务器时间推导。

            返回 serverTime、today、greeting（05-11 为 morning、12-17 为 noon、其余 evening）、
            summary（各招聘类型投递数与今日投递数）、pending（事项清单，已合并招聘会）与
            calendar（指定月份日历，已合并招聘会）。前端一切时间判断以 serverTime 为准，
            避免客户端时钟偏差导致「即将开始」计算错误。""")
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
        // 招聘会作为待处理事项一并展示：归入「待定」页签，并按开始时间与手工事项统一排序。
        // 兼容旧版本缓存快照（该字段为 null），避免发布后短期命中旧缓存直接报错。
        if (snapshot.getPendingJobFairs() != null) {
            for (JobFair fair : snapshot.getPendingJobFairs()) {
                pending.add(PendingEventVO.ofJobFair(fair, now));
            }
        }
        pending.sort(Comparator.comparing(PendingEventVO::getStartAt,
                Comparator.nullsLast(Comparator.naturalOrder())));
        if (pending.size() > 50) {
            pending = new ArrayList<>(pending.subList(0, 50));
        }
        vo.setPending(pending);
        vo.setCalendar(calendar);
        return Result.success(vo);
    }

    /** 日历单日详情：点击某一天后查看，缓存内容为原始记录，状态按服务器时间推导。 */
    @Operation(summary = "查询日历单日详情", operationId = "getCalendarDay", description = """
            日历单日详情：点击某一天后查看，缓存内容为原始记录，状态按服务器时间推导。
            date 为 yyyy-MM-dd；缓存命中后仍在返回前重算每个事项的
            notStarted / comingSoon / ongoing / ended，保证跨天访问不会滞后。""")
    @GetMapping("/dashboard/calendar/{date}")
    public Result<CalendarDayDetailVO> calendarDay(
            @Parameter(description = "日期，格式 yyyy-MM-dd", required = true, example = "2026-12-10")
            @PathVariable String date) {
        CalendarDayVO day = dashboardService.calendarDay(date);
        LocalDateTime now = LocalDateTime.now();
        List<PendingEventVO> items = new ArrayList<>();
        for (PendingEvent event : day.getItems()) {
            items.add(PendingEventVO.of(event, now));
        }
        if (day.getJobFairs() != null) {
            for (JobFair fair : day.getJobFairs()) {
                items.add(PendingEventVO.ofJobFair(fair, now));
            }
        }
        items.sort(Comparator.comparing(PendingEventVO::getStartAt,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return Result.success(new CalendarDayDetailVO(day.getDate(), items));
    }

    @Operation(summary = "新增待处理事项", operationId = "createPendingEvent", description = """
            新增待处理事项。requestId 必填用于幂等，重复提交返回 409；
            eventType 取 pending 待定 / written 笔试 / interview 面试；终止时间必须晚于起始时间。

            联动规则：类型为「待定」且未通过联想选择已有投递时，会通过消息队列自动新建一条
            正式投递（类型按起始月份推断、状态 pending、年度取起始年）；若检测到该企业已存在
            待定投递或待定事项则拒绝插入，避免重复待定。已关联投递时直接复用，绝不重复建记录。
            类型为「笔试 / 面试」且携带 applicationId 时，按状态优先级提升投递状态并为每一轮
            写入独立时间线节点（多轮笔试 / 面试按时间顺序展示），响应中 applicationSynced=true 供前端提示。
            投递同步失败会整体回滚本次新增。""")
    @PostMapping("/pending-events")
    public Result<PendingEventVO> createPendingEvent(
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody PendingEventDTO request) {
        return Result.success(pendingEventService.create(request, requestId));
    }

    @Operation(summary = "查询待处理事项详情", operationId = "getPendingEvent", description = """
            按事项编号读取单个事项，状态依据服务器当前时间推导；编号非法返回 400，不存在返回 404。""")
    @GetMapping("/pending-events/{id}")
    public Result<PendingEventVO> pendingEvent(
            @Parameter(description = "待处理事项编号", required = true)
            @PathVariable String id) {
        return Result.success(pendingEventService.get(id));
    }

    @Operation(summary = "修改待处理事项", operationId = "updatePendingEvent", description = """
            修改事项的标题、类型、起止时间、链接、备注与关联投递。终止时间必须晚于起始时间，
            事项不存在返回 404，更新条数不符返回 500 并回滚。
            修改后同样按类型联动同步投递状态，并清理仪表盘与日历缓存。""")
    @PutMapping("/pending-events/{id}")
    public Result<PendingEventVO> updatePendingEvent(
            @Parameter(description = "待处理事项编号", required = true)
            @PathVariable String id,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId,
            @Valid @RequestBody PendingEventUpdateDTO request) {
        return Result.success(pendingEventService.update(id, request, requestId));
    }

    @Operation(summary = "删除待处理事项", operationId = "deletePendingEvent", description = """
            删除一条待处理事项（不影响已联动生成的投递记录），删除条数不符时返回 500 并回滚；
            成功后清理仪表盘、日历与单日缓存，返回 deleted=1。""")
    @DeleteMapping("/pending-events/{id}")
    public Result<Map<String, Object>> deletePendingEvent(
            @Parameter(description = "待处理事项编号", required = true)
            @PathVariable String id,
            @RequestHeader(value = "X-Request-Id", required = false) String requestId) {
        pendingEventService.delete(id, requestId);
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
