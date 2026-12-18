import { DeleteOutlined } from "@ant-design/icons";
import { Button, Popconfirm } from "antd";
import type { HistoryItem, Status } from "../api/types";
import { useI18n } from "../i18n";
import { formatDate } from "../utils/format";
import { StatusChip } from "./StatusChip";

export function StatusTimeline({
  items,
  current,
  missingStatuses,
  onFill,
  onDelete,
  showTitle = true,
}: {
  items: HistoryItem[];
  current: Status;
  /** 缺失的必经阶段；分享页等只读场景不传（也不显示补全按钮）。 */
  missingStatuses?: Status[];
  /** 补全入口；只读场景不传。 */
  onFill?: () => void;
  /** 删除时间线记录入口；公开分享页等只读场景不传（也不显示垃圾桶）。 */
  onDelete?: (item: HistoryItem) => void;
  /** 抽屉等外层已有标题时可关闭面板标题。 */
  showTitle?: boolean;
}) {
  const { t } = useI18n();
  const missing = missingStatuses ?? [];
  // 后端会按完整时间线返回 round；这里再按当前列表数量做一次兜底，
  // 兼容旧接口只返回多条同状态记录而没有 round 字段的情况。
  const fallbackRounds = (() => {
    const totals: Partial<Record<Status, number>> = {};
    for (const item of items) {
      if ((item.status === "written" || item.status === "interview") && item.round === undefined) {
        totals[item.status] = (totals[item.status] ?? 0) + 1;
      }
    }
    const seen: Partial<Record<Status, number>> = {};
    const rounds: (number | undefined)[] = [];
    for (const item of items) {
      if (item.status !== "written" && item.status !== "interview") {
        rounds.push(undefined);
        continue;
      }
      if (item.round !== undefined) {
        rounds.push(item.round);
        continue;
      }
      const count = (seen[item.status] ?? 0) + 1;
      seen[item.status] = count;
      rounds.push((totals[item.status] ?? 0) > 1 ? count : undefined);
    }
    return rounds;
  })();

  return (
    <section className="timeline-panel">
      {showTitle && (
        <div className="panel-title-row">
          <h2>{t("detail.timeline")}</h2>
          {missing.length > 0 && onFill && (
            <Button size="small" onClick={onFill}>
              {t("detail.fill")}
            </Button>
          )}
        </div>
      )}
      {missing.length > 0 && <p className="panel-hint">{t("detail.missing")}</p>}

      {items.length === 0 ? (
        <p className="muted">{t("detail.noHistory")}</p>
      ) : (
        <ol className="timeline">
          {items.map((item, index) => {
            const round = item.round ?? fallbackRounds[index];
            const label = round !== undefined
              ? t("detail.roundStatus", { round, status: t(`status.${item.status}`) })
              : undefined;
            return (
              <li
                key={`${item.status}-${item.changedAt}-${index}`}
                className={`timeline-item${item.status === current ? " is-current" : ""}`}
              >
                <span className="timeline-dot" />
                <div className="timeline-content">
                  <div className="timeline-top">
                    <div className="timeline-top-left">
                      <StatusChip status={item.status} compact label={label} />
                      {onDelete && (
                        <Popconfirm
                          title={t("detail.deleteHistoryConfirm")}
                          okText={t("common.yes")}
                          cancelText={t("common.no")}
                          onConfirm={() => onDelete(item)}
                        >
                          <Button
                            type="text"
                            size="small"
                            danger
                            className="timeline-delete"
                            icon={<DeleteOutlined />}
                            aria-label={t("detail.deleteHistory")}
                            title={t("detail.deleteHistory")}
                          />
                        </Popconfirm>
                      )}
                    </div>
                    <span className="timeline-date">{formatDate(item.changedAt, true)}</span>
                  </div>
                  <div className="timeline-meta">
                    {item.daysSincePrevious !== undefined && (
                      <span>{t("detail.interval", { days: item.daysSincePrevious })}</span>
                    )}
                    {item.daysInStatus !== undefined && (
                      <span>{t("detail.daysInStatus", { days: item.daysInStatus })}</span>
                    )}
                  </div>
                </div>
              </li>
            );
          })}
        </ol>
      )}
    </section>
  );
}
