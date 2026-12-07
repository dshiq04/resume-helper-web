package com.jobtrack.application.controller;

import com.jobtrack.common.api.Result;

import com.jobtrack.application.pojo.dto.WeeklyGoalDTO;
import com.jobtrack.application.pojo.vo.DailyStatsVO;
import com.jobtrack.application.pojo.vo.EnhancedStatsVO;
import com.jobtrack.application.pojo.vo.FunnelVO;
import com.jobtrack.application.pojo.vo.GoalVO;
import com.jobtrack.application.pojo.vo.StatsVO;
import com.jobtrack.application.service.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 投递统计分析。
 */
@Tag(name = "统计分析", description = """
        统计页与仪表盘所需的全部聚合口径：概览计数、按天趋势、阶段转化漏斗与公司对比、
        增强分析（渠道转化、城市/岗位/薪资分布、周期指标、连续打卡、届别对比）以及周投递目标。

        时间筛选规则统一：from / to 与 year 互斥——只有两者都未传时 year 才生效（按 apply_year 过滤）；
        自定义区间按投递时间过滤，年度取值需在 2000-2100 之间，否则返回 400。
        按天趋势与漏斗结果走 Spring Cache，概览与增强分析因含「当前时间派生值」每次实时计算。""")
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-jwt")
public class StatsController {

    private final StatsService statsService;

    @Operation(summary = "查询统计概览", operationId = "getStats", description = """
            累计投递、推进中、面试中、Offer 四项概览，附带状态分布、各招聘类型占比、
            初筛卡住清单等。因「停留天数」依赖当前时间，本接口不做长 TTL 缓存，每次实时计算。""")
    @GetMapping
    public Result<StatsVO> stats(
            @Parameter(description = "起始投递时间（含）：yyyy-MM-dd 或 ISO 日期时间", example = "2026-09-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "结束投递时间（含）：不得早于 from", example = "2026-12-31")
            @RequestParam(required = false) String to,
            @Parameter(description = "按投递年度筛选，2000-2100；传了 from / to 时该参数被忽略",
                    example = "2027")
            @RequestParam(required = false) Integer year) {
        return Result.success(statsService.stats(from, to, year));
    }

    @Operation(summary = "查询按天投递趋势", operationId = "getDailyStats", description = """
            按投递日期聚合的日历热力数据：每天一条记录，用于趋势折线图与投递日历热力图。
            结果按筛选条件缓存，投递写操作后立即失效。""")
    @GetMapping("/daily")
    public Result<DailyStatsVO> daily(
            @Parameter(description = "起始投递时间（含）", example = "2026-09-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "结束投递时间（含）", example = "2026-12-31")
            @RequestParam(required = false) String to,
            @Parameter(description = "按投递年度筛选，传了 from / to 时被忽略", example = "2027")
            @RequestParam(required = false) Integer year) {
        return Result.success(statsService.daily(from, to, year));
    }

    @Operation(summary = "查询阶段转化漏斗", operationId = "getFunnel", description = """
            初筛 → 笔试 → 面试 → Offer 的转化漏斗，以及各公司的面试/Offer 对比排行，
            用于判断「哪家公司容易进面试」与「卡在哪个阶段」。结果走缓存。""")
    @GetMapping("/funnel")
    public Result<FunnelVO> funnel(
            @Parameter(description = "起始投递时间（含）", example = "2026-09-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "结束投递时间（含）", example = "2026-12-31")
            @RequestParam(required = false) String to,
            @Parameter(description = "按投递年度筛选，传了 from / to 时被忽略", example = "2027")
            @RequestParam(required = false) Integer year) {
        return Result.success(statsService.funnel(from, to, year));
    }

    @Operation(summary = "查询增强统计", operationId = "getEnhancedStats", description = """
            统计增强分析：渠道转化率、城市 / 岗位 / 薪资分布、周月季度周期指标、
            周目标完成度与连续打卡、届别（年度 × 招聘类型）对比。
            含基于当前时间的派生值，因此不做长 TTL 缓存。""")
    @GetMapping("/enhanced")
    public Result<EnhancedStatsVO> enhanced(
            @Parameter(description = "起始投递时间（含）", example = "2026-01-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "结束投递时间（含）", example = "2026-12-31")
            @RequestParam(required = false) String to,
            @Parameter(description = "按投递年度筛选，传了 from / to 时被忽略", example = "2027")
            @RequestParam(required = false) Integer year) {
        return Result.success(statsService.enhanced(from, to, year));
    }

    @Operation(summary = "设置并查询周投递目标", operationId = "saveWeeklyGoal", description = """
            查询周投递目标；携带 body 时先更新目标再返回最新打卡状态。
            目标值 0 表示清除目标；设置持久化在租户设置表（键 stats.weeklyGoal），
            响应同时给出本周已投递数、剩余天数与连续达成周数。""")
    @PutMapping("/goal")
    public Result<GoalVO> updateGoal(
            @Parameter(description = "周投递目标；请求体可为空，为空等价于只查询")
            @Valid @RequestBody(required = false) WeeklyGoalDTO request) {
        return Result.success(statsService.weeklyGoal(request == null ? null : request.getWeeklyGoal()));
    }

    @Operation(summary = "查询周投递目标", operationId = "getWeeklyGoal", description = """
            只读查询当前周目标与本周打卡进度，不修改任何设置。""")
    @GetMapping("/goal")
    public Result<GoalVO> goal() {
        return Result.success(statsService.weeklyGoal(null));
    }
}
