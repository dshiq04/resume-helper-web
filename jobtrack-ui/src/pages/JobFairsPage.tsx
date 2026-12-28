import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  App as AntdApp, Button, Cascader, Empty, Input, Popconfirm, Select, Spin, Tag, Tooltip, type TableColumnsType } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import {
  DeleteOutlined,
  EditOutlined,
  EyeOutlined,
  FileTextOutlined,
  LinkOutlined,
  PlusOutlined,
  ReloadOutlined,
} from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { jobFairApiFor, jobFairShareUrl } from "../api/jobFairs";
import type { JobFair, JobFairType } from "../api/types";
import { JobFairFormDrawer } from "../components/JobFairFormDrawer";
import { JobFairShareModal } from "../components/JobFairShareModal";
import { JobFairStatusTag } from "../components/JobFairStatusTag";
import { PageHeader } from "../components/PageHeader";
import { useTableQuery } from "../hooks/useTableQuery";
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
  // 查询条件与地址栏同步，刷新后仍保留关键字、地区与分页。
  const [query, setQuery] = useTableQuery({
    search: "",
    region: "",
    type: "",
    page: 1,
    pageSize: 10,
  });
  const page = query.page;
  const pageSize = query.pageSize;
  const search = query.search;
  const regionPath = useMemo(
    () => (query.region ? query.region.split("/").filter(Boolean) : []),
    [query.region],
  );
  const [searchInput, setSearchInput] = useState(search);
  const [loading, setLoading] = useState(true);
  // 首次加载完成后再翻页 / 筛选时只更新表格，不再整块替换成 loading。
  const initialLoadedRef = useRef(false);
  const [selectedRowKeys, setSelectedRowKeys] = useState<React.Key[]>([]);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingFair, setEditingFair] = useState<JobFair | null>(null);
  const [shareFairId, setShareFairId] = useState<string | null>(null);

  useEffect(() => {
    setSearchInput(search);
  }, [search]);

  const load = useCallback(
    async (silent = false) => {
      const showLoading = !silent && !initialLoadedRef.current;
      if (showLoading) {
        setLoading(true);
      }
      try {
        const region = regionNames(regionPath);
        const result = await api.list({
          search,
          province: region.province || undefined,
          city: region.city || undefined,
          district: region.district || undefined,
          type: (query.type || undefined) as JobFairType | undefined,
          page,
          pageSize,
        });
        initialLoadedRef.current = true;
        setItems(result.items);
        setTotal(result.total);
        // 删除后当前页可能已经没有数据，自动回到上一页。
        if (result.items.length === 0 && page > 1) {
          setQuery({ page: page - 1 });
        }
      } catch (error) {
        message.error(errorMessage(error));
      } finally {
        if (showLoading) {
          setLoading(false);
        }
      }
    },
    [api, message, page, pageSize, query.type, regionPath, search, setQuery],
  );

  useEffect(() => {
    void load();
  }, [load]);

  const refresh = () => {
    setSelectedRowKeys([]);
    void load(true);
  };

  const remove = async (record: JobFair) => {
    try {
      await api.remove(record.id, uuidv4());
      message.success(t("jobFair.deleted"));
      setSelectedRowKeys((keys) => keys.filter((key) => key !== record.id));
      await load(true);
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const openPrivateLink = async (record: JobFair) => {
    try {
      let shareUuid = record.shareUuid;
      if (!shareUuid) {
        const share = await api.getShare(record.id);
        shareUuid = share?.shareUuid;
      }
      if (!shareUuid) {
        message.warning(t("jobFair.private.linkMissing"));
        return;
      }
      window.open(jobFairShareUrl(shareUuid), "_blank", "noopener,noreferrer");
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
      await load(true);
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
      title: t("jobFair.column.type"),
      dataIndex: "type",
      width: 130,
      align: "center",
      render: (_: unknown, record) => (
        <Tag color={record.type === "private" ? "purple" : "blue"}>
          {t(`jobFair.type.${record.type === "private" ? "private" : "normal"}`)}
        </Tag>
      ),
    },
    {
      title: t("jobFair.column.expected"),
      dataIndex: "expectedCompanyCount",
      width: 150,
      align: "center",
      ellipsis: { showTitle: true },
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
      width: 140,
      align: "center",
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
      width: 150,
      align: "center",
      fixed: "right",
      render: (_, record) => {
        // 私人投递仅保留「打开链接」与「删除」两个操作，普通招聘会保持原有功能。
        if (record.type === "private") {
          return (
            <div className="row-actions">
              <Tooltip title={t("jobFair.private.openLink")}>
                <Button
                  type="text"
                  size="small"
                  icon={<LinkOutlined />}
                  aria-label={t("jobFair.private.openLink")}
                  onClick={() => void openPrivateLink(record)}
                />
              </Tooltip>
              <Tooltip title={t("jobFair.private.delete")}>
                <Popconfirm
                  title={t("jobFair.deleteConfirm", { name: record.name })}
                  onConfirm={() => void remove(record)}
                  okText={t("common.confirm")}
                  cancelText={t("common.cancel")}
                >
                  <Button
                    type="text"
                    size="small"
                    danger
                    icon={<DeleteOutlined />}
                    aria-label={t("jobFair.private.delete")}
                  />
                </Popconfirm>
              </Tooltip>
            </div>
          );
        }
        const linkLocked = !adminUserId && Boolean(record.publicLinkEnabled);
        // 管理员代管不受招聘会状态与公开链接限制，可直接修改。
        const editDisabled = adminUserId
          ? false
          : record.status !== "not_started" || linkLocked;
        return (
          <div className="row-actions">
            <Tooltip title={t("jobFair.view")}>
              <Button
                type="text"
                size="small"
                icon={<EyeOutlined />}
                onClick={() => navigate(detailPath(record.id))}
              />
            </Tooltip>
            <Tooltip
              title={
                adminUserId
                  ? t("jobFair.edit")
                  : linkLocked
                    ? t("jobFair.editLinkEnabledHint")
                    : record.status !== "not_started"
                      ? t("jobFair.editClosedHint")
                      : t("jobFair.edit")
              }
            >
              <span className="table-action-wrap">
                <Button
                  type="text"
                  size="small"
                  icon={<EditOutlined />}
                  disabled={editDisabled}
                  onClick={() => {
                    setEditingFair(record);
                    setDrawerOpen(true);
                  }}
                />
              </span>
            </Tooltip>
            <Tooltip title={t("jobFair.share.button")}>
              <Button
                type="text"
                size="small"
                icon={<LinkOutlined />}
                onClick={() => setShareFairId(record.id)}
              />
            </Tooltip>
            <Tooltip title={linkLocked ? t("jobFair.deleteLinkEnabledHint") : t("jobFair.delete")}>
              <span className="table-action-wrap">
                <Popconfirm
                  title={t("jobFair.deleteConfirm", { name: record.name })}
                  onConfirm={() => void remove(record)}
                  okText={t("common.confirm")}
                  cancelText={t("common.cancel")}
                  disabled={linkLocked}
                >
                  <Button
                    type="text"
                    size="small"
                    danger
                    icon={<DeleteOutlined />}
                    disabled={linkLocked}
                  />
                </Popconfirm>
              </span>
            </Tooltip>
          </div>
        );
      },
    },
  ];

  // 已开启公开链接的招聘会不允许删除，批量删除时整批禁用；
  // 管理员代管时忽略该限制，可直接修改或删除内容。
  const selectedHasEnabledLink =
    !adminUserId &&
    items.some((item) => selectedRowKeys.includes(item.id) && item.publicLinkEnabled);

  const jobFairActions = (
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
  );

  return (
    <>
      {adminUserId ? (
        <div className="admin-embedded-actions">{jobFairActions}</div>
      ) : (
        <PageHeader
          eyebrow={t("nav.jobFairs")}
          title={t("jobFair.title")}
          subtitle={t("jobFair.subtitle")}
          actions={jobFairActions}
        />
      )}

      <div className="ledger-toolbar compact-toolbar">
        <Input.Search
          className="toolbar-search"
          allowClear
          placeholder={t("jobFair.searchPlaceholder")}
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          onSearch={(value) => {
            setQuery({ search: value.trim(), page: 1 });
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
            setQuery({
              region: ((value as string[] | undefined) ?? []).join("/"),
              page: 1,
            });
            setSelectedRowKeys([]);
          }}
        />
        <Select
          className="toolbar-select job-fair-type-filter"
          value={query.type}
          onChange={(value) => {
            setQuery({ type: value, page: 1 });
            setSelectedRowKeys([]);
          }}
          options={[
            { value: "", label: t("jobFair.typeFilter.all") },
            { value: "normal", label: t("jobFair.type.normal") },
            { value: "private", label: t("jobFair.type.private") },
          ]}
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
          image={<div className="empty-mark"><FileTextOutlined /></div>}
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
          <ResponsiveTable
            rowKey="id"
            size="middle"
            className="ledger-table"
            columns={columns}
            dataSource={items}
            rowSelection={{
              selectedRowKeys,
              onChange: setSelectedRowKeys,
              getCheckboxProps: (record) => ({
                disabled: record.type === "private",
              }),
            }}
            pagination={{
              current: page,
              pageSize,
              total,
              showSizeChanger: true,
              showQuickJumper: true,
              pageSizeOptions: [10, 20, 50],
              showTotal: (count) => `${count} ${t("common.items")}`,
              onChange: (nextPage, nextPageSize) => {
                if (nextPageSize !== pageSize) {
                  setQuery({ page: 1, pageSize: nextPageSize });
                } else {
                  setQuery({ page: nextPage });
                }
              },
            }}
            scroll={{ x: 1450 }}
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
            setQuery({ page: 1 });
          } else {
            void load(true);
          }
        }}
      />

      <JobFairShareModal
        open={shareFairId !== null}
        jobFairId={shareFairId ?? ""}
        adminUserId={adminUserId}
        onClose={() => setShareFairId(null)}
        onChanged={() => void load(true)}
      />
    </>
  );
}
