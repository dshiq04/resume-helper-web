import { useCallback, useEffect, useMemo, useState } from "react";
import { Alert, App as AntdApp, Button, Form, Input, Spin } from "antd";
import {
  DatabaseOutlined,
  FieldTimeOutlined,
  HddOutlined,
  ReloadOutlined,
  SafetyCertificateOutlined,
  ThunderboltOutlined,
  UserOutlined,
} from "@ant-design/icons";
import { configApi } from "../../api/config";
import { monitorApi, type MonitorSnapshot } from "../../api/monitor";
import { PageHeader } from "../../components/PageHeader";
import { useAuth } from "../../context/AuthContext";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";
import { isAdminUser } from "../../utils/permissions";

const TOKEN_KEY = "jobtrack.monitorToken";

function bytes(value?: number | null) {
  if (value == null) return "—";
  const units = ["B", "KB", "MB", "GB", "TB"];
  let size = value;
  let index = 0;
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024;
    index += 1;
  }
  return `${size.toFixed(size >= 100 ? 0 : 1)} ${units[index]}`;
}

function duration(seconds?: number) {
  if (seconds == null) return "—";
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) return `${days}d ${hours}h`;
  if (hours > 0) return `${hours}h ${minutes}m`;
  return `${minutes}m`;
}

function percent(value?: number | null) {
  return value == null ? "—" : `${value.toFixed(1)}%`;
}

