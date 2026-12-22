import { useCallback, useEffect, useState } from "react";
import {
  App as AntdApp,
  Button,
  Input,
  Modal,
  Popconfirm,
  Space,
  Switch,
  Tag,
  Tooltip,
} from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import {
  DeleteOutlined,
  EditOutlined,
  EyeOutlined,
  PlusOutlined,
  ReloadOutlined,
  TeamOutlined,
} from "@ant-design/icons";
import dayjs from "dayjs";
import {
  notificationAdminApi,
  type AdminNotification,
  type NotificationInput,
} from "../../api/notifications";
import { NotificationEditorModal } from "../../components/NotificationEditorModal";
import { NotificationMarkdownPreview } from "../../components/NotificationMarkdownPreview";
import { NotificationReadersModal } from "../../components/NotificationReadersModal";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

/**
 * 管理员 · 通知管理。
 *
 * <p>列表展示名称、启用 / 禁用、发送模式（立即 / 定时）、已读 / 未读人数与操作：
 * 删除、修改、查看已读 / 未读用户（用户 ID、头像、名称）、预览。
 * 正文使用 md-editor-rt，定时发送依赖 RabbitMQ 死信交换机 + 延迟队列。</p>
 */
export function AdminNotificationsPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [rows, setRows] = useState<AdminNotification[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useTableQuery({
    notifPage: 1,
    notifPageSize: 20,
    notifSearch: "",
  });
  const [searchInput, setSearchInput] = useState(query.notifSearch);
  const [editorOpen, setEditorOpen] = useState(false);
  const [editing, setEditing] = useState<AdminNotification | null>(null);
  const [preview, setPreview] = useState<AdminNotification | null>(null);
  const [readersTarget, setReadersTarget] = useState<AdminNotification | null>(null);

  useEffect(() => {
    setSearchInput(query.notifSearch);
  }, [query.notifSearch]);

  const load = useCallback(() => {
    setLoading(true);
    void notificationAdminApi
      .list({
        page: query.notifPage,
        pageSize: query.notifPageSize,
        search: query.notifSearch || undefined,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message, query.notifPage, query.notifPageSize, query.notifSearch]);

  useEffect(() => {
    load();
  }, [load]);

  // 定时通知到点发布、普通用户阅读后已读人数会变化，页面每 30 秒同步一次。
  useEffect(() => {
    const timer = window.setInterval(load, 30_000);
    return () => window.clearInterval(timer);
  }, [load]);

  const replaceRow = (updated: AdminNotification) => {
    setRows((list) => list.map((item) => (item.id === updated.id ? updated : item)));
  };

  const openCreate = () => {
    setEditing(null);
    setEditorOpen(true);
  };

  const openEdit = (record: AdminNotification) => {
    setEditing(record);
    setEditorOpen(true);
  };

  const handleSubmit = async (input: NotificationInput) => {
    try {
      if (editing) {
        await notificationAdminApi.update(editing.id, input);
        message.success(t("notification.updated"));
        load();
      } else {
        await notificationAdminApi.create(input);
        message.success(t("notification.created"));
        if (query.notifPage === 1) {
          load();
        } else {
          setQuery({ notifPage: 1 });
        }
      }
      setEditorOpen(false);
      setEditing(null);
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const toggleEnabled = async (record: AdminNotification, enabled: boolean) => {
    try {
      const updated = await notificationAdminApi.setEnabled(record.id, enabled);
      replaceRow(updated);
      message.success(
        enabled ? t("notification.enabledToast") : t("notification.disabledToast"),
      );
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const remove = async (record: AdminNotification) => {
    try {
      await notificationAdminApi.remove(record.id);
      message.success(t("notification.deleted"));
      if (rows.length === 1 && query.notifPage > 1) {
        setQuery({ notifPage: query.notifPage - 1 });
      } else {
        load();
      }
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const columns: ColumnsType<AdminNotification> = [
    {
      title: t("notification.name"),
      dataIndex: "title",
      render: (value: string, record) => (
        <div className="notification-name-cell">
          <strong>{value}</strong>
          {record.senderName || record.createdByName ? (
            <span className="admin-muted">
              {t("notification.sender")}：{record.senderName || record.createdByName}
            </span>
          ) : null}
        </div>
      ),
    },
    {
      title: t("notification.enabledColumn"),
      dataIndex: "enabled",
      width: 120,
      render: (value: boolean, record) => (
        <Switch
          checked={Boolean(value)}
          checkedChildren={t("notification.enabled")}
          unCheckedChildren={t("notification.disabled")}
          onChange={(checked) => void toggleEnabled(record, checked)}
        />
      ),
    },
    {
      title: t("notification.mode"),
      dataIndex: "mode",
      width: 190,
      render: (value: string, record) => (
        <div className="notification-mode-cell">
          <Tag color={value === "SCHEDULED" ? "orange" : "green"}>
            {value === "SCHEDULED"
              ? t("notification.modeScheduled")
              : t("notification.modeImmediate")}
          </Tag>
          {value === "SCHEDULED" && record.scheduledAt ? (
            <span className="admin-muted">
              {dayjs(record.scheduledAt).format("YYYY-MM-DD HH:mm")}
            </span>
          ) : null}
          {value === "SCHEDULED" && record.status === "SCHEDULED" ? (
            <span className="admin-muted">{t("notification.waitingPublish")}</span>
          ) : null}
        </div>
      ),
    },
    {
      title: t("notification.readStats"),
      key: "stats",
      width: 150,
      render: (_, record) => (
        <div className="notification-stats">
          <Tag color="green">{t("notification.readCount", { count: record.readCount })}</Tag>
          <Tag>{t("notification.unreadCount", { count: record.unreadCount })}</Tag>
        </div>
      ),
    },
    {
      title: t("admin.actions"),
      key: "actions",
      width: 190,
      align: "center",
      fixed: "right",
      render: (_, record) => (
        <Space size={2}>
          <Tooltip title={t("notification.preview")}>
            <Button
              type="text"
              size="small"
              icon={<EyeOutlined />}
              onClick={() => setPreview(record)}
            />
          </Tooltip>
          <Tooltip title={t("notification.viewReaders")}>
            <Button
              type="text"
              size="small"
              icon={<TeamOutlined />}
              onClick={() => setReadersTarget(record)}
            />
          </Tooltip>
          <Tooltip title={t("notification.edit")}>
            <Button
              type="text"
              size="small"
              icon={<EditOutlined />}
              onClick={() => openEdit(record)}
            />
          </Tooltip>
          <Popconfirm
            title={t("notification.deleteConfirm")}
            okText={t("common.confirm")}
            cancelText={t("common.cancel")}
            okButtonProps={{ danger: true }}
            onConfirm={() => void remove(record)}
          >
            <Button
              type="text"
              danger
              size="small"
              title={t("notification.delete")}
              icon={<DeleteOutlined />}
            />
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <section className="setting-card admin-card">
      <div className="admin-toolbar">
        <div>
          <h2 className="admin-section-title">{t("admin.notificationsTitle")}</h2>
          <p className="setting-hint">{t("admin.notificationsSubtitle")}</p>
        </div>
        <div className="admin-toolbar-right">
          <Input.Search
            allowClear
            placeholder={t("notification.searchPlaceholder")}
            style={{ width: 220 }}
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            onSearch={(value) => setQuery({ notifSearch: value.trim(), notifPage: 1 })}
          />
          <Button icon={<ReloadOutlined />} onClick={load}>
            {t("admin.refresh")}
          </Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {t("notification.publish")}
          </Button>
        </div>
      </div>

      <ResponsiveTable<AdminNotification>
        rowKey="id"
        size="middle"
        loading={loading}
        columns={columns}
        dataSource={rows}
        scroll={{ x: "max-content" }}
        locale={{ emptyText: t("notification.emptyAdmin") }}
        pagination={{
          current: query.notifPage,
          pageSize: query.notifPageSize,
          total,
          showSizeChanger: true,
          showQuickJumper: true,
          pageSizeOptions: [10, 20, 50, 100],
          showTotal: (count) => `${count} ${t("common.items")}`,
          onChange: (page, size) => {
            if (size !== query.notifPageSize) {
              setQuery({ notifPage: 1, notifPageSize: size });
            } else {
              setQuery({ notifPage: page });
            }
          },
        }}
      />

      <NotificationEditorModal
        open={editorOpen}
        editing={editing}
        onCancel={() => {
          setEditorOpen(false);
          setEditing(null);
        }}
        onSubmit={handleSubmit}
      />

      <Modal
        open={Boolean(preview)}
        title={preview?.title}
        onCancel={() => setPreview(null)}
        width={880}
        destroyOnHidden
        className="notification-preview-modal"
        footer={
          <Button onClick={() => setPreview(null)}>{t("common.close")}</Button>
        }
      >
        {preview ? (
          <>
            <div className="notification-preview-meta">
              <Tag color={preview.mode === "SCHEDULED" ? "orange" : "green"}>
                {preview.mode === "SCHEDULED"
                  ? t("notification.modeScheduled")
                  : t("notification.modeImmediate")}
              </Tag>
              {preview.publishedAt ? (
                <span>
                  {t("notification.publishedAt")}：
                  {dayjs(preview.publishedAt).format("YYYY-MM-DD HH:mm:ss")}
                </span>
              ) : (
                <span>{t("notification.waitingPublish")}</span>
              )}
              {preview.senderName || preview.createdByName ? (
                <span>
                  {t("notification.sender")}：{preview.senderName || preview.createdByName}
                </span>
              ) : null}
              <span>
                {t("notification.recipientType")}：
                {preview.recipientType === "SPECIFIC"
                  ? `${t("notification.recipientSpecific")} (${
                      preview.recipientIds?.length ?? preview.totalCount
                    })`
                  : t("notification.recipientAll")}
              </span>
            </div>
            <div className="notification-preview-body">
              <NotificationMarkdownPreview value={preview.content} />
            </div>
          </>
        ) : null}
      </Modal>

      <NotificationReadersModal
        open={Boolean(readersTarget)}
        notificationId={readersTarget?.id ?? null}
        title={readersTarget?.title}
        onClose={() => setReadersTarget(null)}
      />
    </section>
  );
}
