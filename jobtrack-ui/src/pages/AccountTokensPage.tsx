import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp,
  Button,
  DatePicker,
  Form,
  Input,
  Modal,
  Popconfirm,
  Segmented,
  Select,
  Switch,
  Table,
  Tag,
  Tooltip,
  Typography,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  CheckCircleFilled,
  CloseOutlined,
  CopyOutlined,
  DeleteOutlined,
  InboxOutlined,
  PlusOutlined,
  ReloadOutlined,
} from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import { accountApi } from "../api/account";
import type { AccessToken, AccessTokenLog, TokenResource, TokenScope } from "../api/types";
import { useTableQuery } from "../hooks/useTableQuery";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

interface CreateValues {
  name?: string;
  scope: TokenScope;
  resources: TokenResource[];
  permanent: boolean;
  expiresOn?: Dayjs;
}

const SCOPE_COLORS: Record<TokenScope, string> = {
  read: "blue",
  write: "orange",
  readwrite: "green",
};

const LOG_COLORS: Record<AccessTokenLog["result"], string> = {
  valid: "green",
  invalid: "red",
  expired: "orange",
  disabled: "default",
  banned: "red",
  maintenance: "volcano",
};

const ALL_RESOURCES: TokenResource[] = ["applications", "resumes", "statistics", "profile"];

