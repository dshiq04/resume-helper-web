import { useCallback, useEffect, useState } from "react";
import { Button, Empty, Spin, Table, Tag } from "antd";import type { ColumnsType } from "antd/es/table";
import dayjs from "dayjs";
import { maintenanceApi } from "../api/maintenance";
import type { MaintenancePublicRecord, MaintenancePublicStatus } from "../api/types";
import { StandaloneShell } from "../components/StandaloneHeader";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

function formatTime(value?: string | null) {
  return value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—";
}

function recordStatusColor(value: string) {
  if (value === "ACTIVE") return "red";
  if (value === "SCHEDULED") return "blue";
  if (value === "CANCELLED") return "orange";
  return "default";
}

/**
 * 公开服务状态页：/service-status。
 *
 * <p>任何人都可以访问，不依赖登录态；只展示当前是否维护、维护时间与原因，
 * 以及最近 10 条维护记录。不展示维护人和剩余时间。</p>
 */
export function ServiceStatusPage() {
  const { t } = useI18n();
  const [status, setStatus] = useState<MaintenancePublicStatus | null>(null);
  const [records, setRecords] = useState<MaintenancePublicRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const [current, history] = await Promise.all([
        maintenanceApi.status(),
        maintenanceApi.records(10),
      ]);
      setStatus(current);
      setRecords(history);
    } catch (loadError) {
      setError(errorMessage(loadError));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const recordStatusLabel = (value: string) => {
    if (value === "ACTIVE") return t("admin.maintenanceStatusActive");
    if (value === "SCHEDULED") return t("admin.maintenanceStatusScheduled");
    if (value === "CANCELLED") return t("admin.maintenanceStatusCancelled");
    return t("admin.maintenanceStatusEnded");
  };

  const columns: ColumnsType<MaintenancePublicRecord> = [
    {
      title: t("admin.maintenanceRecordStatus"),
      dataIndex: "status",
      width: 100,
      render: (value: string) => (
        <Tag color={recordStatusColor(value)}>{recordStatusLabel(value)}</Tag>
      ),
    },
    {
      title: t("admin.maintenanceReason"),
      dataIndex: "reason",
      ellipsis: true,
      render: (value?: string | null) => value || "—",
    },
    {
      title: t("admin.maintenanceStartAt"),
      dataIndex: "startAt",
      width: 160,
      render: (value: string) => formatTime(value),
    },
    {
      title: t("admin.maintenanceEndAt"),
      dataIndex: "endAt",
      width: 160,
      render: (value: string) => formatTime(value),
    },
    {
      title: t("admin.maintenanceActualStart"),
      dataIndex: "actualStartAt",
      width: 160,
      render: (value?: string | null) => formatTime(value),
    },
    {
      title: t("admin.maintenanceActualEnd"),
      dataIndex: "actualEndAt",
      width: 160,
      render: (value?: string | null) => formatTime(value),
    },
    {
      title: t("admin.maintenanceCreatedAt"),
      dataIndex: "createdAt",
      width: 160,
      render: (value?: string | null) => formatTime(value),
    },
  ];

  const active = Boolean(status?.active);
  const scheduled = Boolean(status?.scheduled);
  const stateClass = active ? "is-active" : scheduled ? "is-scheduled" : "is-running";
  const stateLabel = active
    ? t("admin.maintenanceStatusActive")
    : scheduled
      ? t("admin.maintenanceStatusScheduled")
      : t("serviceStatus.running");

  return (
    <StandaloneShell title={t("serviceStatus.title")}>
      <main className="service-status-page">
        <header className="service-status-head">
          <span className="share-eyebrow">{t("serviceStatus.eyebrow")}</span>
          <h1>{t("serviceStatus.title")}</h1>
          <p className="muted">{t("serviceStatus.subtitle")}</p>
        </header>

        {loading ? (
          <div className="page-loading">
            <Spin size="large" />
          </div>
        ) : error ? (
          <Empty description={error}>
            <Button type="primary" onClick={() => void load()}>
              {t("common.retry")}
            </Button>
          </Empty>
        ) : (
          <>
            <section className="service-status-card">
              <div className={`service-status-current ${stateClass}`}>
                <span className="service-status-dot" aria-hidden="true" />
                <div className="service-status-current-text">
                  <span className="service-status-label">{t("serviceStatus.current")}</span>
                  <strong>{stateLabel}</strong>
                </div>
              </div>
              {(active || scheduled) && (
                <dl className="service-status-facts">
                  <div>
                    <dt>{t("admin.maintenanceReason")}</dt>
                    <dd>{status?.reason || "—"}</dd>
                  </div>
                  <div>
                    <dt>{t("admin.maintenanceStartAt")}</dt>
                    <dd>{formatTime(status?.startAt)}</dd>
                  </div>
                  <div>
                    <dt>{t("admin.maintenanceEndAt")}</dt>
                    <dd>{formatTime(status?.endAt)}</dd>
                  </div>
                </dl>
              )}
              {!active && !scheduled && (
                <p className="service-status-running-hint">{t("serviceStatus.runningHint")}</p>
              )}
            </section>

            <section className="service-status-card">
              <div className="service-status-section-head">
                <div>
                  <h2>{t("admin.maintenanceRecords")}</h2>
                  <p className="muted">{t("admin.maintenanceRecordsHint")}</p>
                </div>
              </div>
              <div className="service-status-records-table">
                <Table<MaintenancePublicRecord>
                  rowKey="id"
                  size="middle"
                  className="service-status-table"
                  columns={columns}
                  dataSource={records}
                  pagination={false}
                  scroll={{ x: 1200 }}
                  locale={{ emptyText: t("admin.maintenanceNoRecords") }}
                />
              </div>
              <div className="service-status-records-mobile">
                {records.length === 0 ? (
                  <Empty
                    image={Empty.PRESENTED_IMAGE_SIMPLE}
                    description={t("admin.maintenanceNoRecords")}
                  />
                ) : records.map((record) => (
                  <article key={record.id} className="service-status-record-card">
                    <div className="service-status-record-head">
                      <Tag color={recordStatusColor(record.status)}>
                        {recordStatusLabel(record.status)}
                      </Tag>
                      <span className="muted">{formatTime(record.createdAt)}</span>
                    </div>
                    <p className="service-status-record-reason">{record.reason || "—"}</p>
                    <dl className="service-status-record-times">
                      <div>
                        <dt>{t("admin.maintenanceStartAt")}</dt>
                        <dd>{formatTime(record.startAt)}</dd>
                      </div>
                      <div>
                        <dt>{t("admin.maintenanceEndAt")}</dt>
                        <dd>{formatTime(record.endAt)}</dd>
                      </div>
                      <div>
                        <dt>{t("admin.maintenanceActualStart")}</dt>
                        <dd>{formatTime(record.actualStartAt)}</dd>
                      </div>
                      <div>
                        <dt>{t("admin.maintenanceActualEnd")}</dt>
                        <dd>{formatTime(record.actualEndAt)}</dd>
                      </div>
                    </dl>
                  </article>
                ))}
              </div>
            </section>
          </>
        )}
      </main>
    </StandaloneShell>
  );
}
