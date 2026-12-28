import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { App as AntdApp, Button, DatePicker, InputNumber, Modal, Select, Skeleton } from "antd";
import { AimOutlined, DownloadOutlined } from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import ReactECharts from "echarts-for-react";
import { toPng } from "html-to-image";
import { applicationApi } from "../api/applications";
import { statsApiFor } from "../api/stats";
import type { DailyStat, EnhancedStats, FunnelStats, Stats, Status } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatsCards } from "../components/StatsCards";
import { useI18n } from "../i18n";
import { useAppSelector } from "../store/hooks";
import { errorMessage } from "../utils/errors";

const STATUS_COLORS: Record<Status, string> = {
  pending: "#9aa39b",
  screening: "#c8a24a",
  written: "#4f7fa8",
  interview: "#6b7fc4",
  offer: "#2f7d52",
  rejected: "#b23b32",
};

/** 分类饼图配色：固定在模块作用域，避免每次渲染生成新数组导致 useMemo 失效。 */
const CATEGORY_PALETTE = ["#4f46e5", "#8b5cf6", "#0ea5e9", "#f59e0b", "#10b981", "#ef4444"];

function quarterStart() {
  const now = dayjs();
  return now.month(Math.floor(now.month() / 3) * 3).startOf("month");
}

export function StatisticsPage({ adminUserId }: { adminUserId?: string } = {}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const api = useMemo(() => statsApiFor(adminUserId), [adminUserId]);
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const [years, setYears] = useState<number[]>([]);
  const [year, setYear] = useState<number | "all">("all");
  const [range, setRange] = useState<[Dayjs, Dayjs] | null>(null);
  const [stats, setStats] = useState<Stats | null>(null);
  const [funnel, setFunnel] = useState<FunnelStats | null>(null);
  const [daily, setDaily] = useState<DailyStat[]>([]);
  const [enhanced, setEnhanced] = useState<EnhancedStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);
  const [goalOpen, setGoalOpen] = useState(false);
  const [goalValue, setGoalValue] = useState(0);
  const [goalSaving, setGoalSaving] = useState(false);
  const captureRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    void applicationApi
      .years(adminUserId)
      .then((result) => setYears(result.items))
      .catch(() => setYears([]));
  }, [adminUserId]);

  const query = useMemo(() => {
    if (range) {
      return {
        // 统一发送本地墙上时间，与仪表盘/列表日期范围语义一致。
        from: range[0].startOf("day").format("YYYY-MM-DD HH:mm:ss"),
        to: range[1].endOf("day").format("YYYY-MM-DD HH:mm:ss"),
      };
    }
    if (year !== "all") {
      return { year };
    }
    return undefined;
  }, [range, year]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [statsResult, dailyResult, funnelResult, enhancedResult] = await Promise.all([
        api.overview(query),
        api.daily(query),
        api.funnel(query),
        api.enhanced(query),
      ]);
      setStats(statsResult);
      setDaily(dailyResult.daily);
      setFunnel(funnelResult);
      setEnhanced(enhancedResult);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [api, message, query]);

  useEffect(() => {
    void load();
  }, [load]);

  const openGoalModal = () => {
    setGoalValue(enhanced?.goal.weeklyTarget ?? 0);
    setGoalOpen(true);
  };

  const saveGoal = async () => {
    setGoalSaving(true);
    try {
      const goal = await api.updateGoal(goalValue ?? 0);
      setEnhanced((previous) =>
        previous ? { ...previous, goal } : previous,
      );
      setGoalOpen(false);
      message.success(t("goal.saved"));
      // 仪表盘上的目标卡片依赖 overview 统计，重新拉取一次。
      const overview = await api.overview(query);
      setStats(overview);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setGoalSaving(false);
    }
  };

  const dark = themeMode === "dark";
  const axisColor = dark ? "#8f9a93" : "#7a817a";
  const splitColor = dark ? "#242d29" : "#ece5d8";

  const yearList = useMemo(() => {
    const current = new Date().getFullYear();
    return Array.from(new Set([current, ...years, ...Object.keys(stats?.byYear ?? {}).map(Number)]))
      .filter((item) => Number.isFinite(item))
      .sort((left, right) => right - left);
  }, [stats?.byYear, years]);

  const calendarYear = year === "all" ? new Date().getFullYear() : year;

  const trendOption = useMemo(() => {
    const dates = Array.from(new Set(daily.map((item) => item.date))).sort();
    const categories = ["spring", "autumn", "internship", "social"];
    const labels: Record<string, string> = {
      spring: t("category.spring"),
      autumn: t("category.autumn"),
      internship: t("category.internship"),
      social: t("category.social"),
    };
    const series = categories.map((category, index) => ({
      name: labels[category],
      type: "line",
      smooth: true,
      symbol: "none",
      stack: "total",
      areaStyle: { opacity: 0.16 },
      lineStyle: { width: 1.6 },
      itemStyle: { color: CATEGORY_PALETTE[index % CATEGORY_PALETTE.length] },
      data: dates.map(
        (date) =>
          daily.find((item) => item.date === date && item.category === category)?.count ?? 0,
      ),
    }));
    return {
      tooltip: { trigger: "axis" },
      legend: { bottom: 0, textStyle: { color: axisColor }, itemWidth: 12, itemHeight: 8 },
      grid: { left: 40, right: 20, top: 20, bottom: 42 },
      xAxis: {
        type: "category",
        data: dates,
        boundaryGap: false,
        axisLine: { lineStyle: { color: splitColor } },
        axisLabel: { color: axisColor, fontSize: 11 },
      },
      yAxis: {
        type: "value",
        minInterval: 1,
        axisLabel: { color: axisColor, fontSize: 11 },
        splitLine: { lineStyle: { color: splitColor } },
      },
      series,
    };
  }, [axisColor, daily, splitColor, t]);

  const statusOption = useMemo(() => {
    const statuses: Status[] = ["screening", "written", "interview", "pending", "offer", "rejected"];
    return {
      tooltip: { trigger: "item" },
      legend: {
        bottom: 0,
        textStyle: { color: axisColor, fontSize: 11 },
        itemWidth: 10,
        itemHeight: 8,
      },
      series: [
        {
          type: "pie",
          radius: ["52%", "74%"],
          center: ["50%", "44%"],
          itemStyle: { borderColor: dark ? "#19201d" : "#fffdf8", borderWidth: 2 },
          label: { show: false },
          data: statuses.map((status) => ({
            name: t(`status.${status}`),
            value: stats?.byStatus?.[status] ?? 0,
            itemStyle: { color: STATUS_COLORS[status] },
          })),
        },
      ],
    };
  }, [axisColor, dark, stats?.byStatus, t]);

  const funnelOption = useMemo(() => {
    const stages = funnel?.stages ?? [];
    return {
      tooltip: {
        trigger: "axis",
        // ECharts 回调参数类型由图表库定义，这里只读取已知字段。
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        formatter: (params: any) => {
          const item = params?.[0];
          return item ? `${item.name}<br/>${item.value} · ${item.data.conversion}%` : "";
        },
      },
      grid: { left: 76, right: 40, top: 16, bottom: 20 },
      xAxis: {
        type: "value",
        axisLabel: { color: axisColor, fontSize: 11 },
        splitLine: { lineStyle: { color: splitColor } },
      },
      yAxis: {
        type: "category",
        inverse: true,
        data: stages.map((stage) => (stage.key === "applied" ? t("dash.total") : t(`status.${stage.key}`))),
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: axisColor, fontSize: 11 },
      },
      series: [
        {
          type: "bar",
          barWidth: 14,
          itemStyle: { color: "#4f46e5", borderRadius: [0, 3, 3, 0] },
          label: {
            show: true,
            position: "right",
            color: axisColor,
            fontSize: 11,
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            formatter: (params: any) => `${params.value}`,
          },
          data: stages.map((stage) => ({ value: stage.count, conversion: stage.conversion })),
        },
      ],
    };
  }, [axisColor, funnel?.stages, splitColor, t]);

  const companyOption = useMemo(() => {
    const companies = (funnel?.companies ?? []).slice(0, 8).reverse();
    return {
      tooltip: { trigger: "axis" },
      legend: { bottom: 0, textStyle: { color: axisColor }, itemWidth: 10, itemHeight: 8 },
      grid: { left: 90, right: 20, top: 16, bottom: 42 },
      xAxis: {
        type: "value",
        minInterval: 1,
        axisLabel: { color: axisColor, fontSize: 11 },
        splitLine: { lineStyle: { color: splitColor } },
      },
      yAxis: {
        type: "category",
        data: companies.map((item) => item.company),
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: axisColor, fontSize: 11, width: 80, overflow: "truncate" },
      },
      series: [
        {
          name: t("status.interview"),
          type: "bar",
          barWidth: 8,
          itemStyle: { color: "#f59e0b", borderRadius: [0, 2, 2, 0] },
          data: companies.map((item) => item.interviews),
        },
        {
          name: t("status.offer"),
          type: "bar",
          barWidth: 8,
          itemStyle: { color: "#4f46e5", borderRadius: [0, 2, 2, 0] },
          data: companies.map((item) => item.offers),
        },
      ],
    };
  }, [axisColor, funnel?.companies, splitColor, t]);

  const channelOption = useMemo(() => {
    const channels = (enhanced?.channels ?? []).slice(0, 8).reverse();
    return {
      tooltip: { trigger: "axis" },
      legend: { bottom: 0, textStyle: { color: axisColor }, itemWidth: 10, itemHeight: 8 },
      grid: { left: 80, right: 20, top: 16, bottom: 42 },
      xAxis: {
        type: "value",
        minInterval: 1,
        axisLabel: { color: axisColor, fontSize: 11 },
        splitLine: { lineStyle: { color: splitColor } },
      },
      yAxis: {
        type: "category",
        data: channels.map((item) => item.channel),
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: axisColor, fontSize: 11, width: 70, overflow: "truncate" },
      },
      series: [
        {
          name: t("dash.total"),
          type: "bar",
          barWidth: 8,
          itemStyle: { color: "#8b5cf6", borderRadius: [0, 2, 2, 0] },
          data: channels.map((item) => item.total),
        },
        {
          name: t("status.interview"),
          type: "bar",
          barWidth: 8,
          itemStyle: { color: "#f59e0b", borderRadius: [0, 2, 2, 0] },
          data: channels.map((item) => item.interviews),
        },
        {
          name: t("status.offer"),
          type: "bar",
          barWidth: 8,
          itemStyle: { color: "#4f46e5", borderRadius: [0, 2, 2, 0] },
          data: channels.map((item) => item.offers),
        },
      ],
    };
  }, [axisColor, enhanced?.channels, splitColor, t]);

  const distributionOption = (data: Record<string, number>, color: string) => {
    const entries = Object.entries(data).slice(0, 8).reverse();
    return {
      tooltip: { trigger: "axis" },
      grid: { left: 76, right: 30, top: 10, bottom: 16 },
      xAxis: {
        type: "value",
        minInterval: 1,
        axisLabel: { color: axisColor, fontSize: 11 },
        splitLine: { lineStyle: { color: splitColor } },
      },
      yAxis: {
        type: "category",
        data: entries.map(([key]) => key),
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: axisColor, fontSize: 11, width: 66, overflow: "truncate" },
      },
      series: [
        {
          type: "bar",
          barWidth: 10,
          itemStyle: { color, borderRadius: [0, 2, 2, 0] },
          label: { show: true, position: "right", color: axisColor, fontSize: 10 },
          data: entries.map(([, value]) => value),
        },
      ],
    };
  };

  const cohortOption = useMemo(() => {
    const cohorts = enhanced?.cohorts ?? [];
    const labels = cohorts.map(
      (item) => `${item.year} ${t(`category.${item.category}`)}`,
    );
    return {
      tooltip: {
        trigger: "axis",
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        formatter: (params: any) => {
          // eslint-disable-next-line @typescript-eslint/no-explicit-any
          const total = params?.find((item: any) => item.seriesIndex === 0);
          // eslint-disable-next-line @typescript-eslint/no-explicit-any
          const rate = params?.find((item: any) => item.seriesIndex === 1);
          if (!total) return "";
          let text = `${total.name}<br/>${total.seriesName}: ${total.value}`;
          if (rate) text += `<br/>${rate.seriesName}: ${rate.value}%`;
          return text;
        },
      },
      legend: { bottom: 0, textStyle: { color: axisColor }, itemWidth: 10, itemHeight: 8 },
      grid: { left: 40, right: 40, top: 20, bottom: 42 },
      xAxis: {
        type: "category",
        data: labels,
        axisLabel: { color: axisColor, fontSize: 10, interval: 0, rotate: 30 },
      },
      yAxis: [
        {
          type: "value",
          minInterval: 1,
          axisLabel: { color: axisColor, fontSize: 11 },
          splitLine: { lineStyle: { color: splitColor } },
        },
        {
          type: "value",
          max: 100,
          axisLabel: { color: axisColor, fontSize: 11, formatter: "{value}%" },
          splitLine: { show: false },
        },
      ],
      series: [
        {
          name: t("dash.total"),
          type: "bar",
          barWidth: 12,
          itemStyle: { color: "#0ea5e9", borderRadius: [3, 3, 0, 0] },
          data: cohorts.map((item) => item.total),
        },
        {
          name: t("stats.interviewRate"),
          type: "line",
          yAxisIndex: 1,
          smooth: true,
          symbol: "circle",
          symbolSize: 6,
          lineStyle: { width: 1.6 },
          itemStyle: { color: "#f59e0b" },
          data: cohorts.map((item) => item.interviewRate),
        },
      ],
    };
  }, [axisColor, enhanced?.cohorts, splitColor, t]);

  const calendarOption = useMemo(() => {
    const totals = new Map<string, number>();
    for (const item of daily) {
      if (!item.date.startsWith(String(calendarYear))) continue;
      totals.set(item.date, (totals.get(item.date) ?? 0) + item.count);
    }
    const data = Array.from(totals.entries());
    const max = Math.max(1, ...data.map(([, count]) => count));
    return {
      tooltip: {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        formatter: (params: any) => `${params.value?.[0]} · ${params.value?.[1]}`,
      },
      visualMap: {
        min: 0,
        max,
        show: false,
        inRange: { color: ["#ece6d8", "#11604f"] },
      },
      calendar: {
        top: 30,
        left: 44,
        right: 16,
        bottom: 10,
        cellSize: ["auto", 14],
        range: String(calendarYear),
        splitLine: {
          lineStyle: { color: dark ? "#3b404d" : "#d5d8e4", width: 1 },
        },
        itemStyle: {
          color: "transparent",
          borderWidth: 1,
          borderColor: dark ? "#333845" : "#dcdfe9",
        },
        dayLabel: { color: axisColor, fontSize: 10 },
        monthLabel: { color: axisColor, fontSize: 11 },
        yearLabel: { show: false },
      },
      series: [
        {
          type: "heatmap",
          coordinateSystem: "calendar",
          data,
        },
      ],
    };
  }, [axisColor, calendarYear, daily, dark]);

  /**
   * 导出统计图片：使用 html-to-image（SVG foreignObject 渲染）。
   *
   * <p>html2canvas 不支持 color-mix() 等现代 CSS 与 Grid 布局，
   * 会直接抛错或整版错乱；html-to-image 交给浏览器本身渲染，
   * ECharts 画布会自动转为内嵌图片。</p>
   */
  const exportImage = async () => {
    if (!captureRef.current || exporting) return;
    setExporting(true);
    try {
      const dataUrl = await toPng(captureRef.current, {
        backgroundColor: dark ? "#111614" : "#f4f1e9",
        pixelRatio: Math.max(2, window.devicePixelRatio || 1),
        cacheBust: true,
      });
      const link = document.createElement("a");
      link.download = `jobtrack-stats-${dayjs().format("YYYYMMDD-HHmm")}.png`;
      link.href = dataUrl;
      link.click();
    } catch {
      message.error(t("stats.exportFailed"));
    } finally {
      setExporting(false);
    }
  };

  const statActions = (
    <div className="head-actions">
      <Select
        className="toolbar-select"
        value={year}
        onChange={(value) => {
          setYear(value);
          setRange(null);
        }}
        options={[
          { value: "all", label: t("common.allYears") },
          ...yearList.map((value) => ({ value, label: `${value}` })),
        ]}
      />
      <DatePicker.RangePicker
        value={range}
        onChange={(value) => {
          if (value?.[0] && value?.[1]) {
            setRange([value[0], value[1]]);
            setYear("all");
          } else {
            setRange(null);
          }
        }}
        presets={[
          { label: t("stats.thisMonth"), value: [dayjs().startOf("month"), dayjs().endOf("month")] },
          { label: t("stats.thisQuarter"), value: [quarterStart(), dayjs().endOf("day")] },
          { label: t("stats.thisYear"), value: [dayjs().startOf("year"), dayjs().endOf("year")] },
        ]}
      />
      <Button icon={<AimOutlined />} onClick={openGoalModal}>
        {t("goal.title")}
      </Button>
      <Button icon={<DownloadOutlined />} loading={exporting} onClick={() => void exportImage()}>
        {t("stats.export")}
      </Button>
    </div>
  );

  return (
    <>
      {adminUserId ? (
        <div className="admin-embedded-actions">{statActions}</div>
      ) : (
        <PageHeader
          eyebrow={t("nav.statistics")}
          title={t("stats.title")}
          subtitle={t("stats.subtitle")}
          actions={statActions}
        />
      )}

      <div ref={captureRef} className="stats-capture">
        <StatsCards stats={stats} category="all" showStuck={false} />

        {stats?.stuckScreening && stats.stuckScreening.count > 0 && (
          <div className="stuck-banner">
            <strong>{t("stats.stuckTitle")}</strong>
            <span>
              {t("stats.stuckBody", {
                count: stats.stuckScreening.count,
                avg: stats.stuckScreening.averageDays,
                max: stats.stuckScreening.maxDays,
              })}
            </span>
          </div>
        )}

        {enhanced?.goal && (
          <div className="stuck-banner">
            <strong>{t("goal.title")}</strong>
            <span>
              {enhanced.goal.weeklyTarget > 0
                ? t("goal.summary", {
                    count: enhanced.goal.thisWeek,
                    target: enhanced.goal.weeklyTarget,
                    rate: enhanced.goal.completionRate,
                    streak: enhanced.goal.streakWeeks,
                  })
                : t("goal.notSet")}
            </span>
          </div>
        )}

        {loading ? (
          <div className="chart-grid">
            <Skeleton active className="chart-card span-2" />
            <Skeleton active className="chart-card" />
            <Skeleton active className="chart-card" />
          </div>
        ) : (
          <div className="chart-grid">
            <section className="chart-card span-2">
              <div className="panel-title-row">
                <h2>{t("stats.trend")}</h2>
                <span className="panel-hint">{t("stats.trendHint")}</span>
              </div>
              <ReactECharts option={trendOption} style={{ height: 300 }} notMerge />
            </section>

            <section className="chart-card">
              <div className="panel-title-row">
                <h2>{t("stats.statusDist")}</h2>
              </div>
              <ReactECharts option={statusOption} style={{ height: 300 }} notMerge />
            </section>

            <section className="chart-card">
              <div className="panel-title-row">
                <h2>{t("stats.funnel")}</h2>
                <span className="panel-hint">
                  {t("stats.avgInterview", { days: funnel?.averageDaysToInterview ?? 0 })}
                </span>
              </div>
              <ReactECharts option={funnelOption} style={{ height: 300 }} notMerge />
            </section>

            <section className="chart-card span-2">
              <div className="panel-title-row">
                <h2>{t("stats.company")}</h2>
                <span className="panel-hint">
                  {t("stats.avgOffer", { days: funnel?.averageInterviewToOffer ?? 0 })}
                </span>
              </div>
              <ReactECharts option={companyOption} style={{ height: 300 }} notMerge />
            </section>

            <section className="chart-card span-2">
              <div className="panel-title-row">
                <h2>{t("stats.channel")}</h2>
                <span className="panel-hint">{t("stats.channelHint")}</span>
              </div>
              <ReactECharts option={channelOption} style={{ height: 300 }} notMerge />
            </section>

            <section className="chart-card span-2">
              <div className="panel-title-row">
                <h2>{t("stats.cohort")}</h2>
                <span className="panel-hint">{t("stats.cohortHint")}</span>
              </div>
              <ReactECharts option={cohortOption} style={{ height: 300 }} notMerge />
            </section>

            <section className="chart-card">
              <div className="panel-title-row">
                <h2>{t("stats.cycle")}</h2>
                <span className="panel-hint">{t("stats.cycleHint")}</span>
              </div>
              <div className="cycle-metrics">
                <div className="cycle-item">
                  <span>{t("stats.appliedToInterview")}</span>
                  <strong>
                    {t("stats.daysAvg", { days: enhanced?.cycle.appliedToInterview ?? 0 })}
                  </strong>
                </div>
                <div className="cycle-item">
                  <span>{t("stats.interviewToOffer")}</span>
                  <strong>
                    {t("stats.daysAvg", { days: enhanced?.cycle.interviewToOffer ?? 0 })}
                  </strong>
                </div>
                <div className="cycle-item">
                  <span>{t("stats.appliedToOffer")}</span>
                  <strong>
                    {t("stats.daysAvg", { days: enhanced?.cycle.appliedToOffer ?? 0 })}
                  </strong>
                </div>
              </div>
            </section>

            <section className="chart-card">
              <div className="panel-title-row">
                <h2>{t("stats.distCity")}</h2>
              </div>
              <ReactECharts
                option={distributionOption(enhanced?.byCity ?? {}, "#0ea5e9")}
                style={{ height: 260 }}
                notMerge
              />
            </section>

            <section className="chart-card">
              <div className="panel-title-row">
                <h2>{t("stats.distPosition")}</h2>
              </div>
              <ReactECharts
                option={distributionOption(enhanced?.byPosition ?? {}, "#8b5cf6")}
                style={{ height: 260 }}
                notMerge
              />
            </section>

            <section className="chart-card">
              <div className="panel-title-row">
                <h2>{t("stats.distSalary")}</h2>
              </div>
              <ReactECharts
                option={distributionOption(enhanced?.bySalary ?? {}, "#f59e0b")}
                style={{ height: 260 }}
                notMerge
              />
            </section>

            <section className="chart-card span-2">
              <div className="panel-title-row">
                <h2>{t("stats.calendar")}</h2>
                <span className="panel-hint">{calendarYear}</span>
              </div>
              <ReactECharts option={calendarOption} style={{ height: 240 }} notMerge />
            </section>
          </div>
        )}
      </div>

      <Modal
        open={goalOpen}
        title={t("goal.modalTitle")}
        onCancel={() => setGoalOpen(false)}
        onOk={() => void saveGoal()}
        okText={t("common.save")}
        cancelText={t("common.cancel")}
        confirmLoading={goalSaving}
      >
        <p className="muted">{t("goal.modalHint")}</p>
        <InputNumber
          min={0}
          max={500}
          value={goalValue}
          onChange={(value) => setGoalValue(Number(value) || 0)}
          style={{ width: "100%" }}
          addonAfter={t("goal.perWeek")}
        />
      </Modal>
    </>
  );
}
