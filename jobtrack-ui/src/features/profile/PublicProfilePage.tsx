import { useEffect, useMemo, useState, type ReactNode } from "react";
import { Alert, Empty, Spin } from "antd";
import {
  BankOutlined,
  CalendarOutlined,
  EnvironmentOutlined,
  FileTextOutlined,
  LinkOutlined,
  ShopOutlined,
} from "@ant-design/icons";
import {
  Link,
  Navigate,
  NavLink,
  Outlet,
  useNavigate,
  useOutletContext,
  useParams,
} from "react-router-dom";
import { profileApi, type PublicProfile } from "../../api/profile";
import { StandaloneShell } from "../../components/StandaloneHeader";
import { errorMessage } from "../../utils/errors";
import { formatDate } from "../../utils/format";
import { useProfileText } from "./useProfileText";
import {
  BASIC_FIELDS,
  INTENTION_FIELDS,
  LIST_SECTIONS,
  SUMMARY_FIELDS,
  normalizeResumeContent,
  hasResumeContent,
  type ResumeContent,
  type ResumeFieldDef,
  type ResumeItem,
} from "./resumeTypes";

const STATUS_LABELS: Record<string, string> = {
  pending: "待投递",
  screening: "初筛",
  written: "笔试",
  interview: "面试",
  offer: "Offer",
  rejected: "淘汰",
};

const CATEGORY_LABELS: Record<string, string> = {
  spring: "春招",
  autumn: "秋招",
  internship: "实习",
  social: "社招",
};

const JOB_STATUS_LABELS: Record<string, string> = {
  looking: "求职中",
  employed: "在职",
  student: "学生",
};

function genderLabel(value?: string | null) {
  if (value === "male" || value === "男") return "男";
  if (value === "female" || value === "女") return "女";
  if (value === "other" || value === "其他") return "其他";
  return "";
}

function useProfile() {
  return useOutletContext<PublicProfile>();
}

interface ProfileResumeEntry {
  id: string;
  name: string;
  visible: boolean;
  content: ResumeContent;
}

/** 汇总公开主页可展示的简历：优先读取多简历列表，兼容旧版单简历字段。 */
function profileResumeEntries(profile: PublicProfile): ProfileResumeEntry[] {
  if (profile.resumes && profile.resumes.length > 0) {
    return profile.resumes.map((item, index) => ({
      id: item.id || `resume-${index}`,
      name: item.name || "",
      visible: item.visible !== false,
      content: normalizeResumeContent(item.content),
    }));
  }
  const content = normalizeResumeContent(profile.resume);
  if (profile.resumeVisible || hasResumeContent(content)) {
    return [
      {
        id: "legacy",
        name: profile.resumeName ?? "",
        visible: Boolean(profile.resumeVisible),
        content,
      },
    ];
  }
  return [];
}

function shouldShowResume(profile: PublicProfile) {
  const entries = profileResumeEntries(profile);
  return Boolean(
    profile.resumeVisible
      || entries.some((entry) => entry.visible)
      || (profile.owner && entries.some((entry) => hasResumeContent(entry.content))),
  );
}

/**
 * 公开个人主页布局：通用题头 + 头像资料卡 + 横向路由菜单。
 * 路由：/u/:userId/{resume|collections|shares|job-fairs}
 */
