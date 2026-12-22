import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp, Button, Popconfirm, Tag, Tooltip, Typography } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { GlobalOutlined, LogoutOutlined, ReloadOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { oauthApi } from "../api/oauth";
import type { SsoSession } from "../api/types";
import { useTableQuery } from "../hooks/useTableQuery";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

/**
 * 账户设置 · 单点登录管理：普通用户只看到当前在线的 OAuth 2.1 单点登录会话，
 * 支持退出；分页参数同步到地址栏，支持直接通过 URL 查询。
 */
export function AccountSsoPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [sessions, setSessions] = useState<SsoSession[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [revoking, setRevoking] = useState<string | null>(null);
  const [query, setQuery] = useTableQuery({
    ssoPage: 1,
    ssoPageSize: 10,
  });

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const data = await oauthApi.ssoSessions({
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
  }, [message, query.ssoPage, query.ssoPageSize]);

  useEffect(() => {
    void load();
  }, [load]);

  const logout = async (record: SsoSession) => {
    setRevoking(record.id);
    try {
      await oauthApi.logoutSsoSession(record.id);
      message.success(t("sso.logoutSuccess"));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setRevoking(null);
    }
  };

  const resourceLabel = (scope: string) => {
    const key = `oauth.scope.${scope}`;
    const label = t(key);
    return label === key ? scope : label;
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
        title: t("sso.columnActions"),
        key: "actions",
        width: 110,
        fixed: "right",
        render: (_, record) => (
          <Popconfirm
            title={t("sso.logoutConfirm")}
            okText={t("sso.logout")}
            cancelText={t("common.cancel")}
            okButtonProps={{ danger: true, loading: revoking === record.id }}
            onConfirm={() => void logout(record)}
          >
            <Button size="small" danger icon={<LogoutOutlined />} loading={revoking === record.id}>
              {t("sso.logout")}
            </Button>
          </Popconfirm>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [revoking, t],
  );

  return (
    <div className="account-layout">
      <section className="setting-card account-tokens-card account-sso-card">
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
                <span>{t("sso.emptyHint")}</span>
              </div>
            ),
          }}
        />
      </section>
    </div>
  );
}
