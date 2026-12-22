import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp, Button, Popconfirm, Tag, Tooltip, Typography } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { DeleteOutlined, GlobalOutlined, ReloadOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { adminApi } from "../../api/admin";
import type { SsoSession } from "../../api/types";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

const STATUS_COLORS: Record<string, string> = {
  ACTIVE: "green",
  REVOKED: "default",
  EXPIRED: "orange",
};

/**
 * 管理员 · 用户详情 · 单点登录管理：
 * 查看指定用户的全部 OAuth 2.1 单点登录会话（含在线、已退出、已过期），支持删除。
 * 分页参数写入 URL（ssoPage / ssoPageSize），支持直接通过 URL 查询。
 */
export function AdminUserSsoPanel({ userId }: { userId: string }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [sessions, setSessions] = useState<SsoSession[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [deleting, setDeleting] = useState<string | null>(null);
  const [query, setQuery] = useTableQuery({
    ssoPage: 1,
    ssoPageSize: 10,
  });

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const data = await adminApi.ssoSessions(userId, {
        page: query.ssoPage,
        pageSize: query.ssoPageSize,
      });
      setSessions(data.items);
      setTotal(data.total);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [message, query.ssoPage, query.ssoPageSize, userId]);

  useEffect(() => {
    void load();
  }, [load]);

  const remove = async (record: SsoSession) => {
    setDeleting(record.id);
    try {
      await adminApi.deleteSsoSession(userId, record.id);
      message.success(t("sso.deleted"));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setDeleting(null);
    }
  };

  const resourceLabel = (scope: string) => {
    const key = `oauth.scope.${scope}`;
    const label = t(key);
    return label === key ? scope : label;
  };

  const statusLabel = (record: SsoSession) => {
    if (record.active && record.status === "ACTIVE") return t("sso.statusActive");
    if (record.revokedAt || record.status === "REVOKED") return t("sso.statusRevoked");
    return t("sso.statusExpired");
  };

  const columns = useMemo<ColumnsType<SsoSession>>(
    () => [
      {
        title: t("sso.columnClient"),
        dataIndex: "clientName",
        width: 230,
        render: (_: string, record) => (
          <div className="sso-client-cell">
            <strong>{record.clientName || t("oauth.clientName")}</strong>
            <span>{record.clientId}</span>
          </div>
        ),
      },
      {
        title: t("sso.columnScopes"),
        dataIndex: "scopes",
        width: 220,
        render: (scopes: string[] | undefined) => (
          <span className="token-resources">
            {(scopes ?? []).map((scope) => (
              <Tag key={scope} bordered={false}>
                {resourceLabel(scope)}
              </Tag>
            ))}
          </span>
        ),
      },
      {
        title: t("sso.columnLoginAt"),
        dataIndex: "createdAt",
        width: 160,
        render: (value: string | null) =>
          value ? <span className="token-date">{dayjs(value).format("YYYY-MM-DD HH:mm:ss")}</span> : "—",
      },
      {
        title: t("sso.columnLastUsed"),
        dataIndex: "lastUsedAt",
        width: 160,
        render: (value: string | null) =>
          value ? <span className="token-date">{dayjs(value).format("YYYY-MM-DD HH:mm:ss")}</span> : "—",
      },
      {
        title: t("sso.columnExpires"),
        dataIndex: "expiresAt",
        width: 160,
        render: (value: string | null) =>
          value ? <span className="token-date">{dayjs(value).format("YYYY-MM-DD HH:mm")}</span> : "—",
      },
      {
        title: t("sso.columnDevice"),
        dataIndex: "userAgent",
        width: 190,
        render: (userAgent: string | null, record) => (
          <Tooltip title={userAgent || "—"}>
            <div className="sso-device-cell">
              <span>{record.ip || "—"}</span>
              <Typography.Text ellipsis className="sso-user-agent">
                {userAgent || "—"}
              </Typography.Text>
            </div>
          </Tooltip>
        ),
      },
      {
        title: t("sso.columnStatus"),
        dataIndex: "status",
        width: 96,
        render: (_: string, record) => (
          <Tag color={STATUS_COLORS[record.status] ?? "default"}>{statusLabel(record)}</Tag>
        ),
      },
      {
        title: t("sso.columnActions"),
        key: "actions",
        width: 96,
        fixed: "right",
        render: (_, record) => (
          <Popconfirm
            title={t("sso.deleteConfirm")}
            okText={t("common.delete")}
            cancelText={t("common.cancel")}
            okButtonProps={{ danger: true, loading: deleting === record.id }}
            onConfirm={() => void remove(record)}
          >
            <Button size="small" danger icon={<DeleteOutlined />} loading={deleting === record.id}>
              {t("common.delete")}
            </Button>
          </Popconfirm>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [deleting, t],
  );

  return (
    <section className="admin-detail-card">
      <div style={{ display: "flex", justifyContent: "flex-end", marginBottom: 12 }}>
        <Button icon={<ReloadOutlined />} onClick={() => void load()}>
          {t("sso.refresh")}
        </Button>
      </div>
      <ResponsiveTable<SsoSession>
        rowKey="id"
        size="middle"
        loading={loading}
        columns={columns}
        dataSource={sessions}
        pagination={{
          current: query.ssoPage,
          pageSize: query.ssoPageSize,
          total,
          showSizeChanger: true,
          showQuickJumper: true,
          pageSizeOptions: [10, 20, 50, 100],
          showTotal: (count) => t("sso.total", { total: count }),
          onChange: (page, pageSize) => {
            if (pageSize !== query.ssoPageSize) {
              setQuery({ ssoPage: 1, ssoPageSize: pageSize });
            } else {
              setQuery({ ssoPage: page });
            }
          },
        }}
        scroll={{ x: "max-content" }}
        locale={{
          emptyText: (
            <div className="token-empty">
              <GlobalOutlined />
              <strong>{t("sso.empty")}</strong>
              <span>{t("sso.adminEmptyHint")}</span>
            </div>
          ),
        }}
      />
    </section>
  );
}