export function PublicProfileLayout() {
  const pt = useProfileText();
  const params = useParams<{ userId: string }>();
  const userId = params.userId ?? "";
  const navigate = useNavigate();
  const [profile, setProfile] = useState<PublicProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    setLoading(true);
    setError("");
    void profileApi
      .publicProfile(userId)
      .then(setProfile)
      .catch((reason) => setError(errorMessage(reason)))
      .finally(() => setLoading(false));
  }, [userId]);

  const resumeContent = useMemo(
    () => (profile ? normalizeResumeContent(profile.resume) : null),
    [profile],
  );
  const showResume = Boolean(profile && shouldShowResume(profile));
  const accountStatus = profile?.accountStatus ?? "NORMAL";
  const accountBlocked = accountStatus === "BANNED" || accountStatus === "CANCELLED";
  const resumeCount =
    profile?.resumeCount
    ?? (profile?.resumes?.length ?? (showResume ? 1 : 0));
  const collectionCount = profile?.collectionCount ?? profile?.collections.length ?? 0;
  const shareCount = profile?.shareCount ?? profile?.shares.length ?? 0;
  const jobFairCount = profile?.jobFairCount ?? profile?.jobFairs.length ?? 0;

  if (loading) {
    return (
      <StandaloneShell title={pt("个人主页")}>
        <div className="public-profile-loading">
          <Spin size="large" />
        </div>
      </StandaloneShell>
    );
  }

  if (!profile) {
    return (
      <StandaloneShell title={pt("个人主页")}>
        <div className="public-profile-empty">
          <Empty description={error || pt("用户不存在")} />
        </div>
      </StandaloneShell>
    );
  }

  const basic = resumeContent?.basic ?? {};
  const firstEducation = (resumeContent?.education ?? []).find(
    (item) => String(item.school ?? "").trim() !== "" || String(item.major ?? "").trim() !== "",
  );
  const firstWork = (resumeContent?.work ?? []).find(
    (item) => String(item.company ?? "").trim() !== "" || String(item.position ?? "").trim() !== "",
  );
  const gender = genderLabel(profile.gender) || genderLabel(basic.gender);
  const workYears = String(basic.workYears ?? "").trim();
  const isStudent =
    profile.jobStatus === "student"
    || workYears.includes("应届")
    || (!workYears && Boolean(profile.school || basic.school || firstEducation));
  const identityLabel = isStudent ? pt("学生") : pt("职场人");
  const identityName = isStudent
    ? [
        profile.school || basic.school || firstEducation?.school,
        profile.major || basic.major || firstEducation?.major,
      ].filter(Boolean).join(" · ")
    : [
        profile.company || basic.company || firstWork?.company,
        profile.title || basic.position || firstWork?.position,
      ].filter(Boolean).join(" · ");
  const headline =
    profile.targetPosition
    || String(basic.position ?? "")
    || (isStudent ? identityName : profile.title)
    || profile.bio
    || pt("这个人很神秘，还没有填写简介");
  const location = profile.location || basic.currentAddress || "";
  const displayName = profile.displayName || profile.username;

  const tabs = [
    showResume && {
      to: `/u/${profile.userId}/resume`,
      label: pt("简历"),
      icon: <FileTextOutlined />,
      count: resumeCount,
    },
    {
      to: `/u/${profile.userId}/collections`,
      label: pt("投递集"),
      icon: <BankOutlined />,
      count: collectionCount,
    },
    {
      to: `/u/${profile.userId}/shares`,
      label: pt("投递链接"),
      icon: <LinkOutlined />,
      count: shareCount,
    },
    {
      to: `/u/${profile.userId}/job-fairs`,
      label: pt("招聘会"),
      icon: <ShopOutlined />,
      count: jobFairCount,
    },
  ].filter(Boolean) as Array<{ to: string; label: string; icon: ReactNode; count?: number }>;

  return (
    <StandaloneShell title={pt("个人主页")} className="public-profile-shell">
      <main className="public-profile">
        <section className="public-hero">
          <div className="public-hero-cover" />
          <div className="public-hero-body">
            <div className="public-avatar">
              {profile.avatarUrl ? (
                <img src={profile.avatarUrl} alt={displayName} />
              ) : (
                displayName.slice(0, 1)
              )}
            </div>
            <div className="public-hero-info">
              <div className="public-name-row">
                <h1>{displayName}</h1>
                <span className="public-username">@{profile.username}</span>
              </div>
              <div className="public-badges">
                {gender && <span className="public-badge">{pt(gender)}</span>}
                <span className="public-badge is-strong">{identityLabel}</span>
                {identityName && <span className="public-badge is-plain">{identityName}</span>}
                {location && (
                  <span className="public-badge is-plain">
                    <EnvironmentOutlined /> {location}
                  </span>
                )}
                {profile.jobStatus && (
                  <span className="public-badge is-plain">
                    {pt(JOB_STATUS_LABELS[profile.jobStatus] ?? profile.jobStatus)}
                  </span>
                )}
              </div>
              <p className="public-headline">{headline}</p>
              {profile.bio && <p className="public-bio">{profile.bio}</p>}
            </div>
            <div className="public-hero-side">
              {profile.owner && (
                <div className="public-owner-hint">
                  {pt("这是你的主页预览")}
                  <button type="button" onClick={() => navigate("/account/resume")}>
                    {pt("编辑个人简历")}
                  </button>
                </div>
              )}
              <div className="public-stat-row">
                <div>
                  <strong>{resumeCount}</strong>
                  <span>{pt("简历")}</span>
                </div>
                <div>
                  <strong>{collectionCount}</strong>
                  <span>{pt("投递集")}</span>
                </div>
                <div>
                  <strong>{shareCount}</strong>
                  <span>{pt("投递链接")}</span>
                </div>
                <div>
                  <strong>{jobFairCount}</strong>
                  <span>{pt("招聘会")}</span>
                </div>
              </div>
            </div>
          </div>
        </section>

        {accountBlocked ? (
          <div className="public-account-blocked">
            <Alert
              type="error"
              showIcon
              message={accountStatus === "BANNED" ? pt("账号已被封禁") : pt("账号已注销")}
              description={
                profile.accountStatusMessage
                ?? (accountStatus === "BANNED"
                  ? pt("该账号已被封禁，无法查看公开内容")
                  : pt("该账号已注销，无法查看公开内容"))
              }
            />
          </div>
        ) : tabs.length > 0 ? (
          <>
            <nav className="public-tabs" aria-label={pt("个人主页栏目")}>
              {tabs.map((tab) => (
                <NavLink
                  key={tab.to}
                  to={tab.to}
                  className={({ isActive }) => `public-tab${isActive ? " is-active" : ""}`}
                >
                  {tab.icon}
                  <span>{tab.label}</span>
                  {typeof tab.count === "number" && <em>{tab.count}</em>}
                </NavLink>
              ))}
            </nav>
            <div className="public-content">
              <Outlet context={profile} />
            </div>
          </>
        ) : (
          <div className="public-empty-card">
            <Empty description={pt("该用户还没有公开分享的内容")} />
          </div>
        )}
      </main>
    </StandaloneShell>
  );
}

