import { useEffect, useMemo, useState } from "react";
import { Button, Empty, Segmented, Tag } from "antd";
import { PlusOutlined } from "@ant-design/icons";
import type { PendingEvent, PendingEventState, PendingEventType } from "../api/types";
import { PENDING_EVENT_TYPES } from "../api/types";
import { useI18n } from "../i18n";

const AUTO_SWITCH_MS = 5000;

interface Props {
  pending: PendingEvent[];
  loading?: boolean;
  onDetail: (event: PendingEvent) => void;
  onCreate: () => void;
}

/**
 * 待处理事项列表卡片：待定 / 笔试 / 面试三个页签，
 * 可手动点击切换，也会每隔 5 秒自动轮换，切换时内容自右向左滑入。
 */
export function PendingEventBoard({ pending, loading, onDetail, onCreate }: Props) {
  const { t } = useI18n();
  const [activeType, setActiveType] = useState<PendingEventType>("pending");
  // 无障碍与性能：鼠标悬停 / 键盘聚焦 / 页面不可见 / 用户偏好减少动态效果时暂停自动轮播。
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [pageHidden, setPageHidden] = useState(
    typeof document !== "undefined" && document.visibilityState === "hidden",
  );
  const [reducedMotion, setReducedMotion] = useState(() =>
    typeof window !== "undefined"
      && window.matchMedia("(prefers-reduced-motion: reduce)").matches,
  );

  useEffect(() => {
    const onVisibility = () => setPageHidden(document.visibilityState === "hidden");
    document.addEventListener("visibilitychange", onVisibility);
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");
    const onMotion = (event: MediaQueryListEvent) => setReducedMotion(event.matches);
    media.addEventListener("change", onMotion);
    return () => {
      document.removeEventListener("visibilitychange", onVisibility);
      media.removeEventListener("change", onMotion);
    };
  }, []);

  const items = useMemo(
    () => pending.filter((item) => item.eventType === activeType),
    [pending, activeType],
  );

  const autoPlay = !hovered && !focused && !pageHidden && !reducedMotion;

  useEffect(() => {
    if (!autoPlay) return;
    // 每隔 5 秒自动轮换到下一个类型；手动切换后重置计时。
    const timer = window.setInterval(() => {
      setActiveType((current) => {
        const index = PENDING_EVENT_TYPES.indexOf(current);
        return PENDING_EVENT_TYPES[(index + 1) % PENDING_EVENT_TYPES.length];
      });
    }, AUTO_SWITCH_MS);
    return () => window.clearInterval(timer);
  }, [autoPlay]);

  const switchTo = (value: string | number) => {
    setActiveType(value as PendingEventType);
  };

  const options = PENDING_EVENT_TYPES.map((value) => ({
    value,
    label: `${t(`board.type.${value}`)}（${pending.filter((item) => item.eventType === value).length}）`,
  }));

  return (
    <section
      className="board-card board-pending"
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      onFocus={() => setFocused(true)}
      onBlur={() => setFocused(false)}
    >
      <header className="board-card-head">
        <h3>{t("board.pendingTitle")}</h3>
        <div className="board-card-head-tools">
          <Segmented
            className="board-pending-tabs"
            value={activeType}
            options={options}
            onChange={(value) => switchTo(value as string | number)}
          />
          <Button size="small" icon={<PlusOutlined />} onClick={onCreate}>
            {t("board.addEvent")}
          </Button>
        </div>
      </header>
      <div key={activeType} className="board-pending-list board-slide-in">
        {loading ? null : items.length === 0 ? (
          <Empty
            image={Empty.PRESENTED_IMAGE_SIMPLE}
            description={t("board.pendingEmpty")}
            className="board-pending-empty"
          />
        ) : (
          items.map((item) => <PendingRow key={item.id} item={item} onDetail={onDetail} />)
        )}
      </div>
    </section>
  );
}

function PendingRow({ item, onDetail }: { item: PendingEvent; onDetail: (event: PendingEvent) => void }) {
  const { t } = useI18n();
  return (
    <article className="board-pending-row">
      <button type="button" className="board-company" onClick={() => onDetail(item)}>
        {item.companyName}
      </button>
      <span className="board-time">{formatEventTime(item)}</span>
      <Tag className={`board-tag type-${item.eventType}`}>
        {t(`board.type.${item.eventType}`)}
      </Tag>
      {item.sourceType === "jobFair" && (
        <Tag className="board-tag is-job-fair">{t("nav.jobFairs")}</Tag>
      )}
      {item.state && (
        <Tag className={`board-tag state-${item.state as PendingEventState}`}>
          {t(`board.state.${item.state}`)}
        </Tag>
      )}
    </article>
  );
}

function formatEventTime(item: PendingEvent) {
  const start = item.startAt?.slice(5, 16).replace("T", " ") ?? "";
  const end = item.endAt?.slice(11, 16) ?? "";
  return end ? `${start} ~ ${end}` : start;
}
