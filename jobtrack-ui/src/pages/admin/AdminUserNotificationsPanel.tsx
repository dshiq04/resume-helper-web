import { useCallback, useEffect, useState } from "react";
import { App as AntdApp, Button, Input, Modal, Select, Tag } from "antd";
import type { ColumnsType } from "antd/es/table";
import { BellOutlined, ReloadOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import { NotificationMarkdownPreview } from "../../components/NotificationMarkdownPreview";
import {
  notificationAdminApi,
  type UserNotification,
  type UserNotificationDetail,
} from "../../api/notifications";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

/**
 * 管理员 · 用户详情 · 通知：
 * 按用户端通知中心的相同规则查询指定用户收到的通知，支持标题分词搜索、
 * 阅读状态筛选与分页，查询条件同步到地址栏参数。
 */
export function AdminUserNotificationsPanel({ userId }: { userId: string }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [rows, setRows] = useState<UserNotification[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useTableQuery({
    userNotifSearch: "",
    userNotifStatus: "",
    userNotifPage: 1,
    userNotifPageSize: 10,
  });
  const [searchInput, setSearchInput] = useState(query.userNotifSearch);
  const [detailOpen, setDetailOpen] = useState(false);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detail, setDetail] = useState<UserNotificationDetail | null>(null);

  useEffect(() => {
    setSearchInput(query.userNotifSearch);
  }, [query.userNotifSearch]);

  const load = useCallback(() => {
    setLoading(true);
    void notificationAdminApi
      .userNotifications(userId, {
        page: query.userNotifPage,
        pageSize: query.userNotifPageSize,
        search: query.userNotifSearch || undefined,
        status: query.userNotifStatus || undefined,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [
    message,
    query.userNotifPage,
    query.userNotifPageSize,
    query.userNotifSearch,
    query.userNotifStatus,
    userId,
  ]);

  useEffect(() => {
    load();
  }, [load]);

  const openDetail = async (record: UserNotification) => {
    setDetailOpen(true);
    setDetailLoading(true);
    setDetail(null);
    try {
      const data = await notificationAdminApi.userNotificationDetail(userId, record.id);
      setDetail(data);
    } catch (error) {
      message.error(errorMessage(error));
      setDetailOpen(false);
    } finally {
      setDetailLoading(false);
    }
  };

  const columns: ColumnsType<UserNotification> = [
    {
      title: t("notification.name"),
      dataIndex: "title",
      render: (value: string, record) => (
        <a
          href={`/admin/users/${userId}?tab=notifications&notificationId=${record.id}`}
          className="notification-link"
          onClick={(event) => {
            event.preventDefault();
            void openDetail(record);
          }}
        >
          {value}
        </a>
      ),
    },
    {
      title: t("notification.status"),
      dataIndex: "read",
      width: 130,
      render: (value: boolean) => (
        <Tag color={value ? "green" : "default"}>
          {value ? t("notification.statusRead") : t("notification.statusUnread")}
        </Tag>
      ),
    },
    {
      title: t("notification.publishedAt"),
      dataIndex: "publishedAt",
      width: 190,
      render: (value?: string | null) => (
        <span className="admin-muted">
          {value ? dayjs(value).format("YYYY-MM-DD HH:mm:ss") : "—"}
        </span>
      ),
    },
  ];

  return (
    <section className="admin-detail-card admin-card">
      <div className="admin-toolbar">
        <div className="admin-toolbar-left">
          <Input.Search
            allowClear
            placeholder={t("notification.searchPlaceholder")}
            style={{ width: 240 }}
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            onSearch={(value) =>
              setQuery({ userNotifSearch: value.trim(), userNotifPage: 1 })
            }
          />
          <Select
            value={query.userNotifStatus}
            style={{ width: 140 }}
            onChange={(value) => setQuery({ userNotifStatus: value, userNotifPage: 1 })}
            options={[
              { value: "", label: t("common.all") },
              { value: "UNREAD", label: t("notification.statusUnread") },
              { value: "READ", label: t("notification.statusRead") },
            ]}
          />
        </div>
        <Button icon={<ReloadOutlined />} onClick={load}>
          {t("admin.refresh")}
        </Button>
      </div>

      <ResponsiveTable<UserNotification>
        rowKey="id"
        size="small"
        loading={loading}
        columns={columns}
        dataSource={rows}
        scroll={{ x: "max-content" }}
        pagination={{
          current: query.userNotifPage,
          pageSize: query.userNotifPageSize,
          total,
          onChange: (page, size) => {
            if (size !== query.userNotifPageSize) {
              setQuery({ userNotifPage: 1, userNotifPageSize: size });
            } else {
              setQuery({ userNotifPage: page });
            }
          },
        }}
        locale={{
          emptyText: (
            <div className="token-empty">
              <BellOutlined />
              <strong>{t("notification.empty")}</strong>
            </div>
          ),
        }}
      />

      <Modal
        open={detailOpen}
        title={detail?.title ?? t("notification.detailTitle")}
        onCancel={() => {
          setDetailOpen(false);
          setDetail(null);
        }}
        width={820}
        destroyOnHidden
        className="notification-preview-modal"
        footer={<Button onClick={() => setDetailOpen(false)}>{t("common.close")}</Button>}
      >
        {detailLoading ? (
          <div className="notification-readers-loading">
            <span>{t("common.loading")}</span>
          </div>
        ) : detail ? (
          <>
            <div className="notification-preview-meta">
              <span>
                {t("notification.publishedAt")}：
                {detail.publishedAt
                  ? dayjs(detail.publishedAt).format("YYYY-MM-DD HH:mm:ss")
                  : "—"}
              </span>
              {detail.senderName ? (
                <span>
                  {t("notification.sender")}：{detail.senderName}
                </span>
              ) : null}
              <Tag color={detail.read ? "green" : "default"}>
                {detail.read ? t("notification.statusRead") : t("notification.statusUnread")}
              </Tag>
            </div>
            <div className="notification-preview-body">
              <NotificationMarkdownPreview value={detail.content} />
            </div>
          </>
        ) : null}
      </Modal>
    </section>
  );
}
