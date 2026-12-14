import { Button } from "antd";
import type { HistoryItem, Status } from "../api/types";
import { useI18n } from "../i18n";
import { formatDate } from "../utils/format";
import { StatusChip } from "./StatusChip";

export function StatusTimeline({
  items,
  current,
  missingStatuses,
  onFill,
  showTitle = true,
}: {
  items: HistoryItem[];
  current: Status;
  /** 缺失的必经阶段；分享页等只读场景不传（也不显示补全按钮）。 */
  missingStatuses?: Status[];
  /** 补全入口；只读场景不传。 */
  onFill?: () => void;
  /** 抽屉等外层已有标题时可关闭面板标题。 */
  showTitle?: boolean;
}) {
  const { t } = useI18n();
  const missing = missingStatuses ?? [];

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
          {items.map((item, index) => (
            <li
              key={`${item.status}-${item.changedAt}-${index}`}
              className={`timeline-item${item.status === current ? " is-current" : ""}`}
            >
              <span className="timeline-dot" />
              <div className="timeline-content">
                <div className="timeline-top">
                  <StatusChip status={item.status} compact />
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
          ))}
        </ol>
      )}
    </section>
  );
}