/** 访问 /u/:userId 时跳到第一个可用栏目。 */
export function PublicProfileIndex() {
  const profile = useProfile();
  if (shouldShowResume(profile)) return <Navigate to="resume" replace />;
  return <Navigate to="collections" replace />;
}

function translateFieldValue(field: ResumeFieldDef, value: string, pt: (text: string) => string) {
  if (field.type === "select" && value) {
    const option = field.options?.find((item) => item.value === value);
    if (option) return pt(option.label);
  }
  return value;
}

function formatRange(start?: string | null, end?: string | null) {
  const from = start ? String(start).slice(0, 10) : "";
  const to = end ? String(end).slice(0, 10) : "";
  if (from && to) return `${from} - ${to}`;
  return from || to || "";
}

function valueOf(item: ResumeItem, key: string) {
  const value = item[key];
  return value == null ? "" : String(value).trim();
}

function PublicFieldGrid({ item, fields }: { item: ResumeItem; fields: ResumeFieldDef[] }) {
  const pt = useProfileText();
  const visible = fields.filter((field) => valueOf(item, field.key));
  return (
    <div className="public-field-grid">
      {visible.map((field) => (
        <div
          key={field.key}
          className={`public-field${field.span === 2 ? " is-wide" : ""}`}
        >
          <span>{pt(field.label)}</span>
          <strong>{translateFieldValue(field, valueOf(item, field.key), pt).replace(/\n/g, " ")}</strong>
        </div>
      ))}
    </div>
  );
}

