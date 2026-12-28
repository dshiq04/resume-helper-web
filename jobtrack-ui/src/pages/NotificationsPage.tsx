import { useCallback, useEffect, useRef, useState } from "react";
import { App as AntdApp, Button, Input, Modal, Select, Tag } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { BellOutlined, ReloadOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { notificationApi, type UserNotification, type UserNotificationDetail } from "../api/notifications";
import { NotificationMarkdownPreview } from "../components/NotificationMarkdownPreview";
import { PageHeader } from "../components/PageHeader";
import { useTableQuery } from "../hooks/useTableQuery";
import { useI18n } from "../i18n";
import { useAppDispatch } from "../store/hooks";
import { refreshUnreadCount } from "../store/slices/notificationsSlice";
import { errorMessage } from "../utils/errors";

/** 用户打开通知详情后停留 5 秒才向服务器上报已读。 */
const READ_DWELL_MS = 5000;

/**
 * 普通用户 · 通知中心。
 *
 * <p>只展示通知名称（超链接）、查看状态与发布时间。点击名称打开详情并停留 5 秒后
 * 再调用已读接口向服务器写入读取记录；5 秒内关闭不会产生已读记录。</p>
 */
export function NotificationsPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const dispatch = useAppDispatch();
  const [rows, setRows] = useState<UserNotification[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  // 搜索、阅读状态与分页同步到地址栏，并作为查询参数传给后端。
  const [query, setQuery] = useTableQuery({
    search: "",
    status: "",
    page: 1,
    pageSize: 10,
  });
  const [searchInput, setSearchInput] = useState(query.search);
  const [detailOpen, setDetailOpen] = useState(false);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detail, setDetail] = useState<UserNotificationDetail | null>(null);
  const timerRef = useRef<number | null>(null);
  const sequenceRef = useRef(0);

  useEffect(() => {
    setSearchInput(query.search);
  }, [query.search]);

  const clearReadTimer = useCallback(() => {
    if (timerRef.current !== null) {
      window.clearTimeout(timerRef.current);
      timerRef.current = null;
    }
  }, []);

  const load = useCallback(() => {
    setLoading(true);
    void notificationApi
      .list({
        page: query.page,
        pageSize: query.pageSize,
        search: query.search || undefined,
        status: query.status || undefined,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message, query.page, query.pageSize, query.search, query.status]);

  useEffect(() => {
    load();
  }, [load]);

  // 收到 SSE 实时通知事件后自动刷新通知列表。
  useEffect(() => {
    const handler = () => load();
    window.addEventListener("jobtrack:notification", handler);
    return () => window.removeEventListener("jobtrack:notification", handler);
  }, [load]);

  useEffect(() => () => {
    sequenceRef.current += 1;
    clearReadTimer();
  }, [clearReadTimer]);

  const closeDetail = () => {
    // 关闭时递增序号并清除定时器：5 秒内关闭不发送已读上报。
    sequenceRef.current += 1;
    clearReadTimer();
    setDetailOpen(false);
    setDetail(null);
    setDetailLoading(false);
  };

  const openNotification = async (record: UserNotification) => {
    clearReadTimer();
    const sequence = sequenceRef.current + 1;
    sequenceRef.current = sequence;
    setDetailOpen(true);
    setDetailLoading(true);
    setDetail(null);
    try {
      const result = await notificationApi.detail(record.id);
      if (sequenceRef.current !== sequence) {
        return;
      }
      setDetail(result);
      if (!result.read) {
        // 详情加载完成后开始计时：持续停留 5 秒才上报已读。
        timerRef.current = window.setTimeout(() => {
          timerRef.current = null;
          if (sequenceRef.current !== sequence) {
            return;
          }
          void notificationApi
            .markRead(record.id)
            .then((updated) => {
              if (sequenceRef.current === sequence) {
                setDetail((current) =>
                  current && current.id === updated.id ? updated : current,
                );
              }
              setRows((list) =>
                list.map((item) =>
                  item.id === record.id ? { ...item, read: true } : item,
                ),
              );
              void dispatch(refreshUnreadCount());
              if (query.status === "UNREAD") {
                load();
              }
              message.success(t("notification.readRecorded"));
            })
            .catch((error) => {
              message.error(errorMessage(error));
            });
        }, READ_DWELL_MS);
      }
    } catch (error) {
      if (sequenceRef.current === sequence) {
        message.error(errorMessage(error));
        setDetailOpen(false);
      }
    } finally {
      if (sequenceRef.current === sequence) {
        setDetailLoading(false);
      }
    }
  };

  const columns: ColumnsType<UserNotification> = [
    {
      title: t("notification.name"),
      dataIndex: "title",
      render: (value: string, record) => (
        <a
          href={`/notifications/${record.id}`}
          className="notification-link"
          onClick={(event) => {
            event.preventDefault();
            void openNotification(record);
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
    <>
      <PageHeader
        eyebrow={t("nav.notifications")}
        title={t("notification.centerTitle")}
        subtitle={t("notification.centerSubtitle")}
        actions={
          <Button icon={<ReloadOutlined />} loading={loading} onClick={load}>
            {t("admin.refresh")}
          </Button>
        }
      />

      <section className="setting-card admin-card notification-center-card">
        <div className="notification-toolbar">
          <Input.Search
            allowClear
            placeholder={t("notification.searchPlaceholder")}
            style={{ width: 240 }}
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            onSearch={(value) => setQuery({ search: value.trim(), page: 1 })}
          />
          <Select
            value={query.status}
            style={{ width: 140 }}
            onChange={(value) => setQuery({ status: value, page: 1 })}
            options={[
              { value: "", label: t("common.all") },
              { value: "UNREAD", label: t("notification.statusUnread") },
              { value: "READ", label: t("notification.statusRead") },
            ]}
          />
        </div>
        <ResponsiveTable<UserNotification>
          rowKey="id"
          size="middle"
          loading={loading}
          columns={columns}
          dataSource={rows}
          pagination={{
            current: query.page,
            pageSize: query.pageSize,
            total,
            onChange: (page, size) => {
              if (size !== query.pageSize) {
                setQuery({ page: 1, pageSize: size });
              } else {
                setQuery({ page });
              }
            },
          }}
          scroll={{ x: "max-content" }}
          locale={{ emptyText: t("notification.empty") }}
        />
      </section>

      <Modal
        open={detailOpen}
        title={detail?.title ?? t("notification.detailTitle")}
        onCancel={closeDetail}
        width={820}
        destroyOnHidden
        className="notification-preview-modal"
        footer={
          <div className="notification-detail-footer">
            <span className="notification-dwell-hint">
              <BellOutlined /> {t("notification.readHint")}
            </span>
            <Button onClick={closeDetail}>{t("common.close")}</Button>
          </div>
        }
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
    </>
  );
}