export function AdminMonitorPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const { user } = useAuth();
  const allowed = isAdminUser(user);
  const [enabled, setEnabled] = useState<boolean | null>(null);
  const [token, setToken] = useState(() => sessionStorage.getItem(TOKEN_KEY) ?? "");
  const [snapshot, setSnapshot] = useState<MonitorSnapshot | null>(null);
  const [loading, setLoading] = useState(false);
  const [loginLoading, setLoginLoading] = useState(false);

  useEffect(() => {
    void configApi
      .get()
      .then((config) => setEnabled(Boolean(config.monitorEnabled)))
      .catch(() => setEnabled(false));
  }, []);

  const load = useCallback(
    async (value: string) => {
      setLoading(true);
      try {
        const data = await monitorApi.overview(value);
        setSnapshot(data);
      } catch (error) {
        message.error(errorMessage(error));
        sessionStorage.removeItem(TOKEN_KEY);
        setToken("");
      } finally {
        setLoading(false);
      }
    },
    [message],
  );

  useEffect(() => {
    if (!token) return;
    void load(token);
    const timer = window.setInterval(() => void load(token), 15_000);
    return () => window.clearInterval(timer);
  }, [load, token]);

  const login = async (values: { username: string; password: string }) => {
    setLoginLoading(true);
    try {
      const data = await monitorApi.login(values.username, values.password);
      sessionStorage.setItem(TOKEN_KEY, data.token);
      setToken(data.token);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoginLoading(false);
    }
  };

  const logout = async () => {
    try {
      if (token) await monitorApi.logout(token);
    } finally {
      sessionStorage.removeItem(TOKEN_KEY);
      setToken("");
      setSnapshot(null);
    }
  };

  const tiles = useMemo(() => {
    if (!snapshot) return [];
    return [
      {
        key: "cpu",
        icon: <ThunderboltOutlined />,
        label: t("monitor.cpu"),
        value: percent(snapshot.system.cpuUsage),
        note: `${snapshot.system.processors} vCPU · load ${snapshot.system.loadAverage ?? "—"}`,
      },
      {
        key: "heap",
        icon: <HddOutlined />,
        label: t("monitor.heap"),
        value: `${bytes(snapshot.jvm.heapUsed)} / ${bytes(snapshot.jvm.heapMax)}`,
        note: `${t("monitor.threads")} ${snapshot.jvm.threadCount} · daemon ${snapshot.jvm.daemonThreadCount}`,
      },
      {
        key: "database",
        icon: <DatabaseOutlined />,
        label: t("monitor.database"),
        value: snapshot.database.connected ? t("monitor.connected") : t("monitor.disconnected"),
        note: `${snapshot.database.latencyMs} ms · ${t("monitor.pool")} ${
          snapshot.database.active ?? 0
        }/${snapshot.database.total ?? 0}`,
      },
      {
        key: "redis",
        icon: <SafetyCertificateOutlined />,
        label: t("monitor.redis"),
        value: !snapshot.redis.enabled
          ? "—"
          : snapshot.redis.connected
            ? t("monitor.connected")
            : t("monitor.disconnected"),
        note: `${snapshot.redis.mode} · ${snapshot.redis.host} · ${t("monitor.latency")} ${
          snapshot.redis.latencyMs ?? "—"
        } ms`,
      },
      {
        key: "sessions",
        icon: <UserOutlined />,
        label: t("monitor.sessions"),
        value: snapshot.sessions.online == null ? "—" : String(snapshot.sessions.online),
        note: `${snapshot.sessions.mode}`,
      },
      {
        key: "storage",
        icon: <HddOutlined />,
        label: t("monitor.storage"),
        value: percent(snapshot.storage.usablePercent),
        note: `${bytes(snapshot.storage.free)} ${t("monitor.free")} / ${bytes(
          snapshot.storage.total,
        )} ${t("monitor.total")}`,
      },
      {
        key: "uptime",
        icon: <FieldTimeOutlined />,
        label: t("monitor.uptime"),
        value: duration(snapshot.application.uptimeSeconds),
        note: `Java ${snapshot.application.javaVersion} · PID ${snapshot.application.pid}`,
      },
      {
        key: "memory",
        icon: <HddOutlined />,
        label: t("monitor.memory"),
        value: `${bytes(snapshot.system.memoryUsed)} / ${bytes(snapshot.system.memoryTotal)}`,
        note: `${snapshot.system.os} · ${snapshot.system.arch}`,
      },
    ];
  }, [snapshot, t]);

  if (!allowed) {
    return <Alert type="warning" showIcon message={t("monitor.noPermission")} />;
  }

  if (enabled === null) {
    return (
      <div className="page-loading">
        <Spin />
      </div>
    );
  }

  if (!enabled) {
    return <Alert type="info" showIcon message={t("monitor.disabled")} />;
  }

  if (!token) {
    return (
      <>
        <PageHeader
          eyebrow={t("admin.group")}
          title={t("monitor.title")}
          subtitle={t("monitor.subtitle")}
        />
        <section className="setting-card" style={{ maxWidth: 420 }}>
          <div className="setting-card-head">
            <SafetyCertificateOutlined />
            <h2>{t("monitor.loginTitle")}</h2>
          </div>
          <p className="setting-hint">{t("monitor.loginHint")}</p>
          <Form layout="vertical" onFinish={login} requiredMark={false}>
            <Form.Item
              name="username"
              label={t("monitor.username")}
              initialValue="admin"
              rules={[{ required: true }]}
            >
              <Input autoComplete="username" />
            </Form.Item>
            <Form.Item
              name="password"
              label={t("monitor.password")}
              rules={[{ required: true }]}
            >
              <Input.Password autoComplete="current-password" />
            </Form.Item>
            <Button type="primary" htmlType="submit" loading={loginLoading} block>
              {t("monitor.login")}
            </Button>
          </Form>
        </section>
      </>
    );
  }

  return (
    <>
      <PageHeader
        eyebrow={t("admin.group")}
        title={t("monitor.title")}
        subtitle={t("monitor.subtitle")}
        actions={
          <div className="head-actions">
            <Button icon={<ReloadOutlined />} loading={loading} onClick={() => void load(token)}>
              {t("monitor.refresh")}
            </Button>
            <Button onClick={() => void logout()}>{t("monitor.logout")}</Button>
          </div>
        }
      />
      {!snapshot ? (
        <div className="page-loading">
          <Spin />
        </div>
      ) : (
        <>
          <div className="metric-row monitor-grid">
            {tiles.map((tile) => (
              <div className="metric-card" key={tile.key}>
                <span className="metric-label">
                  {tile.icon} {tile.label}
                </span>
                <strong className="metric-value">{tile.value}</strong>
                <span className="metric-note">{tile.note}</span>
              </div>
            ))}
          </div>
          <section className="setting-card">
            <div className="setting-card-head">
              <DatabaseOutlined />
              <h2>{t("monitor.database")}</h2>
            </div>
            <dl className="fact-list compact">
              <div className="fact-row">
                <dt>{t("monitor.connected")}</dt>
                <dd>{snapshot.database.connected ? "✓" : snapshot.database.message ?? "✗"}</dd>
              </div>
              <div className="fact-row">
                <dt>{t("monitor.pool")}</dt>
                <dd>
                  {snapshot.database.poolName ?? "—"} · active {snapshot.database.active ?? "—"} ·
                  idle {snapshot.database.idle ?? "—"} · waiting{" "}
                  {snapshot.database.waiting ?? "—"}
                </dd>
              </div>
              <div className="fact-row">
                <dt>{t("monitor.generatedAt")}</dt>
                <dd>{snapshot.generatedAt}</dd>
              </div>
            </dl>
          </section>
        </>
      )}
    </>
  );
}
