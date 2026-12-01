package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.dto.WeeklyGoalDTO;
import com.jobtrack.application.pojo.vo.DailyStatsVO;
import com.jobtrack.application.pojo.vo.EnhancedStatsVO;
import com.jobtrack.application.pojo.vo.FunnelVO;
import com.jobtrack.application.pojo.vo.GoalVO;
import com.jobtrack.application.pojo.vo.StatsVO;
import com.jobtrack.application.service.StatsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @GetMapping
    public Result<StatsVO> stats(@RequestParam(required = false) String from,
                               @RequestParam(required = false) String to,
                               @RequestParam(required = false) Integer year) {
        return Result.success(statsService.stats(from, to, year));
    }

    @GetMapping("/daily")
    public Result<DailyStatsVO> daily(@RequestParam(required = false) String from,
                                    @RequestParam(required = false) String to,
                                    @RequestParam(required = false) Integer year) {
        return Result.success(statsService.daily(from, to, year));
    }

    @GetMapping("/funnel")
    public Result<FunnelVO> funnel(@RequestParam(required = false) String from,
                                 @RequestParam(required = false) String to,
                                 @RequestParam(required = false) Integer year) {
        return Result.success(statsService.funnel(from, to, year));
    }

    @GetMapping("/enhanced")
    public Result<EnhancedStatsVO> enhanced(@RequestParam(required = false) String from,
                                            @RequestParam(required = false) String to,
                                            @RequestParam(required = false) Integer year) {
        return Result.success(statsService.enhanced(from, to, year));
    }

    /** 查询周投递目标；携带 body 时先更新目标再返回最新打卡状态。 */
    @PutMapping("/goal")
    public Result<GoalVO> updateGoal(@Valid @RequestBody(required = false) WeeklyGoalDTO request) {
        return Result.success(statsService.weeklyGoal(request == null ? null : request.getWeeklyGoal()));
    }

    @GetMapping("/goal")
    public Result<GoalVO> goal() {
        return Result.success(statsService.weeklyGoal(null));
    }
}
