import { useCallback, useEffect, useState } from "react";
import {
  Alert, App as AntdApp, Button, DatePicker, Descriptions, Form, Input, Modal, Popconfirm, Space, Tag } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { EditOutlined, ReloadOutlined, SafetyCertificateOutlined, StopOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import type { Dayjs } from "dayjs";
import { adminApi } from "../../api/admin";
import type { MaintenanceRecord, MaintenanceStatus } from "../../api/types";
import { useAuth } from "../../context/AuthContext";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

interface MaintenanceValues {
  reason: string;
  startAt: Dayjs;
  endAt: Dayjs;
}

/** 计划时间统一落到整分钟的 0 秒，避免 DatePicker 保留当前秒数导致执行时间偏移。 */
function atZeroSecond(value: Dayjs) {
  return value.second(0).millisecond(0);
}

const RECORD_PAGE_SIZE = 10;

/**
 * 管理员 · 维护模式。
 *
 * <p>可预约维护开始时间。到达开始时间后，RabbitMQ 延迟队列 + 死信交换机会触发
 * 强制清除全部 Redis 会话与授权码缓存；到达结束时间后维护自动结束。</p>
 */
export function AdminMaintenancePage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const { clearSession } = useAuth();
  const [form] = Form.useForm<MaintenanceValues>();
  const [editForm] = Form.useForm<MaintenanceValues>();
  const [editOpen, setEditOpen] = useState(false);
  const [editSaving, setEditSaving] = useState(false);
  const [status, setStatus] = useState<MaintenanceStatus | null>(null);
  const [records, setRecords] = useState<MaintenanceRecord[]>([]);
  const [recordTotal, setRecordTotal] = useState(0);
  const [query, setQuery] = useTableQuery({
    recordPage: 1,
    recordPageSize: RECORD_PAGE_SIZE,
  });
  const [loading, setLoading] = useState(true);
  const [loadingRecords, setLoadingRecords] = useState(true);
  const [starting, setStarting] = useState(false);
  const [stopping, setStopping] = useState(false);

  const loadStatus = useCallback(() => {
    setLoading(true);
    void adminApi
      .maintenance()
      .then(setStatus)
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message]);

  const loadRecords = useCallback((page: number, pageSize: number) => {
    setLoadingRecords(true);
    void adminApi
      .maintenanceRecords({ page, pageSize })
      .then((result) => {
        setRecords(result.items);
        setRecordTotal(result.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoadingRecords(false));
  }, [message]);

  const refresh = useCallback(() => {
    loadStatus();
    loadRecords(query.recordPage, query.recordPageSize);
  }, [loadStatus, loadRecords, query.recordPage, query.recordPageSize]);

  // 新记录创建后回到第一页；已经在第一页时直接重新查询。
  const reloadFirstPage = useCallback(() => {
    if (query.recordPage === 1) {
      loadRecords(1, query.recordPageSize);
    } else {
      setQuery({ recordPage: 1 });
    }
  }, [loadRecords, query.recordPage, query.recordPageSize, setQuery]);

  // 分页与每页条数写入地址栏，刷新或直接访问带参数的地址时按参数查询。
  useEffect(() => {
    loadRecords(query.recordPage, query.recordPageSize);
  }, [loadRecords, query.recordPage, query.recordPageSize]);

  useEffect(() => {
    loadStatus();
  }, [loadStatus]);

  useEffect(() => {
    // 维护开始/结束由后端定时推进，页面每 30 秒同步一次状态与记录。
    const timer = window.setInterval(() => {
      loadStatus();
      loadRecords(query.recordPage, query.recordPageSize);
    }, 30_000);
    return () => window.clearInterval(timer);
  }, [loadStatus, loadRecords, query.recordPage, query.recordPageSize]);

  const start = async (values: MaintenanceValues) => {
    setStarting(true);
    try {
      const next = await adminApi.startMaintenance({
        reason: values.reason.trim(),
        startAt: atZeroSecond(values.startAt).format("YYYY-MM-DDTHH:mm:ss"),
        endAt: atZeroSecond(values.endAt).format("YYYY-MM-DDTHH:mm:ss"),
      });
      setStatus(next);
      form.resetFields();
      form.setFieldsValue({
        startAt: atZeroSecond(dayjs()),
        endAt: atZeroSecond(dayjs().add(1, "hour")),
      });
      if (next.scheduled) {
        message.success(t("admin.maintenanceScheduledCreated"));
        reloadFirstPage();
      } else {
        message.success(t("admin.maintenanceStarted"));
        // 立即维护会清除全部 Redis 会话（包括当前管理员），同步退出到登录页；
        // 管理员与 TESTER 可以立即重新登录。
        clearSession();
      }
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setStarting(false);
    }
  };

  const stop = async () => {
    const wasScheduled = scheduled;
    setStopping(true);
    try {
      const next = await adminApi.stopMaintenance();
      setStatus(next);
      message.success(wasScheduled ? t("admin.maintenanceCancelled") : t("admin.maintenanceStopped"));
      refresh();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setStopping(false);
    }
  };

  const active = Boolean(status?.active);
  const scheduled = Boolean(status?.scheduled);
  const remainingMinutes = Math.ceil((status?.remainingSeconds ?? 0) / 60);
  const untilStartMinutes = Math.ceil((status?.secondsUntilStart ?? 0) / 60);

  const openEdit = () => {
    editForm.setFieldsValue({
      reason: status?.reason ?? "",
      startAt: atZeroSecond(status?.startAt ? dayjs(status.startAt) : dayjs()),
      endAt: atZeroSecond(status?.endAt ? dayjs(status.endAt) : dayjs().add(1, "hour")),
    });
    setEditOpen(true);
  };

  const saveEdit = async (values: MaintenanceValues) => {
    const wasScheduled = scheduled;
    setEditSaving(true);
    try {
      const next = await adminApi.updateMaintenance({
        reason: values.reason.trim(),
        startAt: atZeroSecond(values.startAt).format("YYYY-MM-DDTHH:mm:ss"),
        endAt: atZeroSecond(values.endAt).format("YYYY-MM-DDTHH:mm:ss"),
      });
      setStatus(next);
      setEditOpen(false);
      if (wasScheduled && !next.scheduled) {
        message.success(t("admin.maintenanceStarted"));
        clearSession();
      } else {
        message.success(t("admin.maintenanceUpdated"));
        refresh();
      }
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setEditSaving(false);
    }
  };

  const editableValue = (content: string, canEdit: boolean) => {
    if (!canEdit) {
      return content;
    }
    return (
      <button type="button" className="maintenance-edit-value" onClick={openEdit}>
        <span>{content}</span>
        <EditOutlined />
      </button>
    );
  };

  const recordStatusColor = (value: string) => {
    if (value === "ACTIVE") return "red";
    if (value === "SCHEDULED") return "blue";
    if (value === "CANCELLED") return "orange";
    return "default";
  };

  const recordStatusLabel = (value: string) => {
    if (value === "ACTIVE") return t("admin.maintenanceStatusActive");
    if (value === "SCHEDULED") return t("admin.maintenanceStatusScheduled");
    if (value === "CANCELLED") return t("admin.maintenanceStatusCancelled");
    return t("admin.maintenanceStatusEnded");
  };

  const recordEndModeLabel = (value?: string | null) => {
    if (value === "AUTO") return t("admin.maintenanceEndAuto");
    if (value === "MANUAL") return t("admin.maintenanceEndManual");
    if (value === "CANCEL") return t("admin.maintenanceEndCancel");
    return "—";
  };

  const columns: ColumnsType<MaintenanceRecord> = [
    {
      title: t("admin.maintenanceReason"),
      dataIndex: "reason",
      ellipsis: true,
      render: (value: string) => value || "—",
    },
    {
      title: t("admin.maintenanceRecordStatus"),
      dataIndex: "status",
      width: 100,
      render: (value: string) => (
        <Tag color={recordStatusColor(value)}>{recordStatusLabel(value)}</Tag>
      ),
    },
    {
      title: t("admin.maintenanceStartAt"),
      dataIndex: "startAt",
      width: 160,
      render: (value: string) => (value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—"),
    },
    {
      title: t("admin.maintenanceEndAt"),
      dataIndex: "endAt",
      width: 160,
      render: (value: string) => (value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—"),
    },
    {
      title: t("admin.maintenanceActualStart"),
      dataIndex: "actualStartAt",
      width: 160,
      render: (value: string) => (value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—"),
    },
    {
      title: t("admin.maintenanceActualEnd"),
      dataIndex: "actualEndAt",
      width: 160,
      render: (value: string) => (value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—"),
    },
    {
      title: t("admin.maintenanceEndMode"),
      dataIndex: "endMode",
      width: 100,
      render: (value: string) => recordEndModeLabel(value),
    },
    {
      title: t("admin.maintenanceOperator"),
      dataIndex: "operatorName",
      width: 120,
      render: (value: string) => value || "—",
    },
    {
      title: t("admin.maintenanceCreatedAt"),
      dataIndex: "createdAt",
      width: 160,
      render: (value: string) => (value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—"),
    },
  ];

  return (
    <div className="admin-permissions-layout">
      <section className="setting-card admin-card">
        <div className="admin-toolbar">
          <div>
            <h2 className="admin-section-title">{t("admin.maintenanceTitle")}</h2>
          </div>
          <Space>
            <Tag color={active ? "red" : scheduled ? "blue" : "green"}>
              {active
                ? t("admin.maintenanceActive")
                : scheduled
                  ? t("admin.maintenanceScheduled")
                  : t("admin.maintenanceInactive")}
            </Tag>
            <Button icon={<ReloadOutlined />} loading={loading} onClick={refresh}>
              {t("admin.refresh")}
            </Button>
            {(active || scheduled) && (
              <Button icon={<EditOutlined />} onClick={openEdit}>
                {t("admin.maintenanceEdit")}
              </Button>
            )}
          </Space>
        </div>

        {active && (
          <Alert
            type="warning"
            showIcon
            style={{ marginBottom: 16 }}
            message={t("admin.maintenanceActive")}
            description={
              <div>
                <p style={{ margin: 0 }}>{status?.reason || "—"}</p>
              </div>
            }
            action={
              <Popconfirm
                title={t("admin.maintenanceStopConfirm")}
                okText={t("common.confirm")}
                cancelText={t("common.cancel")}
                okButtonProps={{ danger: true }}
                onConfirm={() => void stop()}
              >
                <Button danger icon={<StopOutlined />} loading={stopping}>
                  {t("admin.maintenanceStop")}
                </Button>
              </Popconfirm>
            }
          />
        )}

        {scheduled && (
          <Alert
            type="info"
            showIcon
            style={{ marginBottom: 16 }}
            message={t("admin.maintenanceScheduled")}
            description={
              <div>
                <p style={{ margin: 0 }}>{status?.reason || "—"}</p>
              </div>
            }
            action={
              <Popconfirm
                title={t("admin.maintenanceCancelConfirm")}
                okText={t("common.confirm")}
                cancelText={t("common.cancel")}
                okButtonProps={{ danger: true }}
                onConfirm={() => void stop()}
              >
                <Button danger icon={<StopOutlined />} loading={stopping}>
                  {t("admin.maintenanceCancel")}
                </Button>
              </Popconfirm>
            }
          />
        )}

        <Descriptions bordered size="middle" column={2} style={{ marginBottom: 20 }}>
          <Descriptions.Item label={t("admin.maintenanceStartAt")}>
            {editableValue(
              status?.startAt ? dayjs(status.startAt).format("YYYY-MM-DD HH:mm:ss") : "—",
              active || scheduled,
            )}
          </Descriptions.Item>
          <Descriptions.Item label={t("admin.maintenanceEndAt")}>
            {editableValue(
              status?.endAt ? dayjs(status.endAt).format("YYYY-MM-DD HH:mm:ss") : "—",
              active || scheduled,
            )}
          </Descriptions.Item>
          <Descriptions.Item label={t("admin.maintenanceReason")} span={2}>
            {editableValue(status?.reason || "—", active || scheduled)}
          </Descriptions.Item>
          <Descriptions.Item label={t("admin.maintenanceOperator")}>
            {status?.operatorName || "—"}
          </Descriptions.Item>
          <Descriptions.Item label={t("admin.maintenanceRemaining")}>
            {active
              ? t("admin.maintenanceRemainingMinutes", { count: remainingMinutes })
              : scheduled
                ? t("admin.maintenanceUntilStartMinutes", { count: untilStartMinutes })
                : "—"}
          </Descriptions.Item>
        </Descriptions>
      </section>

      {!active && !scheduled && (
      <section className="setting-card admin-card">
        <div className="admin-toolbar">
          <div>
            <h2 className="admin-section-title">{t("admin.maintenanceStartTitle")}</h2>
          </div>
        </div>
        <Form
          form={form}
          layout="vertical"
          requiredMark={false}
          onFinish={start}
          initialValues={{
            startAt: atZeroSecond(dayjs()),
            endAt: atZeroSecond(dayjs().add(1, "hour")),
          }}
        >
          <Form.Item
            name="reason"
            label={t("admin.maintenanceReason")}
            rules={[{ required: true, message: t("admin.maintenanceReasonRequired") }]}
          >
            <Input.TextArea
              rows={3}
              maxLength={255}
              showCount
              placeholder={t("admin.maintenanceReasonPlaceholder")}
            />
          </Form.Item>
          <div className="form-grid two">
            <Form.Item
              name="startAt"
              label={t("admin.maintenanceStartAt")}
              rules={[
                { required: true, message: t("admin.maintenanceStartRequired") },
                {
                  validator: (_, value?: Dayjs) => {
                    if (!value || !value.isBefore(dayjs().subtract(1, "minute"))) {
                      return Promise.resolve();
                    }
                    return Promise.reject(new Error(t("admin.maintenanceStartPast")));
                  },
                },
              ]}
            >
              <DatePicker
                showTime
                style={{ width: "100%" }}
                format="YYYY-MM-DD HH:mm"
                disabledDate={(current) => current && current.endOf("day").isBefore(dayjs())}
              />
            </Form.Item>
            <Form.Item
              name="endAt"
              label={t("admin.maintenanceEndAt")}
              dependencies={["startAt"]}
              rules={[
                { required: true, message: t("admin.maintenanceEndRequired") },
                ({ getFieldValue }) => ({
                  validator: (_, value?: Dayjs) => {
                    const startAt = getFieldValue("startAt") as Dayjs | undefined;
                    if (!value) {
                      return Promise.resolve();
                    }
                    if (startAt && !value.isAfter(startAt)) {
                      return Promise.reject(new Error(t("admin.maintenanceEndAfterStart")));
                    }
                    if (!value.isAfter(dayjs())) {
                      return Promise.reject(new Error(t("admin.maintenanceEndFuture")));
                    }
                    return Promise.resolve();
                  },
                }),
              ]}
            >
              <DatePicker
                showTime
                style={{ width: "100%" }}
                format="YYYY-MM-DD HH:mm"
                disabledDate={(current) => current && current.endOf("day").isBefore(dayjs())}
              />
            </Form.Item>
          </div>
          <Form.Item style={{ marginBottom: 0 }}>
            <Button
              type="primary"
              htmlType="submit"
              loading={starting}
              icon={<SafetyCertificateOutlined />}
              danger
            >
              {t("admin.maintenanceStart")}
            </Button>
          </Form.Item>
        </Form>
      </section>
      )}

      <section className="setting-card admin-card">
        <div className="admin-toolbar">
          <div>
            <h2 className="admin-section-title">{t("admin.maintenanceRecords")}</h2>
          </div>
          <Button
            icon={<ReloadOutlined />}
            loading={loadingRecords}
            onClick={() => loadRecords(query.recordPage, query.recordPageSize)}
          >
            {t("admin.refresh")}
          </Button>
        </div>
        <ResponsiveTable<MaintenanceRecord>
          rowKey="id"
          size="middle"
          loading={loadingRecords}
          columns={columns}
          dataSource={records}
          scroll={{ x: 1280 }}
          locale={{ emptyText: t("admin.maintenanceNoRecords") }}
          pagination={{
            current: query.recordPage,
            pageSize: query.recordPageSize,
            total: recordTotal,
            showSizeChanger: true,
            showQuickJumper: true,
            pageSizeOptions: [10, 20, 50, 100],
            onChange: (page, size) => {
              if (size !== query.recordPageSize) {
                setQuery({ recordPage: 1, recordPageSize: size });
              } else {
                setQuery({ recordPage: page });
              }
            },
          }}
        />
      </section>

      <Modal
        open={editOpen}
        title={t("admin.maintenanceEditTitle")}
        onCancel={() => setEditOpen(false)}
        onOk={() => editForm.submit()}
        confirmLoading={editSaving}
        okText={t("common.save")}
        cancelText={t("common.cancel")}
        width={560}
      >
        <Form
          form={editForm}
          layout="vertical"
          requiredMark={false}
          onFinish={saveEdit}
        >
          <Form.Item
            name="reason"
            label={t("admin.maintenanceReason")}
            rules={[{ required: true, message: t("admin.maintenanceReasonRequired") }]}
          >
            <Input.TextArea
              rows={3}
              maxLength={255}
              showCount
              placeholder={t("admin.maintenanceReasonPlaceholder")}
            />
          </Form.Item>
          <div className="form-grid two">
            <Form.Item
              name="startAt"
              label={t("admin.maintenanceStartAt")}
              rules={[
                { required: true, message: t("admin.maintenanceStartRequired") },
                ...(active
                  ? [{
                      validator: (_: unknown, value?: Dayjs) => {
                        if (!value || !value.isAfter(dayjs())) {
                          return Promise.resolve();
                        }
                        return Promise.reject(new Error(t("admin.maintenanceStartNotFuture")));
                      },
                    }]
                  : [{
                      validator: (_: unknown, value?: Dayjs) => {
                        if (!value || !value.isBefore(dayjs().subtract(1, "minute"))) {
                          return Promise.resolve();
                        }
                        return Promise.reject(new Error(t("admin.maintenanceStartPast")));
                      },
                    }]),
              ]}
            >
              <DatePicker
                showTime
                style={{ width: "100%" }}
                format="YYYY-MM-DD HH:mm"
                disabledDate={(current) => !active && current
                  && current.endOf("day").isBefore(dayjs())}
              />
            </Form.Item>
            <Form.Item
              name="endAt"
              label={t("admin.maintenanceEndAt")}
              dependencies={["startAt"]}
              rules={[
                { required: true, message: t("admin.maintenanceEndRequired") },
                ({ getFieldValue }) => ({
                  validator: (_: unknown, value?: Dayjs) => {
                    const startAt = getFieldValue("startAt") as Dayjs | undefined;
                    if (!value) {
                      return Promise.resolve();
                    }
                    if (startAt && !value.isAfter(startAt)) {
                      return Promise.reject(new Error(t("admin.maintenanceEndAfterStart")));
                    }
                    if (!value.isAfter(dayjs())) {
                      return Promise.reject(new Error(t("admin.maintenanceEndFuture")));
                    }
                    return Promise.resolve();
                  },
                }),
              ]}
            >
              <DatePicker
                showTime
                style={{ width: "100%" }}
                format="YYYY-MM-DD HH:mm"
                disabledDate={(current) => current && current.endOf("day").isBefore(dayjs())}
              />
            </Form.Item>
          </div>
        </Form>
      </Modal>
    </div>
  );
}
