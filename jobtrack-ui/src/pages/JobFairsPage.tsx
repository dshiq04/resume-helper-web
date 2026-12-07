import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp,
  Button,
  Cascader,
  Empty,
  Input,
  Popconfirm,
  Spin,
  Table,
  type TableColumnsType,
} from "antd";
import {
  DeleteOutlined,
  EditOutlined,
  EyeOutlined,
  LinkOutlined,
  PlusOutlined,
  ReloadOutlined,
} from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { jobFairApiFor } from "../api/jobFairs";
import type { JobFair } from "../api/types";
import { JobFairFormDrawer } from "../components/JobFairFormDrawer";
import { JobFairShareModal } from "../components/JobFairShareModal";
import { JobFairStatusTag } from "../components/JobFairStatusTag";
import { PageHeader } from "../components/PageHeader";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate } from "../utils/format";
import { regionNames, regionOptions } from "../utils/jobFairRegions";
import { uuidv4 } from "../utils/uuid";

/**
 * 招聘会列表页：新增、修改、批量删除、刷新、查看与单条删除。
 *
 * <p>表格展示名称、预期企业数量、地点、时间与状态，操作列提供查看、修改与删除。
 * 支持关键字搜索和按省市区筛选；新增 / 修改共用右侧滑出的抽屉表单。</p>
 */
