import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp, Button, Drawer, Empty, Input, Pagination, Segmented, Spin, Tag, Typography } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import {
  DislikeFilled,
  DislikeOutlined,
  LikeFilled,
  LikeOutlined,
  LockOutlined,
  ReloadOutlined,
} from "@ant-design/icons";
import { authApi } from "../api/auth";
import { ApiError } from "../utils/request";
import { configApi } from "../api/config";
import { sharePublicApi, visitorId } from "../api/share";
import type { CaptchaResponse, SharedApplicationView, SharedCollectionItem, SharedComment } from "../api/types";
import { ShareCommentSection } from "../components/ShareCommentSection";
import { PriorityChip, StatusChip } from "../components/StatusChip";
import { StatusTimeline } from "../components/StatusTimeline";
import { StandaloneShell } from "../components/StandaloneHeader";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate, openExternalLink } from "../utils/format";

type SharePhase = "loading" | "password" | "content" | "denied";
type CollectionViewMode = "table" | "detail";

/** 投递集表格每页条数与时间线抽屉每页条数。 */
const TABLE_PAGE_SIZE = 10;
const TIMELINE_PAGE_SIZE = 6;

/** 与 openExternalLink 保持相同规则：没有协议时补 https://。 */
function externalHref(link: string) {
  return /^[a-z][a-z0-9+.-]*:\/\//i.test(link) ? link : `https://${link}`;
}

/**
 * 分享页（只读）：/resume-detail/{uuid}。
 *
 * <p>访客通过分享链接查看投递完整内容（与本人端详情一致），
 * 但不提供编辑、删除按钮；链接开放评论时下方展示评论区。</p>
 *
 * <p>未公开链接需要访问密码：首次进入展示密码校验页，校验成功后把密码
 * 写入 URL 查询参数（?password=…），刷新时直接带参数向后端校验；
 * 参数缺失或校验失败均禁止进入。</p>
 */
