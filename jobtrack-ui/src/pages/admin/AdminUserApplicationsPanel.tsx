import { useCallback, useEffect, useState } from "react";
import {
  App as AntdApp, Button, Input, Popconfirm, Select, Tag, Tooltip } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { DeleteOutlined, EditOutlined, EyeOutlined, PlusOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import { useNavigate } from "react-router-dom";
import { adminApi } from "../../api/admin";
import type { Application, Category, Status } from "../../api/types";
import { ApplicationFormDrawer } from "../../components/ApplicationFormDrawer";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

const CATEGORIES: Category[] = ["spring", "autumn", "internship", "social"];
const STATUSES: Status[] = [
  "pending",
  "screening",
  "written",
  "interview",
  "offer",
  "rejected",
];

export function AdminUserApplicationsPanel({ userId }: { userId: string }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const navigate = useNavigate();
  const [rows, setRows] = useState<Application[]>([]);
  const [loading, setLoading] = useState(true);
  // 搜索、分类、状态与分页同步到地址栏，刷新后保持当前查询。
  const [query, setQuery] = useTableQuery<{
    appSearch: string;
    appCategory: Category | "all";
    appStatus: Status | "all";
    appPage: number;
    appPageSize: number;
  }>({
    appSearch: "",
    appCategory: "all",
    appStatus: "all",
    appPage: 1,
    appPageSize: 10,
  });
  const [total, setTotal] = useState(0);
  const [searchInput, setSearchInput] = useState(query.appSearch);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Application | null>(null);

  useEffect(() => {
    setSearchInput(query.appSearch);
  }, [query.appSearch]);

  const load = useCallback(() => {
    setLoading(true);
    void adminApi
      .applications(userId, {
        search: query.appSearch || undefined,
        category: query.appCategory,
        status: query.appStatus,
        page: query.appPage,
        pageSize: query.appPageSize,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [
    message,
    query.appCategory,
    query.appPage,
    query.appPageSize,
    query.appSearch,
    query.appStatus,
    userId,
  ]);

  useEffect(() => {
    load();
  }, [load]);

  const openCreate = () => {
    setEditing(null);
    setFormOpen(true);
  };

  const openEdit = (record: Application) => {
    setEditing(record);
    setFormOpen(true);
  };

  const remove = async (record: Application) => {
    try {
      await adminApi.deleteApplication(userId, record.id);
      message.success(t("admin.applicationDeleted"));
      load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const openDetail = (record: Application) => {
    navigate(`/admin/users/${userId}/applications/${record.id}`);
  };

  const columns: ColumnsType<Application> = [
    {
      title: t("field.company"),
      dataIndex: "companyName",
      width: 200,
      render: (value: string, record) => (
        <div className="admin-app-company">
          <button
            type="button"
            className="admin-app-link"
            onClick={() => openDetail(record)}
          >
            <strong>{value}</strong>
          </button>
          {record.link && (
            <a href={record.link} target="_blank" rel="noreferrer">{record.link}</a>
          )}
        </div>
      ),
    },
    {
      title: t("field.category"),
      dataIndex: "category",
      width: 90,
      render: (value: Category) => <Tag>{t(`category.${value}`)}</Tag>,
    },
    {
      title: t("field.position"),
      dataIndex: "position",
      width: 160,
      render: (value: string | undefined) => value || "—",
    },
    {
      title: t("field.status"),
      dataIndex: "status",
      width: 100,
      render: (value: Status) => <Tag color="blue">{t(`status.${value}`)}</Tag>,
    },
    {
      title: t("field.year"),
      dataIndex: "year",
      width: 80,
    },
    {
      title: t("field.channel"),
      dataIndex: "channel",
      width: 100,
      render: (value: string | undefined) => value || "—",
    },
    {
      title: t("field.city"),
      dataIndex: "city",
      width: 100,
      render: (value: string | undefined) => value || "—",
    },
    {
      title: t("field.appliedAt"),
      dataIndex: "appliedAt",
      width: 130,
      render: (value: string) => (value ? dayjs(value).format("YYYY-MM-DD") : "—"),
    },
    {
      title: t("admin.actions"),
      key: "actions",
      width: 126,
      align: "center",
      fixed: "right",
      render: (_, record) => (
        <div className="row-actions">
          <Tooltip title={t("common.view")}>
            <button
              type="button"
              className="ghost-icon tiny"
              onClick={() => openDetail(record)}
            >
              <EyeOutlined />
            </button>
          </Tooltip>
          <Tooltip title={t("common.edit")}>
            <button
              type="button"
              className="ghost-icon tiny"
              onClick={() => openEdit(record)}
            >
              <EditOutlined />
            </button>
          </Tooltip>
          <Tooltip title={t("common.delete")}>
            <Popconfirm
              title={t("admin.deleteApplicationConfirm", { name: record.companyName })}
              onConfirm={() => void remove(record)}
              okText={t("common.confirm")}
              cancelText={t("common.cancel")}
            >
              <button type="button" className="ghost-icon tiny danger">
                <DeleteOutlined />
              </button>
            </Popconfirm>
          </Tooltip>
        </div>
      ),
    },
  ];

  return (
    <section className="admin-detail-card admin-card">
      <div className="admin-toolbar">
        <div className="admin-toolbar-left">
          <Input.Search
            allowClear
            placeholder={t("admin.searchApplications")}
            style={{ width: 220 }}
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            onSearch={(value) => setQuery({ appSearch: value, appPage: 1 })}
          />
          <Select
            value={query.appCategory}
            style={{ width: 120 }}
            onChange={(value) => setQuery({ appCategory: value, appPage: 1 })}
            options={[
              { value: "all", label: t("common.all") },
              ...CATEGORIES.map((item) => ({ value: item, label: t(`category.${item}`) })),
            ]}
          />
          <Select
            value={query.appStatus}
            style={{ width: 130 }}
            onChange={(value) => setQuery({ appStatus: value, appPage: 1 })}
            options={[
              { value: "all", label: t("common.all") },
              ...STATUSES.map((item) => ({ value: item, label: t(`status.${item}`) })),
            ]}
          />
        </div>
        <div className="admin-toolbar-right">
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {t("admin.addApplication")}
          </Button>
        </div>
      </div>
      <ResponsiveTable<Application>
        rowKey="id"
        size="small"
        loading={loading}
        columns={columns}
        dataSource={rows}
        scroll={{ x: "max-content" }}
        pagination={{
          current: query.appPage,
          pageSize: query.appPageSize,
          total,
          showSizeChanger: true,
          showQuickJumper: true,
          pageSizeOptions: [10, 20, 50],
          showTotal: (value) => `${value} ${t("common.items")}`,
          onChange: (nextPage, nextSize) => {
            if (nextSize !== query.appPageSize) {
              setQuery({ appPage: 1, appPageSize: nextSize });
            } else {
              setQuery({ appPage: nextPage });
            }
          },
        }}
        locale={{ emptyText: t("admin.noApplications") }}
      />

      <ApplicationFormDrawer
        open={formOpen}
        editing={editing}
        userId={userId}
        defaultCategory={
          query.appCategory !== "all" ? (query.appCategory as Category) : undefined
        }
        onClose={() => setFormOpen(false)}
        onSaved={load}
      />
    </section>
  );
}
