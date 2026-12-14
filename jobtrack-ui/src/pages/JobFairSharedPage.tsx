import { useCallback, useEffect, useMemo, useState } from "react";
import { App as AntdApp, Button, Empty, Input, Spin, Table, type TableColumnsType } from "antd";
import { ArrowLeftOutlined, LockOutlined } from "@ant-design/icons";
import { useNavigate, useParams } from "react-router-dom";
import { jobFairPublicApi } from "../api/jobFairs";
import { visitorId as getVisitorId } from "../api/share";
import type { JobFairCompany, JobFairPublicView } from "../api/types";
import { ApiError } from "../api/client";
import { JobFairCommentSection } from "../components/JobFairCommentSection";
import { JobFairCompanyViewModal } from "../components/JobFairCompanyViewModal";
import { JobFairPositionTags } from "../components/JobFairPositionTags";
import { JobFairPrintButton } from "../components/JobFairPrintButton";
import { JobFairStatusTag } from "../components/JobFairStatusTag";
import { PageHeader } from "../components/PageHeader";
import { StandaloneShell } from "../components/StandaloneHeader";
import { useTableQuery } from "../hooks/useTableQuery";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate } from "../utils/format";

type Phase = "loading" | "password" | "content" | "denied";

/**
 * 招聘会公开页（只读）：/job-fair-share/{uuid}。
 *
 * <p>访客通过公开链接查看招聘会基本信息、意向企业与评论；不提供任何修改入口。
 * 未公开链接需要输入访问密码；评论设置由链接控制，实名评论需要登录。</p>
 */