function PublicResumeSection({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  return (
    <section id={id} className="public-resume-section">
      <h2>
        <span className="resume-section-bar" />
        {title}
      </h2>
      {children}
    </section>
  );
}

function ResumeTab() {
  const pt = useProfileText();
  const profile = useProfile();
  const entries = useMemo(() => profileResumeEntries(profile), [profile]);
  const [selectedId, setSelectedId] = useState("");
  const activeResume = entries.find((entry) => entry.id === selectedId) ?? entries[0];
  const activeId = activeResume?.id ?? "";
  const content = activeResume?.content ?? normalizeResumeContent(profile.resume);
  const basic = content.basic;
  const intention = content.intention;
  const summary = content.summary;

  const sections = [
    { id: "pub-resume-basic", title: pt("基本信息"), has: Object.values(basic).some((v) => String(v ?? "").trim()) },
    ...LIST_SECTIONS.map((section) => ({
      id: `pub-resume-${String(section.key)}`,
      title: section.title,
      has: (content[section.key] as ResumeItem[]).some((item) =>
        Object.values(item).some((value) => String(value ?? "").trim()),
      ),
    })),
    { id: "pub-resume-summary", title: pt("自我评价"), has: Object.values(summary).some((v) => String(v ?? "").trim()) },
  ].filter((section) => section.has);

  return (
    <div className="public-resume-layout">
      <aside className="public-resume-anchor">
        <div className="resume-anchor-inner">
          <div className="resume-anchor-title">{pt("简历目录")}</div>
          {sections.map((section, index) => (
            <button
              key={section.id}
              type="button"
              className="resume-anchor-item"
              onClick={() => document.getElementById(section.id)?.scrollIntoView({ behavior: "smooth", block: "start" })}
            >
              <span>{String(index + 1).padStart(2, "0")}</span>
              {section.title}
            </button>
          ))}
        </div>
      </aside>

      <div className="public-resume-body">
        {entries.length > 1 ? (
          <div className="public-resume-switcher" role="tablist" aria-label={pt("简历列表")}>
            {entries.map((entry) => (
              <button
                key={entry.id}
                type="button"
                role="tab"
                aria-selected={entry.id === activeId}
                className={`public-resume-switch${entry.id === activeId ? " is-active" : ""}`}
                onClick={() => setSelectedId(entry.id)}
              >
                <FileTextOutlined />
                <span>{entry.name || pt("简历")}</span>
                {profile.owner && !entry.visible && <em>{pt("未展示")}</em>}
              </button>
            ))}
          </div>
        ) : activeResume?.name ? (
          <div className="public-resume-name">
            <FileTextOutlined />
            <span>{activeResume.name}</span>
          </div>
        ) : profile.resumeName ? (
          <div className="public-resume-name">
            <FileTextOutlined />
            <span>{profile.resumeName}</span>
          </div>
        ) : null}
        {profile.owner && activeResume && !activeResume.visible && (
          <Alert
            type="warning"
            showIcon
            message={pt("这份简历尚未展示在个人主页上")}
            description={pt("当前位置仅本人预览可见。在「个人简历」页的简历库中打开对应简历的「展示」开关后，访客才能看到。")}
            style={{ marginBottom: 16 }}
          />
        )}

        <PublicResumeSection id="pub-resume-basic" title={pt("基本信息")}>
          <PublicFieldGrid item={basic} fields={BASIC_FIELDS} />
        </PublicResumeSection>

        {Object.values(intention).some((v) => String(v ?? "").trim()) && (
          <PublicResumeSection id="pub-resume-intention" title={pt("求职意向")}>
            <PublicFieldGrid item={intention} fields={INTENTION_FIELDS} />
          </PublicResumeSection>
        )}

        {LIST_SECTIONS.map((section) => {
          const items = content[section.key] as ResumeItem[];
          const visibleItems = items.filter((item) =>
            Object.values(item).some((value) => String(value ?? "").trim()),
          );
          if (visibleItems.length === 0) {
            return null;
          }
          return (
            <PublicResumeSection
              key={String(section.key)}
              id={`pub-resume-${String(section.key)}`}
              title={pt(section.title)}
            >
              {visibleItems.map((item, index) => {
                const title = section.titleKeys
                  .map((key) => valueOf(item, key))
                  .filter(Boolean)
                  .join(" · ");
                const range = formatRange(item.startDate || item.date, item.endDate);
                return (
                  <article key={index} className="public-resume-entry">
                    <div className="public-resume-entry-head">
                      <span className="resume-entry-index">{String(index + 1).padStart(2, "0")}</span>
                      <div>
                        <h3>{title || `${pt(section.title)} ${index + 1}`}</h3>
                        {range && (
                          <p>
                            <CalendarOutlined /> {range}
                          </p>
                        )}
                      </div>
                    </div>
                    <PublicFieldGrid item={item} fields={section.fields} />
                  </article>
                );
              })}
            </PublicResumeSection>
          );
        })}

        {Object.values(summary).some((v) => String(v ?? "").trim()) && (
          <PublicResumeSection id="pub-resume-summary" title={pt("自我评价与兴趣爱好")}>
            {SUMMARY_FIELDS.map((field) => {
              const value = valueOf(summary, field.key);
              if (!value) return null;
              return (
                <div key={field.key} className="public-summary-block">
                  <h3>{pt(field.label)}</h3>
                  <p>{value}</p>
                </div>
              );
            })}
          </PublicResumeSection>
        )}
      </div>
    </div>
  );
}

function CollectionsTab() {
  const pt = useProfileText();
  const profile = useProfile();
  if (profile.collections.length === 0) {
    return <div className="public-empty-card"><Empty description={pt("还没有公开的投递集")} /></div>;
  }
  return (
    <div className="public-card-grid">
      {profile.collections.map((item) => (
        <Link key={item.id} to={`/resume-detail/${item.shareUuid}`} target="_blank" rel="noopener noreferrer" className="public-share-card">
          <div className="public-share-card-head">
            <BankOutlined />
            <span>{pt("{count} 条投递", { count: item.itemCount })}</span>
          </div>
          <h3>{item.name}</h3>
          <p>{pt("更新于 {date}", { date: formatDate(item.updatedAt ?? undefined) })}</p>
          <span className="public-share-card-link">{pt("查看投递集 →")}</span>
        </Link>
      ))}
    </div>
  );
}

function SharesTab() {
  const pt = useProfileText();
  const profile = useProfile();
  if (profile.shares.length === 0) {
    return <div className="public-empty-card"><Empty description={pt("还没有公开的投递链接")} /></div>;
  }
  return (
    <div className="public-card-grid">
      {profile.shares.map((item) => (
        <Link key={item.shareUuid} to={`/resume-detail/${item.shareUuid}`} target="_blank" rel="noopener noreferrer" className="public-share-card">
          <div className="public-share-card-head">
            <FileTextOutlined />
            <span>{pt(CATEGORY_LABELS[item.category ?? ""] ?? item.category ?? "投递")}</span>
            <em className={`public-status status-${item.status ?? "pending"}`}>
              {pt(STATUS_LABELS[item.status ?? ""] ?? item.status ?? "—")}
            </em>
          </div>
          <h3>{item.companyName}</h3>
          <p>{item.position || pt("未填写岗位")}</p>
          <p>
            {item.year ? pt("{year} 届 · 投递于 {date}", { year: item.year, date: formatDate(item.appliedAt ?? undefined) }) : pt("投递于 {date}", { date: formatDate(item.appliedAt ?? undefined) })}
          </p>
          <span className="public-share-card-link">{pt("查看投递详情 →")}</span>
        </Link>
      ))}
    </div>
  );
}

function JobFairsTab() {
  const pt = useProfileText();
  const profile = useProfile();
  if (profile.jobFairs.length === 0) {
    return <div className="public-empty-card"><Empty description={pt("还没有公开的招聘会")} /></div>;
  }
  return (
    <div className="public-card-grid">
      {profile.jobFairs.map((item) => (
        <Link key={item.id} to={`/job-fair-share/${item.shareUuid}`} target="_blank" rel="noopener noreferrer" className="public-share-card">
          <div className="public-share-card-head">
            <ShopOutlined />
            <span>{pt("{count} 家意向企业", { count: item.companyCount ?? 0 })}</span>
          </div>
          <h3>{item.name}</h3>
          <p>{item.location || pt("地点待定")}</p>
          <p>
            {formatRange(item.startAt, item.endAt) || pt("时间待定")}
          </p>
          <span className="public-share-card-link">{pt("查看招聘会 →")}</span>
        </Link>
      ))}
    </div>
  );
}

export { ResumeTab as PublicProfileResumeTab, CollectionsTab as PublicProfileCollectionsTab, SharesTab as PublicProfileSharesTab, JobFairsTab as PublicProfileJobFairsTab };
