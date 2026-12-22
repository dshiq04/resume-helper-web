import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp, Button, DatePicker, Input, Select, Space, Tag } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { ReloadOutlined } from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import { adminApi } from "../../api/admin";
import type { OperationType, UserOperationLog } from "../../api/types";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

const OPERATION_TYPES: OperationType[] = [
  "LOGIN",
  "LOGOUT",
  "REGISTER",
  "AGREEMENT",
  "PROFILE",
  "SECURITY",
  "APPLICATION",
  "PENDING_EVENT",
  "JOB_FAIR",
  "SHARE",
  "COLLECTION",
  "RESUME",
  "TOKEN",
  "STATS",
  "ACCOUNT",
  "MAINTENANCE",
  "ADMIN",
  "SYSTEM",
  "OTHER",
];

const TYPE_COLORS: Record<string, string> = {
  LOGIN: "green",
  LOGOUT: "default",
  REGISTER: "cyan",
  AGREEMENT: "purple",
  PROFILE: "geekblue",
  SECURITY: "orange",
  APPLICATION: "blue",
  PENDING_EVENT: "purple",
  JOB_FAIR: "geekblue",
  SHARE: "cyan",
  COLLECTION: "blue",
  RESUME: "magenta",
  TOKEN: "gold",
  STATS: "gold",
  ACCOUNT: "red",
  MAINTENANCE: "volcano",
  ADMIN: "volcano",
  SYSTEM: "cyan",
  OTHER: "default",
};

