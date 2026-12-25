import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp, Button, DatePicker, Popconfirm, Select, Space, Tag, Tooltip, Typography } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { DeleteOutlined, GlobalOutlined, LogoutOutlined, ReloadOutlined } from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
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
  const { message, modal } = AntdApp.useApp();
  const [sessions, setSessions] = useState<SsoSession[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [deleting, setDeleting] = useState<string | null>(null);
  const [revoking, setRevoking] = useState<string | null>(null);
  const [selectedRowKeys, setSelectedRowKeys] = useState<string[]>([]);
  const [batchLoading, setBatchLoading] = useState(false);
  const [allSessions, setAllSessions] = useState<SsoSession[]>([]);
  const [query, setQuery] = useTableQuery({
    ssoPage: 1,
    ssoPageSize: 10,
    ssoClients: "",
    ssoScopes: "",
    ssoFrom: "",
    ssoTo: "",
  });
  const clientIds = useMemo(
    () => query.ssoClients.split(",").map((item) => item.trim()).filter(Boolean),
    [query.ssoClients],
  );
  const scopes = useMemo(
    () => query.ssoScopes.split(",").map((item) => item.trim()).filter(Boolean),
    [query.ssoScopes],
  );
  const range = useMemo<[Dayjs, Dayjs] | null>(
    () => (query.ssoFrom && query.ssoTo ? [dayjs(query.ssoFrom), dayjs(query.ssoTo)] : null),
    [query.ssoFrom, query.ssoTo],
  );
  const clientOptions = useMemo(() => {
    const map = new Map<string, string>();
    allSessions.forEach((item) => {
      if (!item.clientId || map.has(item.clientId)) return;
      map.set(item.clientId, item.clientName ? `${item.clientName} (${item.clientId})` : item.clientId);
    });
    return [...map.entries()].map(([value, label]) => ({ value, label }));
  }, [allSessions]);
  const scopeOptions = useMemo(() => {
    const values = new Set<string>();
    allSessions.forEach((item) => (item.scopes ?? []).forEach((scope) => values.add(scope)));
    return [...values].map((value) => {
      const key = `oauth.scope.${value}`;
      const label = t(key);
      return { value, label: label === key ? value : label };
    });
  }, [allSessions, t]);

  // 额外加载一次全部会话用于生成客户端与授权范围筛选下拉选项。
  useEffect(() => {
    void adminApi
      .ssoSessions(userId, { page: 1, pageSize: 100 })
      .then((data) => setAllSessions(data.items))
      .catch(() => setAllSessions([]));
  }, [userId]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const data = await adminApi.ssoSessions(userId, {
        page: query.ssoPage,
        pageSize: query.ssoPageSize,
        clientIds: clientIds.length > 0 ? clientIds : undefined,
        scopes: scopes.length > 0 ? scopes : undefined,
        from: query.ssoFrom || undefined,
        to: query.ssoTo || undefined,
      });
      setSessions(data.items);
      setTotal(data.total);
      setSelectedRowKeys((current) =>
        current.filter((key) => data.items.some((session) => session.id === key)),
      );
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [
    clientIds,
    message,
    query.ssoFrom,
    query.ssoPage,
    query.ssoPageSize,
    query.ssoTo,
    scopes,
    userId,
  ]);

  useEffect(() => {
    void load();
  }, [load]);

  const logout = async (record: SsoSession) => {
    setRevoking(record.id);
    try {
      await adminApi.logoutSsoSession(userId, record.id);
      message.success(t("sso.logoutSuccess"));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setRevoking(null);
    }
  };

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

  const selectedIdSet = useMemo(() => new Set(selectedRowKeys), [selectedRowKeys]);
  const selectedSessions = useMemo(
    () => sessions.filter((session) => selectedIdSet.has(session.id)),
    [sessions, selectedIdSet],
  );
  const activeSelectedSessions = selectedSessions.filter(
    (session) => session.active && session.status === "ACTIVE",
  );

  const batchLogout = () => {
    const ids = activeSelectedSessions.map((session) => session.id);
    if (ids.length === 0) return;
    modal.confirm({
      title: t("sso.batchLogoutTitle"),
      content: t("sso.batchLogoutConfirm", { count: ids.length }),
      okText: t("sso.batchLogout"),
      cancelText: t("common.cancel"),
      okButtonProps: { danger: true },
      onOk: async () => {
        setBatchLoading(true);
        try {
          const result = await adminApi.batchLogoutSsoSessions(userId, ids);
          message.success(t("sso.batchLogoutSuccess", { count: result.revoked }));
          setSelectedRowKeys([]);
          await load();
        } catch (error) {
          message.error(errorMessage(error));
        } finally {
          setBatchLoading(false);
        }
      },
    });
  };

  const batchDelete = () => {
    const ids = selectedSessions.map((session) => session.id);
    if (ids.length === 0) return;
    modal.confirm({
      title: t("sso.batchDeleteTitle"),
      content: t("sso.batchDeleteConfirm", { count: ids.length }),
      okText: t("common.delete"),
      cancelText: t("common.cancel"),
      okButtonProps: { danger: true },
      onOk: async () => {
        setBatchLoading(true);
        try {
          const result = await adminApi.batchDeleteSsoSessions(userId, ids);
          message.success(t("sso.batchDeleteSuccess", { count: result.deleted }));
          setSelectedRowKeys([]);
          if (query.ssoPage > 1 && result.deleted >= sessions.length) {
            setQuery({ ssoPage: query.ssoPage - 1 });
          } else {
            await load();
          }
        } catch (error) {
          message.error(errorMessage(error));
        } finally {
          setBatchLoading(false);
        }
      },
    });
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
        width: 190,
        fixed: "right",
        render: (_, record) => (
          <Space size={4}>
            {record.active && (
              <Popconfirm
                title={t("sso.logoutConfirm")}
                okText={t("sso.logout")}
                cancelText={t("common.cancel")}
                okButtonProps={{ danger: true, loading: revoking === record.id }}
                onConfirm={() => void logout(record)}
              >
                <Button
                  size="small"
                  danger
                  icon={<LogoutOutlined />}
                  loading={revoking === record.id}
                >
                  {t("sso.logout")}
                </Button>
              </Popconfirm>
            )}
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
          </Space>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [deleting, revoking, t],
  );

  return (
    <section className="admin-detail-card">
      <div className="admin-toolbar admin-user-sso-toolbar">
        <div className="admin-toolbar-left">
          <Select
            mode="multiple"
            allowClear
            style={{ minWidth: 220 }}
            placeholder={t("sso.filterClient")}
            value={clientIds}
            onChange={(values: string[]) =>
              setQuery({ ssoClients: values.join(","), ssoPage: 1 })
            }
            options={clientOptions}
          />
          <Select
            mode="multiple"
            allowClear
            style={{ minWidth: 220 }}
            placeholder={t("sso.filterScope")}
            value={scopes}
            onChange={(values: string[]) =>
              setQuery({ ssoScopes: values.join(","), ssoPage: 1 })
            }
            options={scopeOptions}
          />
          <DatePicker.RangePicker
            showTime
            value={range}
            placeholder={[t("sso.filterLoginFrom"), t("sso.filterLoginTo")]}
            onChange={(values) => {
              if (values?.[0] && values?.[1]) {
                setQuery({
                  ssoFrom: values[0].format("YYYY-MM-DDTHH:mm:ss"),
                  ssoTo: values[1].format("YYYY-MM-DDTHH:mm:ss"),
                  ssoPage: 1,
                });
              } else {
                setQuery({ ssoFrom: "", ssoTo: "", ssoPage: 1 });
              }
            }}
          />
        </div>
        <div className="admin-toolbar-right">
          {selectedRowKeys.length > 0 && (
            <Tag color="blue">{t("sso.selectedCount", { count: selectedRowKeys.length })}</Tag>
          )}
          <Button
            danger
            icon={<LogoutOutlined />}
            disabled={activeSelectedSessions.length === 0 || batchLoading}
            onClick={batchLogout}
          >
            {t("sso.batchLogout")}
            {activeSelectedSessions.length > 0 ? ` (${activeSelectedSessions.length})` : ""}
          </Button>
          <Button
            danger
            icon={<DeleteOutlined />}
            disabled={selectedRowKeys.length === 0 || batchLoading}
            onClick={batchDelete}
          >
            {t("sso.batchDelete")}
            {selectedRowKeys.length > 0 ? ` (${selectedRowKeys.length})` : ""}
          </Button>
          <Button icon={<ReloadOutlined />} onClick={() => void load()}>
            {t("sso.refresh")}
          </Button>
        </div>
      </div>
      <ResponsiveTable<SsoSession>
        rowKey="id"
        size="middle"
        loading={loading}
        columns={columns}
        dataSource={sessions}
        rowSelection={{
          selectedRowKeys,
          onChange: (keys) => setSelectedRowKeys(keys.map(String)),
        }}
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
