import { Calendar, Tag } from "antd";
import type { Dayjs } from "dayjs";
import dayjs from "dayjs";
import type { CalendarItem, DashboardCalendar } from "../api/types";
import { useI18n } from "../i18n";

interface Props {
  calendar: DashboardCalendar | null;
  loading?: boolean;
  onSelectDate: (date: string) => void;
  onMonthChange: (month: string) => void;
}

/** 日历卡片：通知事项日历，单元格内按类型渲染颜色与事务内容，底部注明颜色含义。 */
export function CalendarBoard({ calendar, loading, onSelectDate, onMonthChange }: Props) {
  const { t } = useI18n();

  const cellRender = (current: Dayjs) => {
    const key = current.format("YYYY-MM-DD");
    const items = calendar?.days?.[key] ?? [];
    if (items.length === 0) {
      return null;
    }
    const shown = items.slice(0, 2);
    return (
      <div className="board-calendar-cells">
        {shown.map((item) => (
          <div key={item.id} className={`board-calendar-item type-${item.eventType}`}>
            {item.companyName}
          </div>
        ))}
        {items.length > shown.length && (
          <div className="board-calendar-item is-more">
            {t("board.moreEvents", { count: items.length - shown.length })}
          </div>
        )}
      </div>
    );
  };

  return (
    <section className={`board-card board-calendar-card${loading ? " is-loading" : ""}`}>
      <header className="board-card-head">
        <h3>{t("board.calendarTitle")}</h3>
      </header>
      <Calendar
        fullscreen={false}
        cellRender={cellRender}
        onSelect={(date, info) => {
          // 仅点击日期单元格时打开当日详情；年 / 月下拉框的选择（source 为 year / month）
          // 也会触发 onSelect，这里忽略，避免切换年月时误弹当日详情。
          if (info.source === "date") {
            onSelectDate(date.format("YYYY-MM-DD"));
          }
        }}
        onPanelChange={(date: Dayjs) => onMonthChange(date.format("YYYY-MM"))}
      />
      <footer className="board-calendar-legend">
        <span className="board-legend-label">{t("board.legend")}</span>
        {(["pending", "written", "interview"] as const).map((type) => (
          <span key={type} className="board-legend-item">
            <i className={`board-dot type-${type}`} />
            <Tag className={`board-tag type-${type}`}>{t(`board.type.${type}`)}</Tag>
          </span>
        ))}
      </footer>
    </section>
  );
}

/** 由月视图数据取某一天的事项（供点击日详情前的占位使用）。 */
export function itemsForDate(calendar: DashboardCalendar | null, date: string): CalendarItem[] {
  return calendar?.days?.[date] ?? [];
}

export function currentMonth(): string {
  return dayjs().format("YYYY-MM");
}