export function OperationLogTable({
  userId,
  embedded = false,
}: {
  userId?: string;
  embedded?: boolean;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [rows, setRows] = useState<UserOperationLog[]>([]);
  const [total, setTotal] = useState(0);
  // 操作记录筛选与分页写入地址栏，刷新后保持当前查询。
  const [query, setQuery] = useTableQuery({
    logType: "ALL",
    logKeyword: "",
    logFrom: "",
    logTo: "",
    logPage: 1,
    logPageSize: embedded ? 10 : 20,
  });
  const [loading, setLoading] = useState(true);
  const [keywordInput, setKeywordInput] = useState(query.logKeyword);

  useEffect(() => {
    setKeywordInput(query.logKeyword);
  }, [query.logKeyword]);

  // RangePicker 需要 Dayjs，URL 中仅保存日期文本，避免序列化时区问题。
  const range = useMemo<[Dayjs, Dayjs] | null>(
    () => (query.logFrom && query.logTo ? [dayjs(query.logFrom), dayjs(query.logTo)] : null),
    [query.logFrom, query.logTo],
  );

  const load = useCallback(() => {
    setLoading(true);
    const from = query.logFrom
      ? dayjs(query.logFrom).startOf("day").format("YYYY-MM-DDTHH:mm:ss")
      : undefined;
    const to = query.logTo
      ? dayjs(query.logTo).endOf("day").format("YYYY-MM-DDTHH:mm:ss")
      : undefined;
    void adminApi
      .operations({
        userId,
        type: query.logType,
        from,
        to,
        keyword: query.logKeyword || undefined,
        page: query.logPage,
        pageSize: query.logPageSize,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [
    message,
    query.logFrom,
    query.logKeyword,
    query.logPage,
    query.logPageSize,
    query.logTo,
    query.logType,
    userId,
  ]);

  useEffect(() => {
    load();
  }, [load]);

  const refresh = () => load();

  const typeOptions = useMemo(
    () => [
      { value: "ALL", label: t("common.all") },
      ...OPERATION_TYPES.map((value) => ({
        value,
        label: t(`admin.opType.${value}`),
      })),
    ],
    [t],
  );

  const columns: ColumnsType<UserOperationLog> = [
    {
      title: t("admin.opTime"),
      dataIndex: "createdAt",
      width: 160,
      render: (value: string) => (
        <span className="admin-op-time">{dayjs(value).format("YYYY-MM-DD HH:mm:ss")}</span>
      ),
    },
    ...(!userId
      ? [{
          title: t("admin.opUser"),
          key: "user",
          width: 180,
          render: (_: unknown, record: UserOperationLog) => (
            <div className="admin-operation-user">
              <strong>{record.username || `#${record.userId}`}</strong>
              <span>{record.displayName || "—"}</span>
            </div>
          ),
        } as ColumnsType<UserOperationLog>[number]]
      : []),
    {
      title: t("admin.opTypeLabel"),
      dataIndex: "operationType",
      width: 120,
      render: (value: string) => (
        <Tag color={TYPE_COLORS[value] ?? "default"}>
          {t(`admin.opType.${value}`) === `admin.opType.${value}`
            ? value
            : t(`admin.opType.${value}`)}
        </Tag>
      ),
    },
    {
      title: t("admin.opActionLabel"),
      dataIndex: "action",
      width: 100,
      render: (value?: string | null) => {
        if (!value) {
          return <span className="admin-muted">—</span>;
        }
        const key = `admin.action.${value}`;
        const label = t(key);
        return <Tag bordered={false}>{label === key ? value : label}</Tag>;
      },
    },
    {
      title: t("admin.opDescription"),
      dataIndex: "description",
      render: (value: string, record) => (
        <div className="admin-operation-desc">
          <strong>{value || "—"}</strong>
          {record.path && (
            <span>{record.method ? `${record.method} ` : ""}{record.path}</span>
          )}
        </div>
      ),
    },
    {
      title: t("admin.opIp"),
      dataIndex: "ip",
      width: 140,
      render: (value: string) => (
        <span className="admin-muted">{value || "—"}</span>
      ),
    },
  ];

  return (
    <section className={embedded ? "admin-card admin-operation-embedded" : "setting-card admin-card"}>
      <div className="admin-toolbar">
        <div className="admin-toolbar-left">
          {!userId && (
            <Input.Search
              allowClear
              placeholder={t("admin.opSearch")}
              style={{ width: 220 }}
              value={keywordInput}
              onChange={(event) => setKeywordInput(event.target.value)}
              onSearch={(value) => {
                setQuery({ logKeyword: value.trim(), logPage: 1 });
              }}
            />
          )}
          <Select
            value={query.logType}
            style={{ width: 140 }}
            options={typeOptions}
            onChange={(value) => {
              setQuery({ logType: value, logPage: 1 });
            }}
          />
          <DatePicker.RangePicker
            value={range}
            onChange={(values) => {
              setQuery({
                logFrom: values?.[0]?.format("YYYY-MM-DD") ?? "",
                logTo: values?.[1]?.format("YYYY-MM-DD") ?? "",
                logPage: 1,
              });
            }}
            placeholder={[t("admin.opFrom"), t("admin.opTo")]}
          />
        </div>
        <Space wrap>
          <span className="admin-muted">{total} {t("common.items")}</span>
          <Button icon={<ReloadOutlined />} onClick={refresh}>
            {t("admin.refresh")}
          </Button>
        </Space>
      </div>
      <ResponsiveTable<UserOperationLog>
        rowKey="id"
        size={embedded ? "small" : "middle"}
        loading={loading}
        columns={columns}
        dataSource={rows}
        scroll={{ x: userId ? 820 : 1040 }}
        locale={{ emptyText: t("admin.opEmpty") }}
        pagination={{
          current: query.logPage,
          pageSize: query.logPageSize,
          total,
          showSizeChanger: true,
          showQuickJumper: true,
          pageSizeOptions: [10, 20, 50, 100],
          onChange: (nextPage, nextSize) => {
            if (nextSize !== query.logPageSize) {
              setQuery({ logPage: 1, logPageSize: nextSize });
            } else {
              setQuery({ logPage: nextPage });
            }
          },
        }}
      />
    </section>
  );
}
