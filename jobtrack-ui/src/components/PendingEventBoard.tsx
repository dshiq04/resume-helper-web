import { useEffect, useMemo, useRef, useState } from "react";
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
  const timerRef = useRef<number | null>(null);

  const items = useMemo(
    () => pending.filter((item) => item.eventType === activeType),
    [pending, activeType],
  );

  useEffect(() => {
    // 每隔 5 秒自动轮换到下一个类型；手动切换后重置计时。
    timerRef.current = window.setInterval(() => {
      setActiveType((current) => {
        const index = PENDING_EVENT_TYPES.indexOf(current);
        return PENDING_EVENT_TYPES[(index + 1) % PENDING_EVENT_TYPES.length];
      });
    }, AUTO_SWITCH_MS);
    return () => {
      if (timerRef.current !== null) {
        window.clearInterval(timerRef.current);
      }
    };
  }, []);

  const switchTo = (value: string | number) => {
    setActiveType(value as PendingEventType);
    if (timerRef.current !== null) {
      window.clearInterval(timerRef.current);
    }
    timerRef.current = window.setInterval(() => {
      setActiveType((current) => {
        const index = PENDING_EVENT_TYPES.indexOf(current);
        return PENDING_EVENT_TYPES[(index + 1) % PENDING_EVENT_TYPES.length];
      });
    }, AUTO_SWITCH_MS);
  };

  const options = PENDING_EVENT_TYPES.map((value) => ({
    value,
    label: `${t(`board.type.${value}`)}（${pending.filter((item) => item.eventType === value).length}）`,
  }));

  return (
    <section className="board-card board-pending">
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