export function JobFairsPage({ adminUserId }: { adminUserId?: string } = {}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const navigate = useNavigate();
  // 管理员查看指定用户的招聘会时，复用同一套界面，仅切换数据接口与详情路由。
  const api = useMemo(() => jobFairApiFor(adminUserId), [adminUserId]);
  const detailPath = (id: string) =>
    adminUserId ? `/admin/users/${adminUserId}/job-fairs/${id}` : `/job-fairs/${id}`;
  const [items, setItems] = useState<JobFair[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [regionPath, setRegionPath] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [selectedRowKeys, setSelectedRowKeys] = useState<React.Key[]>([]);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingFair, setEditingFair] = useState<JobFair | null>(null);
  const [shareFairId, setShareFairId] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const region = regionNames(regionPath);
      const result = await api.list({
        search,
        province: region.province || undefined,
        city: region.city || undefined,
        district: region.district || undefined,
        page,
        pageSize,
      });
      setItems(result.items);
      setTotal(result.total);
      // 删除后当前页可能已经没有数据，自动回到上一页。
      if (result.items.length === 0 && page > 1) {
        setPage(page - 1);
      }
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [api, message, page, pageSize, regionPath, search]);

  useEffect(() => {
    void load();
  }, [load]);

  const refresh = () => {
    setSelectedRowKeys([]);
    void load();
  };

  const remove = async (record: JobFair) => {
    try {
      await api.remove(record.id, uuidv4());
      message.success(t("jobFair.deleted"));
      setSelectedRowKeys((keys) => keys.filter((key) => key !== record.id));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const batchRemove = async () => {
    if (selectedRowKeys.length === 0) {
      return;
    }
    try {
      const result = await api.batchDelete(selectedRowKeys.map(String), uuidv4());
      message.success(t("jobFair.batchDeleted", { count: result.deleted }));
      setSelectedRowKeys([]);
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const columns: TableColumnsType<JobFair> = [
    {
      title: t("jobFair.column.name"),
      dataIndex: "name",
      width: 240,
      render: (value: string, record) => (
        <div className="company-sub-wrap">
          <strong>{value}</strong>
          <span className="muted">{record.remarks || t("common.none")}</span>
        </div>
      ),
    },
    {
      title: t("jobFair.column.expected"),
      dataIndex: "expectedCompanyCount",
      width: 130,
      render: (value?: number) => (value == null ? "—" : value),
    },
    {
      title: t("jobFair.column.location"),
      dataIndex: "location",
      width: 280,
      render: (value: string) => <span className="job-fair-location">{value}</span>,
    },
    {
      title: t("jobFair.column.time"),
      dataIndex: "startAt",
      width: 190,
      render: (_, record) => (
        <div className="job-fair-time">
          <span>{formatDate(record.startAt, true)}</span>
          <span className="muted">→ {formatDate(record.endAt, true)}</span>
        </div>
      ),
    },
    {
      title: t("jobFair.column.status"),
      dataIndex: "status",
      width: 110,
      render: (_, record) => <JobFairStatusTag status={record.status} />,
    },
    {
      title: t("jobFair.column.companies"),
      dataIndex: "companyCount",
      width: 110,
      render: (value: number) => t("jobFair.unit.companies", { count: value }),
    },
    {
      title: t("jobFair.column.operations"),
      width: 290,
      render: (_, record) => {
        const linkLocked = !adminUserId && Boolean(record.publicLinkEnabled);
        return (
        <div className="row-actions">
          <Button
            type="link"
            size="small"
            icon={<EyeOutlined />}
            onClick={() => navigate(detailPath(record.id))}
          >
            {t("jobFair.view")}
          </Button>
          <Button
            type="link"
            size="small"
            icon={<EditOutlined />}
            disabled={record.status !== "not_started" || linkLocked}
            title={
              linkLocked
                ? t("jobFair.editLinkEnabledHint")
                : record.status !== "not_started"
                  ? t("jobFair.editClosedHint")
                  : undefined
            }
            onClick={() => {
              setEditingFair(record);
              setDrawerOpen(true);
            }}
          >
            {t("jobFair.edit")}
          </Button>
          <Button
            type="link"
            size="small"
            icon={<LinkOutlined />}
            onClick={() => setShareFairId(record.id)}
          >
            {t("jobFair.share.button")}
          </Button>
          <Popconfirm
            title={t("jobFair.deleteConfirm", { name: record.name })}
            onConfirm={() => void remove(record)}
            okText={t("common.confirm")}
            cancelText={t("common.cancel")}
            disabled={linkLocked}
          >
            <Button
              type="link"
              size="small"
              danger
              icon={<DeleteOutlined />}
              disabled={linkLocked}
              title={linkLocked ? t("jobFair.deleteLinkEnabledHint") : undefined}
            >
              {t("jobFair.delete")}
            </Button>
          </Popconfirm>
        </div>
        );
      },
    },
  ];

  // 已开启公开链接的招聘会不允许删除，批量删除时整批禁用；
  // 管理员代管时忽略该限制，可直接修改或删除内容。
  const selectedHasEnabledLink = !adminUserId && items.some(
    (item) => selectedRowKeys.includes(item.id) && item.publicLinkEnabled,
  );

  return (
    <>
      <PageHeader
        eyebrow={t("nav.jobFairs")}
        title={t("jobFair.title")}
        subtitle={t("jobFair.subtitle")}
        actions={
          <>
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => {
                setEditingFair(null);
                setDrawerOpen(true);
              }}
            >
              {t("jobFair.add")}
            </Button>
            <Popconfirm
              title={t("jobFair.batchDeleteConfirm", { count: selectedRowKeys.length })}
              onConfirm={() => void batchRemove()}
              okText={t("common.confirm")}
              cancelText={t("common.cancel")}
              disabled={selectedRowKeys.length === 0 || selectedHasEnabledLink}
            >
              <Button
                danger
                icon={<DeleteOutlined />}
                disabled={selectedRowKeys.length === 0 || selectedHasEnabledLink}
                title={selectedHasEnabledLink ? t("jobFair.deleteLinkEnabledHint") : undefined}
              >
                {t("jobFair.batchDelete")}
                {selectedRowKeys.length > 0 ? ` (${selectedRowKeys.length})` : ""}
              </Button>
            </Popconfirm>
            <Button icon={<ReloadOutlined />} onClick={refresh}>
              {t("jobFair.refresh")}
            </Button>
          </>
        }
      />

      <div className="ledger-toolbar compact-toolbar">
        <Input.Search
          className="toolbar-search"
          allowClear
          placeholder={t("jobFair.searchPlaceholder")}
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          onSearch={(value) => {
            setPage(1);
            setSearch(value.trim());
          }}
        />
        <Cascader
          className="toolbar-select job-fair-region-filter"
          options={regionOptions}
          value={regionPath}
          allowClear
          showSearch
          changeOnSelect
          placeholder={t("jobFair.regionFilter")}
          onChange={(value) => {
            setRegionPath((value as string[] | undefined) ?? []);
            setPage(1);
            setSelectedRowKeys([]);
          }}
        />
        <span className="toolbar-count">
          {total} {t("common.items")}
        </span>
      </div>

      {loading ? (
        <div className="page-loading">
          <Spin />
        </div>
      ) : items.length === 0 ? (
        <Empty
          image={<div className="empty-mark">会</div>}
          description={
            <div className="empty-copy">
              <strong>{t("jobFair.empty")}</strong>
              <span>{t("jobFair.emptyHint")}</span>
            </div>
          }
        >
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setDrawerOpen(true)}>
            {t("jobFair.add")}
          </Button>
        </Empty>
      ) : (
        <section className="ledger-panel">
          <Table
            rowKey="id"
            size="middle"
            className="ledger-table"
            columns={columns}
            dataSource={items}
            rowSelection={{
              selectedRowKeys,
              onChange: setSelectedRowKeys,
            }}
            pagination={{
              current: page,
              pageSize,
              total,
              showSizeChanger: true,
              pageSizeOptions: [10, 20, 50],
              showTotal: (count) => `${count} ${t("common.items")}`,
              onChange: (nextPage, nextPageSize) => {
                setPage(nextPage);
                setPageSize(nextPageSize);
              },
            }}
            scroll={{ x: 1150 }}
          />
        </section>
      )}

      <JobFairFormDrawer
        open={drawerOpen}
        editing={editingFair}
        adminUserId={adminUserId}
        onClose={() => {
          setDrawerOpen(false);
          setEditingFair(null);
        }}
        onSaved={() => {
          setSelectedRowKeys([]);
          if (!editingFair && page !== 1) {
            setPage(1);
          } else {
            void load();
          }
        }}
      />

      <JobFairShareModal
        open={shareFairId !== null}
        jobFairId={shareFairId ?? ""}
        adminUserId={adminUserId}
        onClose={() => setShareFairId(null)}
        onChanged={() => void load()}
      />
    </>
  );
}