export function AccountTokensPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<CreateValues>();
  const [tokens, setTokens] = useState<AccessToken[]>([]);
  const [loading, setLoading] = useState(true);
  const [createOpen, setCreateOpen] = useState(false);
  const [creating, setCreating] = useState(false);
  const [created, setCreated] = useState<AccessToken | null>(null);
  const [logs, setLogs] = useState<AccessTokenLog[]>([]);
  const [logsLoading, setLogsLoading] = useState(true);
  // 调用记录的筛选与分页同步到地址栏，刷新后保持当前查询。
  const [logQuery, setLogQuery] = useTableQuery({
    tokenLogName: "",
    tokenLogResult: "",
    tokenLogPage: 1,
    tokenLogPageSize: 10,
  });
  const [logTotal, setLogTotal] = useState(0);
  const [logNameInput, setLogNameInput] = useState(logQuery.tokenLogName);

  useEffect(() => {
    setLogNameInput(logQuery.tokenLogName);
  }, [logQuery.tokenLogName]);

  const loadLogs = useCallback(() => {
    setLogsLoading(true);
    void accountApi
      .tokenLogs({
        page: logQuery.tokenLogPage,
        pageSize: logQuery.tokenLogPageSize,
        name: logQuery.tokenLogName || undefined,
        result: logQuery.tokenLogResult || undefined,
      })
      .then((data) => {
        setLogs(data.items);
        setLogTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLogsLoading(false));
  }, [logQuery.tokenLogName, logQuery.tokenLogPage, logQuery.tokenLogPageSize, logQuery.tokenLogResult, message]);

  useEffect(() => {
    void accountApi
      .tokens()
      .then(setTokens)
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message]);

  useEffect(() => {
    loadLogs();
  }, [loadLogs]);

  const toggleToken = async (record: AccessToken, enabled: boolean) => {
    try {
      const updated = await accountApi.updateTokenStatus(record.id, enabled);
      setTokens((list) => list.map((item) => (item.id === updated.id ? updated : item)));
      message.success(enabled ? t("tokens.enabled") : t("tokens.disabled"));
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const scopeLabel = (scope: TokenScope) => {
    if (scope === "read") return t("tokens.scopeRead");
    if (scope === "write") return t("tokens.scopeWrite");
    return t("tokens.scopeReadwrite");
  };

  const resourceLabel = (resource: TokenResource) => {
    if (resource === "applications") return t("tokens.resourceApplications");
    if (resource === "resumes") return t("tokens.resourceResumes");
    if (resource === "statistics") return t("tokens.resourceStatistics");
    return t("tokens.resourceProfile");
  };

  const logResultLabel = (result: AccessTokenLog["result"]) => {
    if (result === "valid") return t("tokens.logValid");
    if (result === "expired") return t("tokens.logExpired");
    if (result === "disabled") return t("tokens.logDisabled");
    if (result === "banned") return t("admin.logBanned");
    if (result === "maintenance") return t("admin.logMaintenance");
    return t("tokens.logInvalid");
  };

  const resourceOptions = ALL_RESOURCES.map((value) => ({
    value,
    label: resourceLabel(value),
  }));

  const openCreate = () => {
    setCreateOpen(true);
  };

  // 弹窗打开、表单挂载后再重置并写入默认值，避免在表单未挂载时调用 form 方法。
  useEffect(() => {
    if (!createOpen) return;
    form.resetFields();
    form.setFieldsValue({
      scope: "readwrite",
      resources: ALL_RESOURCES,
      permanent: false,
      expiresOn: dayjs().add(30, "day"),
    });
  }, [createOpen, form]);

  const createToken = async (values: CreateValues) => {
    setCreating(true);
    try {
      const token = await accountApi.createToken({
        name: values.name?.trim(),
        scope: values.scope,
        resources: values.resources,
        expiresOn: values.permanent ? null : values.expiresOn?.format("YYYY-MM-DD"),
      });
      setTokens((list) => [token, ...list]);
      setCreated(token);
      setCreateOpen(false);
      message.success(t("tokens.created"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setCreating(false);
    }
  };

  const deleteToken = async (id: string) => {
    try {
      await accountApi.deleteToken(id);
      setTokens((list) => list.filter((item) => item.id !== id));
      if (created?.id === id) {
        setCreated(null);
      }
      message.success(t("tokens.deleted"));
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const columns = useMemo<ColumnsType<AccessToken>>(
    () => [
      {
        title: t("tokens.columnName"),
        dataIndex: "name",
        render: (name: string) => <strong className="token-name">{name}</strong>,
      },
      {
        title: t("tokens.columnScope"),
        dataIndex: "scope",
        width: 96,
        render: (scope: TokenScope) => (
          <Tag color={SCOPE_COLORS[scope]}>{scopeLabel(scope)}</Tag>
        ),
      },
      {
        title: t("tokens.columnStatus"),
        dataIndex: "enabled",
        width: 80,
        render: (enabled: boolean, record) => (
          <Switch
            size="small"
            checked={enabled}
            onChange={(checked) => void toggleToken(record, checked)}
          />
        ),
      },
      {
        title: t("tokens.columnResources"),
        dataIndex: "resources",
        width: 190,
        render: (resources: TokenResource[]) => (
          <span className="token-resources">
            {(resources ?? []).map((item) => (
              <Tag key={item} bordered={false}>
                {resourceLabel(item)}
              </Tag>
            ))}
          </span>
        ),
      },
      {
        title: t("tokens.columnCode"),
        dataIndex: "codeMasked",
        render: (masked: string) => <Typography.Text code>{masked || "—"}</Typography.Text>,
      },
      {
        title: t("tokens.columnExpires"),
        dataIndex: "expiresOn",
        width: 130,
        render: (expiresOn: string | null) => {
          if (!expiresOn) {
            return <Tag>{t("tokens.permanent")}</Tag>;
          }
          const expired = dayjs(expiresOn).endOf("day").isBefore(dayjs());
          return expired ? (
            <Tag color="red">{t("tokens.expired")}</Tag>
          ) : (
            <span className="token-date">{expiresOn}</span>
          );
        },
      },
      {
        title: t("tokens.columnLastUsed"),
        dataIndex: "lastUsedAt",
        width: 150,
        render: (value: string | null) =>
          value ? (
            <span className="token-date">{dayjs(value).format("YYYY-MM-DD HH:mm")}</span>
          ) : (
            <span className="token-date">—</span>
          ),
      },
      {
        title: t("tokens.columnActions"),
        key: "actions",
        width: 70,
        align: "center",
        fixed: "right",
        render: (_, record) => (
          <Tooltip title={t("common.delete")}>
            <span className="table-action-wrap">
              <Popconfirm
                title={t("tokens.deleteConfirm")}
                okText={t("common.confirm")}
                cancelText={t("common.cancel")}
                okButtonProps={{ danger: true }}
                onConfirm={() => void deleteToken(record.id)}
              >
                <Button type="text" danger size="small" icon={<DeleteOutlined />} />
              </Popconfirm>
            </span>
          </Tooltip>
        ),
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [created, t],
  );

  const logColumns = useMemo<ColumnsType<AccessTokenLog>>(
    () => [
      {
        title: t("tokens.logsTime"),
        dataIndex: "createdAt",
        width: 150,
        render: (value: string) =>
          value ? dayjs(value).format("YYYY-MM-DD HH:mm:ss") : "—",
      },
      {
        title: t("tokens.columnCode"),
        dataIndex: "codePrefix",
        render: (_: string, record) => (
          <span className="token-log-code">
            <strong>{record.tokenName || "—"}</strong>
            <span>{record.codePrefix ? `${record.codePrefix}…` : "—"}</span>
          </span>
        ),
      },
      {
        title: t("tokens.logsResult"),
        dataIndex: "result",
        width: 100,
        render: (result: AccessTokenLog["result"]) => (
          <Tag color={LOG_COLORS[result]}>{logResultLabel(result)}</Tag>
        ),
      },
      {
        title: t("tokens.columnScope"),
        dataIndex: "scope",
        width: 90,
        render: (scope: TokenScope | null) => (scope ? scopeLabel(scope) : "—"),
      },
      {
        title: t("tokens.columnResources"),
        dataIndex: "resources",
        width: 180,
        render: (resources: TokenResource[]) => (
          <span className="token-resources">
            {(resources ?? []).map((item) => (
              <Tag key={item} bordered={false}>
                {resourceLabel(item)}
              </Tag>
            ))}
          </span>
        ),
      },
      {
        title: t("tokens.logsIp"),
        dataIndex: "ip",
        width: 130,
        render: (ip: string | null) => <span className="token-date">{ip || "—"}</span>,
      },
    ],
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [t],
  );

  return (
    <div className="account-layout">
      <section className="setting-card account-tokens-card">
        <div className="account-tokens-head">
          <div>
            <h2>{t("tokens.title")}</h2>
            <p className="setting-hint">{t("tokens.hint")}</p>
          </div>
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {t("tokens.generate")}
          </Button>
        </div>

        {created && (
          <div className="token-created">
            <CheckCircleFilled />
            <div>
              <strong>{t("tokens.created")}</strong>
              <p>{t("tokens.createdHint")}</p>
              <Typography.Text
                code
                copyable={{ text: created.code ?? "", tooltips: [t("tokens.copy"), t("tokens.copied")] }}
                className="token-code"
              >
                {created.code}
              </Typography.Text>
            </div>
            <Button
              type="text"
              size="small"
              icon={<CloseOutlined />}
              onClick={() => setCreated(null)}
            />
          </div>
        )}

        <Table<AccessToken>
          rowKey="id"
          size="middle"
          loading={loading}
          columns={columns}
          dataSource={tokens}
          pagination={false}
          scroll={{ x: "max-content" }}
          locale={{
            emptyText: (
              <div className="token-empty">
                <InboxOutlined />
                <strong>{t("tokens.empty")}</strong>
                <span>{t("tokens.emptyHint")}</span>
              </div>
            ),
          }}
        />
      </section>

      <section className="setting-card account-logs-card">
        <div className="account-tokens-head">
          <div>
            <h2>{t("tokens.logsTitle")}</h2>
            <p className="setting-hint">{t("tokens.logsHint")}</p>
          </div>
          <div className="token-log-actions">
            <Input.Search
              allowClear
              placeholder={t("tokens.logNameFilter")}
              style={{ width: 170 }}
              value={logNameInput}
              onChange={(event) => setLogNameInput(event.target.value)}
              onSearch={(value) => {
                setLogQuery({ tokenLogName: value, tokenLogPage: 1 });
              }}
            />
            <Select
              value={logQuery.tokenLogResult}
              style={{ width: 130 }}
              onChange={(value) => {
                setLogQuery({ tokenLogResult: value, tokenLogPage: 1 });
              }}
              options={[
                { value: "", label: t("tokens.allResults") },
                { value: "valid", label: t("tokens.logValid") },
                { value: "invalid", label: t("tokens.logInvalid") },
                { value: "expired", label: t("tokens.logExpired") },
                { value: "disabled", label: t("tokens.logDisabled") },
                { value: "banned", label: t("admin.logBanned") },
                { value: "maintenance", label: t("admin.logMaintenance") },
              ]}
            />
            <Button icon={<ReloadOutlined />} onClick={loadLogs}>
              {t("tokens.refresh")}
            </Button>
          </div>
        </div>
        <Table<AccessTokenLog>
          rowKey="id"
          size="middle"
          loading={logsLoading}
          columns={logColumns}
          dataSource={logs}
          pagination={{
            current: logQuery.tokenLogPage,
            pageSize: logQuery.tokenLogPageSize,
            total: logTotal,
            showSizeChanger: true,
            showQuickJumper: true,
            pageSizeOptions: [10, 20, 50, 100],
            showTotal: (total) => t("tokens.logTotal", { total }),
            onChange: (page, size) => {
              if (size !== logQuery.tokenLogPageSize) {
                setLogQuery({ tokenLogPage: 1, tokenLogPageSize: size });
              } else {
                setLogQuery({ tokenLogPage: page });
              }
            },
          }}
          scroll={{ x: 860 }}
          locale={{
            emptyText: (
              <div className="token-empty">
                <InboxOutlined />
                <strong>{t("tokens.logsEmpty")}</strong>
              </div>
            ),
          }}
        />
      </section>

      <section className="setting-card token-api-card">
        <div className="setting-card-head">
          <h2>{t("tokens.validationApi")}</h2>
        </div>
        <p className="setting-hint">{t("tokens.validationApiHint")}</p>
        <div className="token-api-grid">
          <pre>{`POST /api/tokens/validate\nContent-Type: application/json\n\n{ "code": "rt_..." }`}</pre>
          <pre>{`{\n  "valid": true,\n  "scope": "readwrite",\n  "expiresOn": "2026-12-31",\n  "username": "admin",\n  "displayName": "管理员"\n}`}</pre>
        </div>
      </section>

      <Modal
        open={createOpen}
        title={t("tokens.createTitle")}
        confirmLoading={creating}
        okText={t("tokens.generate")}
        cancelText={t("common.cancel")}
        onCancel={() => setCreateOpen(false)}
        onOk={() => form.submit()}
        destroyOnHidden
      >
        <Form form={form} layout="vertical" onFinish={createToken} requiredMark={false}>
          <Form.Item name="name" label={t("tokens.name")}>
            <Input
              maxLength={64}
              placeholder={t("tokens.namePlaceholder")}
              prefix={<CopyOutlined />}
            />
          </Form.Item>
          <Form.Item name="scope" label={t("tokens.scope")} rules={[{ required: true }]}>
            <Segmented
              block
              options={[
                { value: "read", label: t("tokens.scopeRead") },
                { value: "write", label: t("tokens.scopeWrite") },
                { value: "readwrite", label: t("tokens.scopeReadwrite") },
              ]}
            />
          </Form.Item>
          <Form.Item
            noStyle
            shouldUpdate={(prev, next) => prev.scope !== next.scope}
          >
            {({ getFieldValue }) => {
              const scope = getFieldValue("scope") as TokenScope | undefined;
              const hint =
                scope === "read"
                  ? t("tokens.scopeReadHint")
                  : scope === "write"
                    ? t("tokens.scopeWriteHint")
                    : t("tokens.scopeReadwriteHint");
              return <p className="modal-lead token-scope-hint">{hint}</p>;
            }}
          </Form.Item>
          <Form.Item
            name="resources"
            label={t("tokens.resources")}
            rules={[{ required: true, message: t("tokens.resources") }]}
          >
            <Select mode="multiple" allowClear options={resourceOptions} />
          </Form.Item>
          <Form.Item name="permanent" label={t("tokens.neverExpire")} valuePropName="checked">
            <Switch size="small" />
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(prev, next) => prev.permanent !== next.permanent}>
            {({ getFieldValue }) =>
              !getFieldValue("permanent") && (
                <Form.Item
                  name="expiresOn"
                  label={t("tokens.expiresOn")}
                  rules={[{ required: true, message: t("tokens.expiresOn") }]}
                >
                  <DatePicker
                    style={{ width: "100%" }}
                    disabledDate={(date) => date.isBefore(dayjs().startOf("day"))}
                  />
                </Form.Item>
              )
            }
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
