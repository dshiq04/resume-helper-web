import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  App as AntdApp, Button, Empty, Input, Popconfirm, Spin, Tooltip, type TableColumnsType } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import {
  ArrowLeftOutlined,
  DeleteOutlined,
  EditOutlined,
  EyeOutlined,
  FileTextOutlined,
  InfoCircleOutlined,
  LinkOutlined,
  PlusOutlined,
  ReloadOutlined,
} from "@ant-design/icons";
import { useNavigate, useParams } from "react-router-dom";
import { jobFairApiFor } from "../api/jobFairs";
import type { JobFair, JobFairCompany } from "../api/types";
import { JobFairCompanyModal } from "../components/JobFairCompanyModal";
import { JobFairCompanyViewModal } from "../components/JobFairCompanyViewModal";
import { JobFairPositionTags } from "../components/JobFairPositionTags";
import { JobFairPrintButton } from "../components/JobFairPrintButton";
import { JobFairShareModal } from "../components/JobFairShareModal";
import { JobFairStatusTag, isJobFairClosed } from "../components/JobFairStatusTag";
import { PageHeader } from "../components/PageHeader";
import { useTableQuery } from "../hooks/useTableQuery";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate } from "../utils/format";
import { uuidv4 } from "../utils/uuid";

/**
 * 招聘会查看页：上方展示基本信息与实时状态，下方维护意向企业。
 *
 * <p>状态由后端按服务器时间计算；招聘会进行中或已结束后，新增、修改企业
 * 都会被后端拒绝，前端同时禁用相关操作并给出提示；删除仅校验记录是否存在。</p>
 */