export function JobFairSharedPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const navigate = useNavigate();
  const params = useParams<{ uuid: string }>();
  const uuid = params.uuid ?? "";
  const initialPassword = useMemo(
    () => new URLSearchParams(window.location.search).get("password") ?? "",
    [],
  );
  const [view, setView] = useState<JobFairPublicView | null>(null);
  const [phase, setPhase] = useState<Phase>("loading");
  const [gateError, setGateError] = useState("");
  const [password, setPassword] = useState(initialPassword);
  const [passwordInput, setPasswordInput] = useState("");
  const [verifying, setVerifying] = useState(false);
  const [viewingCompany, setViewingCompany] = useState<JobFairCompany | null>(null);
  // 意向企业分页与地址栏同步，刷新或复制链接后仍停留在同一页。
  // password 一并纳入 URL 同步，翻页时不会丢失未公开链接的访问密码。
  const [query, setQuery] = useTableQuery({ page: 1, pageSize: 10, password: "" });

  const syncPasswordToUrl = useCallback(
    (value: string) => {
      if (!value) return;
      if (new URLSearchParams(window.location.search).get("password") !== value) {
        setQuery({ password: value });
      }
    },
    [setQuery],
  );

  const load = useCallback(
    async (pwd: string, silent = false) => {
      if (!silent) {
        setPhase("loading");
      }
      setGateError("");
      try {
        const data = await jobFairPublicApi.view(uuid, getVisitorId(), pwd || undefined);
        setView(data);
        setPassword(pwd);
        setPhase("content");
        syncPasswordToUrl(pwd);
      } catch (error) {
        if (!pwd && error instanceof ApiError && error.status === 401) {
          setPhase("password");
          return;
        }
        setPhase("denied");
        setGateError(errorMessage(error));
      }
    },
    [syncPasswordToUrl, uuid],
  );

  useEffect(() => {
    void load(initialPassword);
  }, [initialPassword, load]);

  // 删除、评论或赞踩后只刷新数据，不重新进入整页 loading。
  const reload = useCallback(() => {
    void load(password, true);
  }, [load, password]);

  // 分享内容变化导致当前页超出总页数时，回退到最后一页。
  useEffect(() => {
    if (phase !== "content") {
      return;
    }
    const pageSize = query.pageSize > 0 ? query.pageSize : 10;
    const maxPage = Math.max(1, Math.ceil((view?.jobFair.companies?.length ?? 0) / pageSize));
    if (query.page > maxPage) {
      setQuery({ page: maxPage });
    }
  }, [phase, query.page, query.pageSize, setQuery, view]);

  const submitPassword = async () => {
    if (!passwordInput.trim()) {
      message.warning(t("jobFair.public.passwordPlaceholder"));
      return;
    }
    setVerifying(true);
    try {
      const data = await jobFairPublicApi.view(uuid, getVisitorId(), passwordInput);
      setView(data);
      setPassword(passwordInput);
      setPhase("content");
      syncPasswordToUrl(passwordInput);
    } catch (error) {
      if (error instanceof ApiError && error.status === 403) {
        message.error(t("share.passwordIncorrect"));
      } else {
        message.error(errorMessage(error));
      }
    } finally {
      setVerifying(false);
    }
  };

  const companyColumns = useMemo<TableColumnsType<JobFairCompany>>(
    () => [
      {
        title: t("jobFair.detail.companyName"),
        dataIndex: "companyName",
        width: 240,
        render: (value: string, record) => (
          <button
            type="button"
            className="job-fair-company-link"
            onClick={() => setViewingCompany(record)}
            title={t("jobFair.detail.viewCompany")}
          >
            {value}
          </button>
        ),
      },
      { title: t("jobFair.detail.booth"), dataIndex: "booth", width: 110 },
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
        title: t("jobFair.detail.remark"),
        dataIndex: "remark",
        width: 220,
        ellipsis: true,
        render: (value?: string) => value || "—",
      },
    ],
    [t],
  );

  if (phase === "loading") {
    return (
      <StandaloneShell title={t("nav.jobFairs")}>
        <div className="page-loading">
          <Spin />
        </div>
      </StandaloneShell>
    );
  }

  if (phase === "password") {
    return (
      <StandaloneShell title={t("nav.jobFairs")}>
        <div className="share-gate">
          <LockOutlined className="share-gate-icon" />
          <h1>{t("jobFair.public.passwordTitle")}</h1>
          <p>{t("jobFair.public.passwordHint")}</p>
          <Input.Password
            size="large"
            value={passwordInput}
            onChange={(event) => setPasswordInput(event.target.value)}
            placeholder={t("jobFair.public.passwordPlaceholder")}
            onPressEnter={() => void submitPassword()}
          />
          <Button
            type="primary"
            size="large"
            loading={verifying}
            onClick={() => void submitPassword()}
          >
            {t("jobFair.public.enter")}
          </Button>
        </div>
      </StandaloneShell>
    );
  }

  if (phase === "denied" || !view) {
    return (
      <StandaloneShell title={t("nav.jobFairs")}>
        <div className="share-gate">
          <Empty
            description={
              <div className="empty-copy">
                <strong>{t("jobFair.public.denied")}</strong>
                <span>{gateError}</span>
              </div>
            }
          >
            <Button icon={<ArrowLeftOutlined />} onClick={() => navigate("/")}>
              {t("common.back")}
            </Button>
          </Empty>
        </div>
      </StandaloneShell>
    );
  }

  const fair = view.jobFair;
  const companies = fair.companies ?? [];
  const pageSize = query.pageSize > 0 ? query.pageSize : 10;
  const maxPage = Math.max(1, Math.ceil(companies.length / pageSize));
  const page = Math.min(Math.max(query.page, 1), maxPage);

  return (
    <StandaloneShell title={t("nav.jobFairs")}>
      <div className="share-page">
        <PageHeader
          eyebrow={t("nav.jobFairs")}
          title={fair.name}
          subtitle={fair.location}
          actions={
            <>
              <JobFairPrintButton fair={fair} />
              <JobFairStatusTag status={fair.status} />
            </>
          }
        />
        <p className="public-share-readonly">{t("jobFair.public.readonly")}</p>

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

        <section className="public-share-section">
          <div className="panel-title-row">
            <h2>{t("jobFair.detail.companies")}</h2>
            <span className="muted">{t("jobFair.detail.companiesHint")}</span>
          </div>
          {companies.length === 0 ? (
            <Empty
              description={
                <div className="empty-copy">
                  <strong>{t("jobFair.detail.empty")}</strong>
                </div>
              }
            />
          ) : (
            <div className="ledger-panel">
              <Table
                rowKey="id"
                size="middle"
                className="ledger-table"
                columns={companyColumns}
                dataSource={companies}
                pagination={{
                  current: page,
                  pageSize,
                  total: companies.length,
                  showSizeChanger: true,
                  showQuickJumper: true,
                  pageSizeOptions: [10, 20, 50, 100],
                  showTotal: (total) => `${total} ${t("common.items")}`,
                  onChange: (nextPage, nextPageSize) => {
                    if (nextPageSize !== pageSize) {
                      setQuery({ page: 1, pageSize: nextPageSize });
                    } else {
                      setQuery({ page: nextPage });
                    }
                  },
                }}
                scroll={{ x: 1150 }}
              />
            </div>
          )}
        </section>

        {/* 未开放评论时整块评论区不渲染。 */}
        {view.allowComment && (
          <JobFairCommentSection
            shareUuid={uuid}
            password={password || undefined}
            allowAnonymous={Boolean(view.allowAnonymousComment)}
            comments={view.comments}
            onChanged={reload}
          />
        )}
      </div>
      <JobFairCompanyViewModal
        open={Boolean(viewingCompany)}
        company={viewingCompany}
        onClose={() => setViewingCompany(null)}
      />
    </StandaloneShell>
  );
}
