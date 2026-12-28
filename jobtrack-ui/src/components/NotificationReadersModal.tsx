import { useEffect, useState } from "react";
import { App as AntdApp, Avatar, Empty, Modal, Spin, Tabs, Tag } from "antd";
import { UserOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import {
  notificationAdminApi,
  type NotificationReader,
  type NotificationReaders,
} from "../api/notifications";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

function ReaderList({
  users,
  showReadAt,
  emptyText,
  readLabel,
}: {
  users: NotificationReader[];
  showReadAt?: boolean;
  emptyText: string;
  readLabel?: string;
}) {
  if (users.length === 0) {
    return <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={emptyText} />;
  }
  return (
    <div className="notification-reader-list">
      {users.map((user) => (
        <div key={user.userId} className="notification-reader-item">
          <Avatar size={36} src={user.avatarUrl || undefined} icon={<UserOutlined />} />
          <div className="notification-reader-main">
            <strong>{user.displayName || user.username || user.userId}</strong>
            <span>
              {user.username ? `${user.username} · ` : ""}
              {user.userId}
            </span>
          </div>
          {showReadAt ? (
            <Tag color="green">
              {readLabel}
              {user.readAt ? ` ${dayjs(user.readAt).format("YYYY-MM-DD HH:mm")}` : ""}
            </Tag>
          ) : null}
        </div>
      ))}
    </div>
  );
}

/** 管理端查看通知已读 / 未读用户（用户 ID、头像、名称）。 */
export function NotificationReadersModal({
  open,
  notificationId,
  title,
  onClose,
}: {
  open: boolean;
  notificationId: string | null;
  title?: string;
  onClose: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [data, setData] = useState<NotificationReaders | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!open || !notificationId) {
      setData(null);
      return;
    }
    let cancelled = false;
    setLoading(true);
    void notificationAdminApi
      .readers(notificationId)
      .then((result) => {
        if (!cancelled) setData(result);
      })
      .catch((error) => {
        if (!cancelled) message.error(errorMessage(error));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [message, notificationId, open]);

  return (
    <Modal
      open={open}
      title={title ? `${t("notification.readersTitle")} · ${title}` : t("notification.readersTitle")}
      onCancel={onClose}
      footer={null}
      width={720}
      destroyOnHidden
      className="notification-readers-modal"
    >
      {loading ? (
        <div className="notification-readers-loading">
          <Spin />
        </div>
      ) : data ? (
        <Tabs
          items={[
            {
              key: "read",
              label: `${t("notification.readUsers")} (${data.readCount})`,
              children: (
                <ReaderList
                  users={data.readUsers}
                  showReadAt
                  readLabel={t("notification.readAt")}
                  emptyText={t("notification.noReadUsers")}
                />
              ),
            },
            {
              key: "unread",
              label: `${t("notification.unreadUsers")} (${data.unreadCount})`,
              children: (
                <ReaderList
                  users={data.unreadUsers}
                  emptyText={t("notification.noUnreadUsers")}
                />
              ),
            },
          ]}
        />
      ) : (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} />
      )}
    </Modal>
  );
}