export function JobFairDetailPage({ adminUserId }: { adminUserId?: string } = {}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const navigate = useNavigate();
  const params = useParams<{ id: string }>();
  const id = params.id ?? "";
  // 管理员代管指定用户的招聘会时，复用同一套界面，仅切换数据接口与返回路径。
  const api = useMemo(() => jobFairApiFor(adminUserId), [adminUserId]);
  const backTarget = adminUserId ? `/admin/users/${adminUserId}?tab=job-fairs` : "/job-fairs";
  const [fair, setFair] = useState<JobFair | null>(null);
  const [companies, setCompanies] = useState<JobFairCompany[]>([]);
  const [loading, setLoading] = useState(true);
  const [companyLoading, setCompanyLoading] = useState(false);
  const [notFound, setNotFound] = useState(false);
  // 首次详情加载完成后的刷新只更新数据，不再整页切换成 loading。
  const detailLoadedRef = useRef(false);
  // 意向企业搜索与分页同步到地址栏，刷新后保持当前查询。
  const [query, setQuery] = useTableQuery({ companySearch: "", page: 1, pageSize: 10 });
  const [searchInput, setSearchInput] = useState(query.companySearch);
  const [selectedCompanyKeys, setSelectedCompanyKeys] = useState<React.Key[]>([]);
  const [modalOpen, setModalOpen] = useState(false);
  const [editingCompany, setEditingCompany] = useState<JobFairCompany | null>(null);
  const [viewingCompany, setViewingCompany] = useState<JobFairCompany | null>(null);
  const [shareOpen, setShareOpen] = useState(false);

  // 切换招聘会或筛选条件后，清空上一批勾选，避免批量删除误伤隐藏记录。
  useEffect(() => {
    setSelectedCompanyKeys([]);
  }, [id, query.companySearch]);

  useEffect(() => {
    setSearchInput(query.companySearch);
  }, [query.companySearch]);

  const loadDetail = useCallback(
    async (silent = false) => {
      if (!id) {
        setNotFound(true);
        setLoading(false);
        return;
      }
      const showLoading = !silent && !detailLoadedRef.current;
      if (showLoading) {
        setLoading(true);
      }
      try {
        const data = await api.detail(id);
        detailLoadedRef.current = true;
        setFair(data);
        setNotFound(false);
      } catch (error) {
        setFair(null);
        setCompanies([]);
        setNotFound(true);
        message.error(errorMessage(error));
      } finally {
        if (showLoading) {
          setLoading(false);
        }
      }
    },
    [api, id, message],
  );

  const loadCompanies = useCallback(async () => {
    if (!id) {
      return;
    }
    setCompanyLoading(true);
    try {
      setCompanies(await api.companies(id, query.companySearch || undefined));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setCompanyLoading(false);
    }
  }, [api, id, message, query.companySearch]);

  useEffect(() => {
    void loadDetail();
  }, [loadDetail]);

  useEffect(() => {
    void loadCompanies();
  }, [loadCompanies]);

  // 删除或筛选后当前页可能超出总页数，自动回到最后一页并同步地址栏。
  useEffect(() => {
    const pageSize = query.pageSize > 0 ? query.pageSize : 10;
    const maxPage = Math.max(1, Math.ceil(companies.length / pageSize));
    const safePage = Math.min(Math.max(query.page, 1), maxPage);
    if (safePage !== query.page) {
      setQuery({ page: safePage });
    }
  }, [companies.length, query.page, query.pageSize, setQuery]);

  const refresh = async () => {
    await Promise.all([loadDetail(true), loadCompanies()]);
  };

  const removeCompany = async (company: JobFairCompany) => {
    if (!id) {
      return;
    }
    try {
      await api.removeCompany(id, company.id, uuidv4());
      message.success(t("jobFair.detail.companyDeleted"));
      await refresh();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const batchRemoveCompanies = async () => {
    if (!id || selectedCompanyKeys.length === 0) {
      return;
    }
    const results = await Promise.allSettled(
      selectedCompanyKeys.map((companyId) => api.removeCompany(id, String(companyId), uuidv4())),
    );
    const deleted = results.filter((result) => result.status === "fulfilled").length;
    if (deleted > 0) {
      message.success(t("jobFair.detail.companiesDeleted", { count: deleted }));
    }
    const failure = results.find((result) => result.status === "rejected");
    if (failure && failure.status === "rejected") {
      message.error(errorMessage(failure.reason));
    }
    setSelectedCompanyKeys([]);
    await refresh();
  };

  // 管理员代管不受招聘会状态与公开链接限制，可直接维护意向企业。
  const closed = !adminUserId && fair ? isJobFairClosed(fair.status) : false;
  const linkLocked = !adminUserId && Boolean(fair?.publicLinkEnabled);
  const companyLocked = closed || linkLocked;

  const columns = useMemo<TableColumnsType<JobFairCompany>>(
    () => [
      {
        title: t("jobFair.detail.companyName"),
        dataIndex: "companyName",
        width: 240,
        render: (value: string) => <strong>{value}</strong>,
      },
      {
        title: t("jobFair.detail.booth"),
        dataIndex: "booth",
        width: 120,
      },
      {
        title: t("jobFair.detail.industry"),
        dataIndex: "industry",
        width: 150,
        render: (value?: string) => value || "—",
      },
      {
        title: t("jobFair.detail.position"),
        dataIndex: "positions",
        width: 300,
        render: (_, record) => (
          <JobFairPositionTags
            positions={record.positions}
            fallback={record.position}
            empty={t("common.none")}
          />
        ),
      },
      {
        title: t("jobFair.detail.contact"),
        dataIndex: "contact",
        width: 130,
        render: (value?: string) => value || "—",
      },
      {
        title: t("jobFair.detail.contactPhone"),
        dataIndex: "contactPhone",
        width: 150,
        render: (value?: string) => value || "—",
      },
      {
        title: t("jobFair.detail.remark"),
        dataIndex: "remark",
        width: 220,
        ellipsis: true,
        render: (value?: string) => value || "—",
      },
      {
        title: t("jobFair.column.operations"),
        width: 150,
        align: "center",
        fixed: "right",
        render: (_, record) => (
          <div className="row-actions job-fair-row-actions">
            <Tooltip title={t("common.view")}>
              <Button
                type="text"
                size="small"
                icon={<EyeOutlined />}
                onClick={() => setViewingCompany(record)}
              />
            </Tooltip>
            <Tooltip
              title={
                linkLocked
                  ? t("jobFair.detail.linkEnabledHint")
                  : closed
                    ? t("jobFair.detail.closedHint")
                    : t("common.edit")
              }
            >
              <span className="table-action-wrap">
                <Button
                  type="text"
                  size="small"
                  icon={<EditOutlined />}
                  disabled={companyLocked}
                  onClick={() => {
                    setEditingCompany(record);
                    setModalOpen(true);
                  }}
                />
              </span>
            </Tooltip>
            <Tooltip title={linkLocked ? t("jobFair.detail.linkEnabledHint") : t("common.delete")}>
              <span className="table-action-wrap">
                <Popconfirm
                  title={t("jobFair.detail.companyDeleteConfirm", { name: record.companyName })}
                  onConfirm={() => void removeCompany(record)}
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
        ),
      },
    ],
    // removeCompany 已在渲染时闭包捕获最新数据，列配置只需随锁定状态与语言更新。
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [companyLocked, linkLocked, t],
  );

  if (loading) {
    return (
      <div className="page-loading">
        <Spin />
      </div>
    );
  }

  if (notFound || !fair) {
    return (
      <Empty
        image={<div className="empty-mark"><FileTextOutlined /></div>}
        description={
          <div className="empty-copy">
            <strong>{t("jobFair.detail.notFound")}</strong>
          </div>
        }
      >
        <Button type="primary" icon={<ArrowLeftOutlined />} onClick={() => navigate(backTarget)}>
          {t("jobFair.detail.back")}
        </Button>
      </Empty>
    );
  }

  return (
    <>
      <PageHeader
        eyebrow={t("nav.jobFairs")}
        title={fair.name}
        titleExtra={<JobFairStatusTag status={fair.status} />}
        subtitle={fair.location}
        actions={
          <>
            <JobFairPrintButton fair={fair} />
            <Button icon={<LinkOutlined />} onClick={() => setShareOpen(true)}>
              {t("jobFair.share.button")}
            </Button>
            <Button icon={<ReloadOutlined />} onClick={() => void refresh()}>
              {t("jobFair.refresh")}
            </Button>
            <Button icon={<ArrowLeftOutlined />} onClick={() => navigate(backTarget)}>
              {t("jobFair.detail.back")}
            </Button>
          </>
        }
      />

      <section className="job-fair-info">
        <div className="job-fair-info-grid">
          <div>
            <span>{t("jobFair.detail.time")}</span>
            <strong>
              {formatDate(fair.startAt, true)} → {formatDate(fair.endAt, true)}
            </strong>
          </div>
          <div>
            <span>{t("jobFair.detail.location")}</span>
            <strong>{fair.location}</strong>
          </div>
          <div>
            <span>{t("jobFair.detail.expected")}</span>
            <strong>{fair.expectedCompanyCount == null ? "—" : fair.expectedCompanyCount}</strong>
          </div>
          <div>
            <span>{t("jobFair.column.companies")}</span>
            <strong>{t("jobFair.unit.companies", { count: fair.companyCount })}</strong>
          </div>
        </div>
        {fair.remarks && (
          <p className="job-fair-remarks">
            <span>{t("jobFair.detail.remarks")}</span>
            {fair.remarks}
          </p>
        )}
      </section>

      <div className="ledger-toolbar compact-toolbar">
        <Input.Search
          className="toolbar-search"
          allowClear
          placeholder={t("jobFair.detail.searchPlaceholder")}
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          onSearch={(value) => setQuery({ companySearch: value.trim(), page: 1 })}
          loading={companyLoading}
        />
        <span className="toolbar-count">
          {companies.length} {t("common.items")}
        </span>
        <Popconfirm
          title={t("jobFair.detail.batchDeleteConfirm", { count: selectedCompanyKeys.length })}
          onConfirm={() => void batchRemoveCompanies()}
          okText={t("common.confirm")}
          cancelText={t("common.cancel")}
          disabled={selectedCompanyKeys.length === 0 || linkLocked}
        >
          <Button
            danger
            icon={<DeleteOutlined />}
            disabled={selectedCompanyKeys.length === 0 || linkLocked}
            title={linkLocked ? t("jobFair.detail.linkEnabledHint") : undefined}
          >
            {t("jobFair.detail.batchDelete")}
            {selectedCompanyKeys.length > 0 ? ` (${selectedCompanyKeys.length})` : ""}
          </Button>
        </Popconfirm>
        <Button
          type="primary"
          icon={<PlusOutlined />}
          disabled={companyLocked}
          title={linkLocked ? t("jobFair.detail.linkEnabledHint") : undefined}
          onClick={() => {
            setEditingCompany(null);
            setModalOpen(true);
          }}
        >
          {t("jobFair.detail.addCompany")}
        </Button>
      </div>

      {linkLocked && (
        <div className="job-fair-closed-hint">
          <InfoCircleOutlined />
          <span>{t("jobFair.detail.linkEnabledHint")}</span>
        </div>
      )}
      {closed && (
        <div className="job-fair-closed-hint">
          <InfoCircleOutlined />
          <span>{t("jobFair.detail.closedHint")}</span>
        </div>
      )}

      {companies.length === 0 ? (
        <Empty
          image={<div className="empty-mark"><FileTextOutlined /></div>}
          description={
            <div className="empty-copy">
              <strong>{t("jobFair.detail.empty")}</strong>
              <span>{t("jobFair.detail.emptyHint")}</span>
            </div>
          }
        >
          <Button
            type="primary"
            icon={<PlusOutlined />}
            disabled={companyLocked}
            title={linkLocked ? t("jobFair.detail.linkEnabledHint") : undefined}
            onClick={() => {
              setEditingCompany(null);
              setModalOpen(true);
            }}
          >
            {t("jobFair.detail.addCompany")}
          </Button>
        </Empty>
      ) : (
        <section className="ledger-panel">
          <ResponsiveTable
            rowKey="id"
            size="middle"
            className="ledger-table"
            columns={columns}
            dataSource={companies}
            loading={companyLoading}
            rowSelection={{
              selectedRowKeys: selectedCompanyKeys,
              onChange: setSelectedCompanyKeys,
              getCheckboxProps: (_record) => ({
                disabled: linkLocked,
                title: linkLocked ? t("jobFair.detail.linkEnabledHint") : undefined,
              }),
            }}
            pagination={{
              current: Math.min(
                Math.max(query.page, 1),
                Math.max(1, Math.ceil(companies.length / Math.max(query.pageSize, 1))),
              ),
              pageSize: query.pageSize > 0 ? query.pageSize : 10,
              total: companies.length,
              showSizeChanger: true,
              showQuickJumper: true,
              pageSizeOptions: [10, 20, 50, 100],
              showTotal: (total) => `${total} ${t("common.items")}`,
              onChange: (page, size) => {
                setQuery({
                  page: size === query.pageSize ? page : 1,
                  pageSize: size,
                });
              },
            }}
            scroll={{ x: "max-content" }}
          />
        </section>
      )}

      <JobFairCompanyModal
        open={modalOpen}
        jobFairId={id}
        editing={editingCompany}
        adminUserId={adminUserId}
        onClose={() => {
          setModalOpen(false);
          setEditingCompany(null);
        }}
        onSaved={() => void refresh()}
      />
      <JobFairCompanyViewModal
        open={Boolean(viewingCompany)}
        company={viewingCompany}
        onClose={() => setViewingCompany(null)}
      />

      <JobFairShareModal
        open={shareOpen}
        jobFairId={id}
        adminUserId={adminUserId}
        onClose={() => setShareOpen(false)}
        onChanged={() => void refresh()}
      />
    </>
  );
}
