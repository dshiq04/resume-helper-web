import { useState } from "react";
import { Empty, Spin } from "antd";
import { HolderOutlined } from "@ant-design/icons";
import type { Application, Status } from "../api/types";
import { useI18n } from "../i18n";
import { StatusChip } from "./StatusChip";

const COLUMNS: Status[] = ["pending", "screening", "written", "interview", "offer", "rejected"];

interface Props {
  items: Application[];
  loading?: boolean;
  onStatusChange: (record: Application, status: Status) => void;
  onView: (record: Application) => void;
}

/** 投递看板：原生 HTML5 拖拽，不引入额外依赖。 */
export function ApplicationBoard({ items, loading, onStatusChange, onView }: Props) {
  const { t } = useI18n();
  const [dragging, setDragging] = useState<string | null>(null);
  const [over, setOver] = useState<Status | null>(null);

  const grouped = COLUMNS.reduce<Record<Status, Application[]>>((acc, status) => {
    acc[status] = items.filter((item) => item.status === status);
    return acc;
  }, {} as Record<Status, Application[]>);

  return (
    <Spin spinning={Boolean(loading)}>
      <div className="app-board">
      {COLUMNS.map((status) => (
        <section
          key={status}
          className={`board-column${over === status ? " is-over" : ""}`}
          onDragOver={(event) => {
            event.preventDefault();
            setOver(status);
          }}
          onDragLeave={() => setOver((current) => (current === status ? null : current))}
          onDrop={(event) => {
            event.preventDefault();
            setOver(null);
            const id = event.dataTransfer.getData("text/plain");
            const record = items.find((item) => item.id === id);
            setDragging(null);
            if (record && record.status !== status) {
              onStatusChange(record, status);
            }
          }}
        >
          <header className="board-column-head">
            <StatusChip status={status} compact />
            <span className="board-count">{grouped[status].length}</span>
          </header>
          <div className="board-cards">
            {grouped[status].length === 0 ? (
              <Empty
                image={Empty.PRESENTED_IMAGE_SIMPLE}
                description={t("dash.boardEmpty")}
              />
            ) : (
              grouped[status].map((record) => (
                <article
                  key={record.id}
                  className={`board-card${dragging === record.id ? " is-dragging" : ""}`}
                  draggable
                  onDragStart={(event) => {
                    event.dataTransfer.setData("text/plain", record.id);
                    event.dataTransfer.effectAllowed = "move";
                    setDragging(record.id);
                  }}
                  onDragEnd={() => setDragging(null)}
                  onClick={() => onView(record)}
                  title={t("dash.boardHint")}
                >
                  <div className="board-card-head">
                    <strong>{record.companyName}</strong>
                    <HolderOutlined className="board-grip" />
                  </div>
                  <p>{record.position || t("common.none")}</p>
                  <div className="board-card-meta">
                    <span>{t(`category.${record.category}`)}</span>
                    <span className="dot-sep">·</span>
                    <span>{record.year}</span>
                    {record.city ? (
                      <>
                        <span className="dot-sep">·</span>
                        <span>{record.city}</span>
                      </>
                    ) : null}
                    <em>
                      {record.statusDays ?? 0}
                      {t("common.days")}
                    </em>
                  </div>
                </article>
              ))
            )}
          </div>
        </section>
      ))}
      </div>
    </Spin>
  );
}