export function SharedApplicationPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const uuid = window.location.pathname.split("/").pop() ?? "";
  const initialPassword = useMemo(
    () => new URLSearchParams(window.location.search).get("password") ?? "",
    [],
  );
  const [view, setView] = useState<SharedApplicationView | null>(null);
  const [comments, setComments] = useState<SharedComment[]>([]);
  const [phase, setPhase] = useState<SharePhase>("loading");
  const [gateError, setGateError] = useState("");
  const [password, setPassword] = useState(initialPassword);
  const [passwordInput, setPasswordInput] = useState("");
  const [captchaEnabled, setCaptchaEnabled] = useState(false);
  const [captcha, setCaptcha] = useState<CaptchaResponse | null>(null);
  const [captchaCode, setCaptchaCode] = useState("");
  const [verifying, setVerifying] = useState(false);
  const [reacting, setReacting] = useState(false);
  const [collectionPage, setCollectionPage] = useState(1);
  const [collectionView, setCollectionView] = useState<CollectionViewMode>("table");
  const [tablePage, setTablePage] = useState(1);
  const [tablePageSize, setTablePageSize] = useState(TABLE_PAGE_SIZE);
  const [timelineItem, setTimelineItem] = useState<SharedCollectionItem | null>(null);
  const [timelinePage, setTimelinePage] = useState(1);
  const [timelinePageSize, setTimelinePageSize] = useState(TIMELINE_PAGE_SIZE);

  const loadCaptcha = useCallback(async () => {
    try {
      setCaptcha(await authApi.captcha());
    } catch {
      setCaptcha(null);
    }
  }, []);

  // 公共配置决定是否展示验证码；开启时立即拉取一张验证码图片。
  useEffect(() => {
    let active = true;
    void configApi
      .get()
      .then((config) => {
        if (!active) return;
        setCaptchaEnabled(config.captchaEnabled);
        if (config.captchaEnabled) {
          void loadCaptcha();
        }
      })
      .catch(() => {
        if (active) setCaptchaEnabled(false);
      });
    return () => {
      active = false;
    };
  }, [loadCaptcha]);

  /** 把已校验通过的密码写回地址栏，刷新时继续携带该参数。 */
  const syncPasswordToUrl = useCallback((value: string) => {
    if (!value) return;
    const url = new URL(window.location.href);
    if (url.searchParams.get("password") !== value) {
      url.searchParams.set("password", value);
      window.history.replaceState(null, "", url.toString());
    }
  }, []);

  const load = useCallback(
    async (pwd: string, silent = false) => {
      if (!silent) {
        setPhase("loading");
      }
      setGateError("");
      try {
        const data = await sharePublicApi.view(uuid, visitorId(), pwd || undefined);
        const commentList = await sharePublicApi.comments(
          uuid,
          visitorId(),
          pwd || undefined,
        );
        setView(data);
        setComments(commentList);
        setPassword(pwd);
        setPhase("content");
        syncPasswordToUrl(pwd);
      } catch (error) {
        // 未公开链接未携带密码：进入密码校验页，而不是直接判为失效。
        if (!pwd && error instanceof ApiError && error.status === 401) {
          setPhase("password");
          return;
        }
        // URL 携带的密码校验失败（或链接本身失效）：禁止进入。
        setPhase("denied");
        setGateError(errorMessage(error));
      }
    },
    [syncPasswordToUrl, uuid],
  );

  useEffect(() => {
    void load(initialPassword);
  }, [initialPassword, load]);

  // 评论或赞踩后只刷新数据，不再切回整页 loading。
  const reload = useCallback(() => {
    void load(password, true);
  }, [load, password]);

  // 切换分享链接时回到第一页；同一链接的赞/踩刷新不打断当前翻页。
  useEffect(() => {
    setCollectionPage(1);
    setCollectionView("table");
    setTablePage(1);
    setTablePageSize(TABLE_PAGE_SIZE);
    setTimelineItem(null);
    setTimelinePage(1);
    setTimelinePageSize(TIMELINE_PAGE_SIZE);
  }, [uuid]);

  const canSubmit = Boolean(passwordInput.trim())
    && (!captchaEnabled || (Boolean(captchaCode.trim()) && captcha !== null));

  const submitPassword = async () => {
    // 前端先校验必填项，再交给后端校验验证码与密码。
    if (!passwordInput.trim()) {
      message.warning(t("share.passwordPlaceholder"));
      return;
    }
    if (captchaEnabled && !captchaCode.trim()) {
      message.warning(t("auth.captchaPlaceholder"));
      return;
    }
    if (captchaEnabled && !captcha) {
      message.warning(t("auth.captchaRefresh"));
      void loadCaptcha();
      return;
    }
    setVerifying(true);
    try {
      await sharePublicApi.verify(uuid, {
        password: passwordInput,
        captchaId: captchaEnabled ? captcha?.captchaId : undefined,
        captchaCode: captchaEnabled ? captchaCode : undefined,
      });
      const data = await sharePublicApi.view(uuid, visitorId(), passwordInput);
      const commentList = await sharePublicApi.comments(
        uuid,
        visitorId(),
        passwordInput,
      );
      setView(data);
      setComments(commentList);
      setPassword(passwordInput);
      setPhase("content");
      syncPasswordToUrl(passwordInput);
    } catch (error) {
      // 验证码为一次性使用，失败后统一刷新，避免用户反复提交同一张图。
      if (captchaEnabled) {
        setCaptchaCode("");
        void loadCaptcha();
      }
      if (error instanceof ApiError && error.status === 403) {
        message.error(t("share.passwordIncorrect"));
      } else {
        message.error(errorMessage(error));
      }
    } finally {
      setVerifying(false);
    }
  };

  const reactLink = async (reaction: "like" | "dislike") => {
    if (!view || reacting) return;
    setReacting(true);
    try {
      // 增加/减少模式：已赞/踩时再次点击为取消；反应目标为链接序号 linkId。
      const active = reaction === "like" ? view.liked : view.disliked;
      await sharePublicApi.react(
        uuid,
        "link",
        view.linkId,
        reaction,
        active ? "remove" : "add",
        password || undefined,
      );
      await load(password, true);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setReacting(false);
    }
  };

  if (phase === "loading") {
    return (
      <StandaloneShell title={t("nav.shares")}>
        <div className="page-loading">
          <Spin size="large" />
        </div>
      </StandaloneShell>
    );
  }

  if (phase === "password") {
    return (
      <StandaloneShell title={t("nav.shares")}>
        <div className="share-page">
          <div className="share-gate">
            <LockOutlined className="share-gate-icon" />
            <h1>{t("share.passwordGateTitle")}</h1>
            <p className="muted">{t("share.passwordGateDesc")}</p>
            <Input.Password
              size="large"
              value={passwordInput}
              maxLength={6}
              autoFocus
              placeholder={t("share.passwordPlaceholder")}
              onChange={(event) => setPasswordInput(event.target.value)}
              onPressEnter={() => void submitPassword()}
            />
            {captchaEnabled && (
              <div className="captcha-row share-gate-captcha">
                <Input
                  size="large"
                  value={captchaCode}
                  maxLength={8}
                  placeholder={t("auth.captchaPlaceholder")}
                  onChange={(event) => setCaptchaCode(event.target.value)}
                  onPressEnter={() => void submitPassword()}
                />
                <button
                  type="button"
                  className="captcha-image"
                  onClick={() => void loadCaptcha()}
                  title={t("auth.captchaRefresh")}
                >
                  {captcha ? (
                    <img src={captcha.image} alt={t("auth.captcha")} />
                  ) : (
                    <ReloadOutlined />
                  )}
                </button>
              </div>
            )}
            <Button
              type="primary"
              size="large"
              block
              loading={verifying}
              disabled={!canSubmit}
              className="share-gate-submit"
              onClick={() => void submitPassword()}
            >
              {t("share.passwordEnter")}
            </Button>
          </div>
        </div>
      </StandaloneShell>
    );
  }

  if (phase === "denied") {
    return (
      <StandaloneShell title={t("nav.shares")}>
        <div className="share-page">
          <div className="share-gate">
            <LockOutlined className="share-gate-icon" />
            <h1>{t("share.passwordDenied")}</h1>
            <p className="muted">{gateError || t("share.passwordDeniedDesc")}</p>
            <Button href="/" type="primary">
              {t("share.goHome")}
            </Button>
          </div>
        </div>
      </StandaloneShell>
    );
  }

  if (!view) {
    return (
      <StandaloneShell title={t("nav.shares")}>
        <div className="share-page">
          <Empty description={t("share.notFound")}>
            <Button href="/" type="primary">
              {t("share.goHome")}
            </Button>
          </Empty>
        </div>
      </StandaloneShell>
    );
  }

  const collectionMode = view.shareType === "collection";
  const collectionItems = view.collectionItems ?? [];
  if (collectionMode && collectionItems.length === 0) {
    return (
      <StandaloneShell title={t("nav.shares")}>
        <div className="share-page">
          <header className="share-head">
            <span className="share-eyebrow">{t("collection.shareEyebrow")}</span>
            <h1>{view.collectionName || t("collection.tag")}</h1>
            <p className="muted">{t("collection.emptyItems")}</p>
          </header>
          <Empty description={t("collection.emptyItems")}>
            <Button href="/" type="primary">
              {t("share.goHome")}
            </Button>
          </Empty>
          {view.allowComment && (
            <ShareCommentSection
              shareUuid={uuid}
              password={password || undefined}
              allowAnonymous={Boolean(view.allowAnonymousComment)}
              comments={comments}
              onChanged={reload}
            />
          )}
        </div>
      </StandaloneShell>
    );
  }

  const totalPages = collectionMode ? collectionItems.length : 1;
  const safePage = Math.min(Math.max(collectionPage, 1), Math.max(totalPages, 1));
  const activeItem = collectionMode ? collectionItems[safePage - 1] : null;
  const record = collectionMode ? collectionItems[safePage - 1].application : view.application;
  const history = collectionMode ? collectionItems[safePage - 1].history : view.history;
  const tableTotal = collectionMode ? collectionItems.length : 0;
  const tableTotalPages = Math.max(1, Math.ceil(tableTotal / tablePageSize));
  const safeTablePage = Math.min(Math.max(tablePage, 1), tableTotalPages);
  const tableItems = collectionMode
    ? collectionItems.slice(
      (safeTablePage - 1) * tablePageSize,
      safeTablePage * tablePageSize,
    )
    : [];
  const timelineItems = timelineItem?.history.items ?? [];
  const timelineTotalPages = Math.max(1, Math.ceil(timelineItems.length / timelinePageSize));
  const safeTimelinePage = Math.min(Math.max(timelinePage, 1), timelineTotalPages);
  const pagedTimelineItems = timelineItems.slice(
    (safeTimelinePage - 1) * timelinePageSize,
    safeTimelinePage * timelinePageSize,
  );
  const collectionColumns: ColumnsType<SharedCollectionItem> = [
    {
      title: t("field.company"),
      key: "company",
      render: (_value, item) => (
        <span className="share-table-company">{item.application.companyName}</span>
      ),
    },
    {
      title: t("field.category"),
      key: "category",
      render: (_value, item) => t(`category.${item.application.category}`),
    },
    {
      title: t("field.year"),
      key: "year",
      render: (_value, item) => item.application.year,
    },
    {
      title: t("field.position"),
      key: "position",
      render: (_value, item) => (
        <span className="share-table-ellipsis">{item.application.position || "—"}</span>
      ),
    },
    {
      title: t("field.link"),
      key: "link",
      render: (_value, item) => (
        item.application.link ? (
          <Typography.Link
            href={externalHref(item.application.link)}
            target="_blank"
            rel="noopener noreferrer"
            className="share-table-link"
            title={item.application.link}
          >
            {item.application.link}
          </Typography.Link>
        ) : "—"
      ),
    },
    {
      title: t("field.status"),
      key: "status",
      render: (_value, item) => <StatusChip status={item.application.status} />,
    },
    {
      title: t("field.channel"),
      key: "channel",
      render: (_value, item) => item.application.channel || "—",
    },
    {
      title: t("field.city"),
      key: "city",
      render: (_value, item) => item.application.city || "—",
    },
    {
      title: t("field.appliedAt"),
      key: "appliedAt",
      render: (_value, item) => formatDate(item.application.appliedAt, true),
    },
    {
      title: t("collection.timeline"),
      key: "timeline",
      width: 92,
      align: "center",
      fixed: "right",
      render: (_value, item) => (
        <Typography.Link
          className="share-timeline-link"
          onClick={() => {
            setTimelinePage(1);
            setTimelineItem(item);
          }}
        >
          {t("collection.timeline")}
        </Typography.Link>
      ),
    },
  ];
  const facts = [
    { label: t("field.company"), value: record.companyName },
    { label: t("field.position"), value: record.position || "—" },
    { label: t("field.year"), value: String(record.year) },
    { label: t("field.category"), value: t(`category.${record.category}`) },
    { label: t("field.channel"), value: record.channel || "—" },
    { label: t("field.city"), value: record.city || "—" },
    { label: t("field.salary"), value: record.salary || "—" },
    { label: t("field.priority"), value: <PriorityChip priority={record.priority} /> },
    { label: t("field.workMode"), value: record.workMode ? t(`workMode.${record.workMode}`) : "—" },
    { label: t("field.interviewRound"), value: record.interviewRound ? String(record.interviewRound) : "—" },
    { label: t("field.contact"), value: record.contact || "—" },
    { label: t("field.appliedAt"), value: formatDate(record.appliedAt, true) },
  ];

  return (
    <StandaloneShell title={t("nav.shares")}>
      <div className="share-page">
        <header className="share-head">
          <span className="share-eyebrow">
            {collectionMode ? t("collection.shareEyebrow") : t("share.eyebrow")}
          </span>
          <h1>{collectionMode ? view.collectionName || t("collection.tag") : record.companyName}</h1>
          <p className="muted">
            {collectionMode && collectionView === "table" ? (
              t("collection.itemCount", { count: collectionItems.length })
            ) : (
              <>
                {record.position || "—"} · {record.year}
                {collectionMode && (
                  <> · {t("collection.pageOf", { page: safePage, total: totalPages })}</>
                )}
              </>
            )}
          </p>
          <div className="share-reaction">
            {collectionMode && (
              <Tag color="blue">{t("collection.tag")}</Tag>
            )}
            <button
              type="button"
              className={`share-react-btn${view.liked ? " active" : ""}`}
              onClick={() => void reactLink("like")}
              disabled={reacting}
            >
              {view.liked ? <LikeFilled /> : <LikeOutlined />}
              <span>{view.totalLikes}</span> {t("share.like")}
            </button>
            <button
              type="button"
              className={`share-react-btn${view.disliked ? " active" : ""}`}
              onClick={() => void reactLink("dislike")}
              disabled={reacting}
            >
              {view.disliked ? <DislikeFilled /> : <DislikeOutlined />}
              <span>{view.totalDislikes}</span> {t("share.dislike")}
            </button>
            {(!collectionMode || collectionView === "detail") && (
              <StatusChip status={record.status} />
            )}
          </div>
          {collectionMode && (
            <div className="share-view-mode">
              <Segmented
                size="small"
                value={collectionView}
                onChange={(value) => setCollectionView(value as CollectionViewMode)}
                options={[
                  { value: "table", label: t("collection.mode.table") },
                  { value: "detail", label: t("collection.mode.detail") },
                ]}
              />
            </div>
          )}
        </header>

        {collectionMode && collectionView === "table" ? (
          <div className="share-table-wrap">
            <ResponsiveTable<SharedCollectionItem>
              rowKey="itemId"
              size="middle"
              className="share-collection-table"
              columns={collectionColumns}
              dataSource={tableItems}
              pagination={false}
              scroll={{ x: 1280 }}
              locale={{ emptyText: t("collection.emptyItems") }}
            />
            {tableTotal > TABLE_PAGE_SIZE && (
              <div className="share-collection-pagination">
                <Pagination
                  current={safeTablePage}
                  pageSize={tablePageSize}
                  total={tableTotal}
                  showSizeChanger
                  showQuickJumper
                  pageSizeOptions={[10, 20, 50, 100]}
                  showTotal={() => t("collection.itemCount", { count: tableTotal })}
                  onChange={(page, size) => {
                    if (size !== tablePageSize) {
                      setTablePageSize(size);
                      setTablePage(1);
                    } else {
                      setTablePage(page);
                    }
                  }}
                />
              </div>
            )}
          </div>
        ) : (
          <>
            <div
              // 切换投递时通过重新挂载触发 CSS 过渡动画。
              key={collectionMode ? activeItem?.itemId : "application"}
              className={collectionMode ? "share-collection-slide" : undefined}
            >
              <div className="detail-grid">
                <section className="fact-panel">
                  <div className="panel-title-row">
                    <h2>{t("form.basic")}</h2>
                  </div>
                  <dl className="fact-list">
                    {facts.map((fact) => (
                      <div key={fact.label} className="fact-row">
                        <dt>{fact.label}</dt>
                        <dd>{fact.value}</dd>
                      </div>
                    ))}
                  </dl>
                  <div className="fact-link">
                    <span>{t("field.link")}</span>
                    <button type="button" className="inline-text" onClick={() => openExternalLink(record.link)}>
                      {record.link}
                    </button>
                  </div>
                  {record.notes && (
                    <div className="fact-notes">
                      <span>{t("field.notes")}</span>
                      <p>{record.notes}</p>
                    </div>
                  )}
                </section>

                <StatusTimeline items={history?.items ?? []} current={record.status} />
              </div>
            </div>

            {collectionMode && totalPages > 1 && (
              <div className="share-collection-pagination">
                <Pagination
                  current={safePage}
                  pageSize={1}
                  total={totalPages}
                  showSizeChanger
                  showQuickJumper
                  pageSizeOptions={[1]}
                  showTotal={() =>
                    t("collection.pageOf", { page: safePage, total: totalPages })
                  }
                  onChange={(page) => setCollectionPage(page)}
                />
              </div>
            )}
          </>
        )}

        <Drawer
          open={timelineItem !== null}
          onClose={() => setTimelineItem(null)}
          width="min(520px, 100vw)"
          title={t("collection.timelineTitle")}
          className="share-timeline-drawer"
        >
          {timelineItem && (
            <div className="share-timeline-drawer-body">
              <div className="share-timeline-drawer-head">
                <div>
                  <strong>{timelineItem.application.companyName}</strong>
                  <span className="muted">
                    {timelineItem.application.position || "—"} · {timelineItem.application.year}
                  </span>
                </div>
                <StatusChip status={timelineItem.application.status} />
              </div>
              <StatusTimeline
                items={pagedTimelineItems}
                current={timelineItem.application.status}
                showTitle={false}
              />
              {timelineTotalPages > 1 && (
                <div className="share-collection-pagination">
                  <Pagination
                    current={safeTimelinePage}
                    pageSize={timelinePageSize}
                    total={timelineItems.length}
                    showSizeChanger
                    showQuickJumper
                    pageSizeOptions={[6, 10, 20, 50]}
                    onChange={(page, size) => {
                      if (size !== timelinePageSize) {
                        setTimelinePageSize(size);
                        setTimelinePage(1);
                      } else {
                        setTimelinePage(page);
                      }
                    }}
                  />
                </div>
              )}
            </div>
          )}
        </Drawer>

        {/* 未开放评论时整块评论区不渲染（标题、列表、编辑框全部不出现）。 */}
        {view.allowComment && (
          <ShareCommentSection
            shareUuid={uuid}
            password={password || undefined}
            allowAnonymous={Boolean(view.allowAnonymousComment)}
            comments={comments}
            onChanged={reload}
          />
        )}
      </div>
    </StandaloneShell>
  );
}
