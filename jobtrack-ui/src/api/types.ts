export type Category = "spring" | "autumn" | "internship" | "social";
export type Status =
  | "pending"
  | "screening"
  | "written"
  | "interview"
  | "offer"
  | "rejected";

export const CATEGORIES: Category[] = ["spring", "autumn", "internship", "social"];
export const STATUSES: Status[] = [
  "pending",
  "screening",
  "written",
  "interview",
  "offer",
  "rejected",
];

export interface User {
  id: string;
  tenantId: string;
  username: string;
  displayName: string;
  role: string;
  /** 账号状态：NORMAL 正常 / CANCELLED 已注销 / BANNED 已封禁。 */
  status?: string;
  tenantName: string;
  avatarUrl?: string | null;
  /** 用户权限编码，如 USER / ADMIN / ADMIN_CONSOLE。 */
  permissions?: string[];
  enabled?: boolean;
  banType?: string | null;
  banUntil?: string | null;
  bannedAt?: string | null;
  banReason?: string | null;
  createdAt?: string | null;
}

export interface AdminUser {
  id: string;
  tenantId: string;
  username: string;
  displayName: string;
  role: string;
  status: string;
  enabled: boolean;
  totpEnabled?: boolean;
  tenantName: string;
  avatarUrl?: string | null;
  permissions: string[];
  online: boolean;
  onlineSessions: number;
  banType?: string | null;
  banUntil?: string | null;
  bannedAt?: string | null;
  banReason?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
  /** 最后一次操作时间。 */
  lastOperationAt?: string | null;
  /** 最后一次成功登录时间。 */
  lastLoginAt?: string | null;
}

export interface AdminUserPage {
  items: AdminUser[];
  total: number;
  page: number;
  pageSize: number;
}

/** 后端统一分页结构（PageResult）。 */
/** 统一 OAuth 2.1 登录/授权页使用的客户端元数据。 */
export interface OAuthClientInfo {
  clientId: string;
  clientName?: string | null;
  names?: Array<{ locale: string; name: string }>;
  imageUrl?: string | null;
  scopes?: string[];
  requireProofKey?: boolean;
  requireAuthorizationConsent?: boolean;
}

/** OAuth 2.1 单点登录会话记录。 */
export interface SsoSession {
  id: string;
  clientId: string;
  clientName?: string | null;
  scopes?: string[];
  ip?: string | null;
  userAgent?: string | null;
  createdAt?: string | null;
  lastUsedAt?: string | null;
  expiresAt?: string | null;
  revokedAt?: string | null;
  active: boolean;
  status: "ACTIVE" | "REVOKED" | "EXPIRED" | string;
}

export interface PageResult<T> {
  items: T[];
  total: number;
  page: number;
  pageSize: number;
}

export interface AdminUserDetail {
  user: AdminUser;
  profile: UserProfile;
}

/** 用户协议签署记录。signed=false 表示尚未签署。 */
export interface UserAgreementRecord {
  signed: boolean;
  userId: string;
  username?: string;
  displayName?: string;
  tenantName?: string;
  acceptedAt?: string | null;
  /** 签署时界面语言：zh-CN / zh-TW / en / ja / ko / ru。 */
  language?: string | null;
  signerName?: string | null;
  location?: string | null;
  timezone?: string | null;
  signedIp?: string | null;
}

export type OperationType =
  | "LOGIN"
  | "LOGOUT"
  | "REGISTER"
  | "AGREEMENT"
  | "PROFILE"
  | "SECURITY"
  | "APPLICATION"
  | "PENDING_EVENT"
  | "JOB_FAIR"
  | "SHARE"
  | "COLLECTION"
  | "RESUME"
  | "TOKEN"
  | "STATS"
  | "ACCOUNT"
  | "MAINTENANCE"
  | "ADMIN"
  | "SYSTEM"
  | "OTHER";

export type OperationAction =
  | "CREATE"
  | "UPDATE"
  | "DELETE"
  | "LOGIN"
  | "LOGOUT"
  | "REGISTER"
  | "SIGN"
  | "EXPORT"
  | "BACKUP"
  | "RESTORE"
  | "OTHER";

export interface UserOperationLog {
  id: string;
  userId: string;
  username?: string | null;
  displayName?: string | null;
  operationType: OperationType | string;
  action?: OperationAction | string | null;
  description?: string | null;
  method?: string | null;
  path?: string | null;
  ip?: string | null;
  userAgent?: string | null;
  createdAt: string;
}

export interface UserOperationPage {
  items: UserOperationLog[];
  total: number;
  page: number;
  pageSize: number;
}

export interface PermissionItem {
  id: string;
  code: string;
  name: string;
  description?: string | null;
}

/** 系统维护状态：active=true 时普通账号无法登录，授权码与令牌校验会被拒绝。 */
export interface MaintenanceStatus {
  active: boolean;
  scheduled: boolean;
  startAt?: string | null;
  endAt?: string | null;
  reason?: string | null;
  operatorId?: string | null;
  operatorName?: string | null;
  remainingSeconds?: number;
  secondsUntilStart?: number;
}

export interface MaintenanceStartInput {
  reason: string;
  startAt: string;
  endAt: string;
}

export type MaintenanceRecordStatus = "SCHEDULED" | "ACTIVE" | "ENDED" | "CANCELLED";

/** 维护历史记录。 */
export interface MaintenanceRecord {
  id: string;
  reason?: string | null;
  startAt: string;
  endAt: string;
  actualStartAt?: string | null;
  actualEndAt?: string | null;
  status: MaintenanceRecordStatus | string;
  endMode?: string | null;
  operatorId?: string | null;
  operatorName?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface MaintenanceRecordPage {
  items: MaintenanceRecord[];
  total: number;
  page: number;
  pageSize: number;
}

/** 登录页维护公告：不包含操作人信息。 */
export interface MaintenancePublicStatus {
  active: boolean;
  scheduled: boolean;
  startAt?: string | null;
  endAt?: string | null;
  reason?: string | null;
  remainingSeconds?: number;
  secondsUntilStart?: number;
}

/** 服务状态页可读的维护记录：不包含操作人信息。 */
export interface MaintenancePublicRecord {
  id: string;
  reason?: string | null;
  startAt: string;
  endAt: string;
  actualStartAt?: string | null;
  actualEndAt?: string | null;
  status: MaintenanceRecordStatus | string;
  endMode?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface OnlineUser {
  userId: string;
  tenantId: string;
  username: string;
  displayName: string;
  tenantName: string;
  avatarUrl?: string | null;
  sessions: number;
  remainingSeconds: number[];
}

export interface ImportResult {
  imported: number;
  skipped: number;
  total: number;
  errors: string[];
}

export interface UserProfile {
  userId: string;
  realName?: string | null;
  gender?: string | null;
  birthday?: string | null;
  phone?: string | null;
  email?: string | null;
  location?: string | null;
  hometown?: string | null;
  website?: string | null;
  github?: string | null;
  linkedin?: string | null;
  wechat?: string | null;
  targetPosition?: string | null;
  expectedSalary?: string | null;
  workMode?: string | null;
  jobStatus?: string | null;
  availableDate?: string | null;
  school?: string | null;
  major?: string | null;
  degree?: string | null;
  graduationYear?: number | null;
  experienceYears?: number | null;
  currentCompany?: string | null;
  currentTitle?: string | null;
  skills?: string | null;
  languages?: string | null;
  bio?: string | null;
  avatarUrl?: string | null;
  updatedAt?: string | null;
}

export type TokenScope = "read" | "write" | "readwrite";
export type TokenResource =
  | "dashboard"
  | "applications"
  | "resumes"
  | "job_fairs"
  | "shares"
  | "statistics"
  | "trash";

export interface AccessToken {
  id: string;
  name: string;
  /** 完整授权码仅在创建成功时返回一次，列表中为 null。 */
  code?: string | null;
  /** 脱敏后的授权码，用于列表展示。 */
  codeMasked?: string;
  scope: TokenScope;
  resources: TokenResource[];
  enabled: boolean;
  expiresOn?: string | null;
  lastUsedAt?: string | null;
  createdAt?: string | null;
}

export interface AccessTokenLog {
  id: string;
  tokenId?: string | null;
  tokenName?: string | null;
  codePrefix?: string | null;
  scope?: TokenScope | null;
  resources: TokenResource[];
  result: "valid" | "invalid" | "expired" | "disabled" | "banned" | "maintenance";
  ip?: string | null;
  userAgent?: string | null;
  createdAt?: string | null;
}

export interface AccessTokenLogPage {
  items: AccessTokenLog[];
  total: number;
  page: number;
  pageSize: number;
}

export interface CancelStatus {
  applications: number;
  trash: number;
  resumes: number;
  /** 未删除的授权码数量。 */
  tokens: number;
  elevatedPermission: boolean;
}

export interface AccessTokenInput {
  name?: string;
  resources?: TokenResource[];
  expiresOn?: string | null;
}

export interface AuthResponse {
  token?: string;
  expiresAt?: string;
  user?: User;
  /** 账号开启二次验证时：第一步登录不签发令牌，需要继续提交 TOTP 验证码。 */
  mfaRequired?: boolean;
  mfaTicket?: string;
  mfaExpiresAt?: string;
}

export interface TwoFactorStatus {
  enabled: boolean;
  enabledAt?: string | null;
  pending: boolean;
}

export interface TwoFactorSetup {
  secret: string;
  otpauthUrl: string;
  account: string;
}

export interface CaptchaResponse {
  captchaId: string;
  image: string;
  expiresIn: number;
}

export interface PublicConfig {
  categories: Category[];
  statuses: Status[];
  timelineStatuses: Status[];
  channels: string[];
  priorities: string[];
  workModes: string[];
  maxResumeSizeMb: number;
  registrationEnabled: boolean;
  captchaEnabled: boolean;
  onlineMode: "redis" | "memory";
}

export interface Application {
  id: string;
  category: Category;
  companyName: string;
  link: string;
  year: number;
  position?: string;
  status: Status;
  channel?: string;
  city?: string;
  salary?: string;
  contact?: string;
  contactInfo?: string;
  workMode?: string;
  priority?: string;
  interviewRound?: number;
  nextActionAt?: string;
  notes?: string;
  pinned: boolean;
  appliedAt: string;
  createdAt: string;
  updatedAt: string;
  statusDays?: number;
  screeningDays?: number;
}

export interface ApplicationList {
  items: Application[];
  total: number;
  page: number;
  pageSize: number;
}

export interface ApplicationInput {
  category: Category;
  companyName: string;
  link: string;
  year?: number;
  position?: string;
  status: Status;
  channel?: string;
  city?: string;
  salary?: string;
  contact?: string;
  contactInfo?: string;
  workMode?: string;
  priority?: string;
  interviewRound?: number;
  nextActionAt?: string;
  notes?: string;
  pinned?: boolean;
}

export type ApplicationUpdate = Partial<ApplicationInput>;

export interface ListParams {
  search?: string;
  category?: Category | "all";
  status?: Status | "all";
  channel?: string;
  priority?: string;
  year?: number | "all";
  from?: string;
  to?: string;
  page?: number;
  pageSize?: number;
}

export interface HistoryItem {
  id: string;
  applicationId: string;
  status: Status;
  changedAt: string;
  /** 笔试 / 面试出现多轮时由后端返回的轮次编号（从 1 开始）；单轮为空。 */
  round?: number;
  daysSincePrevious?: number;
  daysInStatus?: number;
}

export interface HistoryResponse {
  items: HistoryItem[];
  missingStatuses: Status[];
  screeningDays: number;
  appliedAt: string;
}

export interface TrashItem {
  id: string;
  originalId: string;
  companyName: string;
  category: Category;
  status: Status;
  link: string;
  pinned: boolean;
  appliedAt: string;
  deletedAt: string;
  history: HistoryItem[];
}

export interface TrashList {
  items: TrashItem[];
  total: number;
}

export interface Resume {
  id: string;
  name: string;
  tags: string[];
  fileName: string;
  fileType: string;
  fileSize: number;
  encrypted: boolean;
  pinned: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ResumeList {
  items: Resume[];
  total: number;
}

export interface Stats {
  total: number;
  resumes: number;
  byCategory: Record<Category, number>;
  byStatus: Record<Status, number>;
  byCategoryStatus: Record<Category, Record<Status, number>>;
  byYear: Record<string, number>;
  stuckScreening: {
    count: number;
    averageDays: number;
    maxDays: number;
  };
  goal?: GoalInfo;
}

export interface DailyStat {
  date: string;
  category: Category;
  count: number;
}

export interface DailyStats {
  daily: DailyStat[];
}

export interface FunnelStage {
  key: "applied" | Status;
  count: number;
  conversion: number;
}

export interface CompanyFunnel {
  company: string;
  total: number;
  interviews: number;
  offers: number;
  interviewRate: number;
  interviewToOfferRate: number;
  offerRate: number;
}

export interface FunnelStats {
  total: number;
  stages: FunnelStage[];
  averageDaysToInterview: number;
  averageInterviewToOffer: number;
  companies: CompanyFunnel[];
  interviewCount: number;
  offerCount: number;
}

/** 周投递目标与连续打卡（仪表盘 / 统计页共用）。 */
export interface GoalInfo {
  weeklyTarget: number;
  thisWeek: number;
  completionRate: number;
  streakWeeks: number;
}

export interface ChannelStat {
  channel: string;
  total: number;
  interviews: number;
  offers: number;
  interviewRate: number;
  offerRate: number;
  interviewToOfferRate: number;
}

export interface StatsCycle {
  appliedToInterview: number;
  appliedToOffer: number;
  interviewToOffer: number;
}

export interface StatsCohort {
  year: number;
  category: Category;
  total: number;
  interviews: number;
  offers: number;
  interviewRate: number;
  offerRate: number;
}

/** 统计增强数据（对应后端 EnhancedStatsVO）。 */
export interface EnhancedStats {
  channels: ChannelStat[];
  byCity: Record<string, number>;
  byPosition: Record<string, number>;
  bySalary: Record<string, number>;
  cycle: StatsCycle;
  goal: GoalInfo;
  cohorts: StatsCohort[];
}

/** 同公司同岗位重复投递分组。 */
export interface DuplicateItem {
  id: string;
  companyName: string;
  position: string | null;
  status: Status;
  category: Category;
  year: number;
  appliedAt: string;
}

export interface DuplicateGroup {
  companyName: string;
  position: string | null;
  items: DuplicateItem[];
}

/** 分享链接（本人端列表项）。 */
export interface ShareLink {
  id: string;
  /** application / collection。 */
  shareType: "application" | "collection";
  applicationId: string | null;
  collectionId?: string | null;
  shareUuid: string;
  isPublic: boolean;
  /** 未公开链接的访问密码（仅本人端返回）。 */
  password?: string | null;
  allowComment: boolean;
  allowAnonymousComment: boolean;
  enabled: boolean;
  startAt: string | null;
  endAt: string | null;
  totalLikes: number;
  totalDislikes: number;
  createdAt: string;
}

export interface SharedComment {
  id: string;
  parentId: string | null;
  nickname: string;
  content: string;
  createdAt: string;
  likes: number;
  dislikes: number;
  anonymous: boolean;
  /** 登录评论者的头像地址；匿名评论或未设置头像时为空。 */
  avatarUrl?: string | null;
  /** 当前访客已点赞（true 时按钮高亮，再次点击为取消）。 */
  liked?: boolean;
  /** 当前访客已点踩。 */
  disliked?: boolean;
  contact?: string;
  children: SharedComment[];
}

export interface SharedCommentInput {
  content: string;
  parentId?: string | null;
  anonymous: boolean;
  nickname?: string;
  contact?: string;
}

/** 分享页投递视图（对应后端 SharedApplicationViewVO）。 */
export interface SharedApplicationView {
  shareUuid: string;
  /** 分享链接序号（share_link.id），点赞/踩时作为反应目标序号。 */
  linkId: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
  allowReaction: boolean;
  startAt: string | null;
  endAt: string | null;
  totalLikes: number;
  totalDislikes: number;
  /** 当前访问者已点赞（true 时按钮高亮，再次点击为取消）。 */
  liked: boolean;
  /** 当前访问者已点踩。 */
  disliked: boolean;
  /** application / collection；投递集分享时使用 collectionItems 分页展示。 */
  shareType: "application" | "collection";
  application: Application;
  history: HistoryResponse;
  /** 投递集名称（仅 shareType = collection）。 */
  collectionName?: string | null;
  collectionItemCount?: number | null;
  collectionItems?: SharedCollectionItem[];
}

/** 分享页投递集中的一条投递。 */
export interface SharedCollectionItem {
  itemId: string;
  applicationId: string;
  sortOrder: number;
  application: Application;
  history: HistoryResponse;
}

/** 分享操作弹窗信息：分享记录 ID 校验通过后返回。 */
export interface ShareInfo {
  id: string;
  shareType: "application" | "collection";
  applicationId: string | null;
  collectionId?: string | null;
  shareUuid: string;
  isPublic: boolean;
  /** 未公开链接的访问密码；公开链接为空。 */
  password?: string | null;
  companyName?: string | null;
  position?: string | null;
  collectionName?: string | null;
  collectionItemCount?: number | null;
}

export interface ShareLinkDetail extends ShareLink {
  comments: SharedComment[];
}

/** 管理页列表项：链接信息 + 投递摘要 + 合并后的赞/踩与评论计数。 */
export interface ShareLinkManage extends ShareLink {
  companyName: string;
  position: string | null;
  year?: number;
  category?: Category;
  status?: Status;
  /** 投递集摘要（仅 shareType = collection）。 */
  collectionName?: string | null;
  collectionItemCount?: number | null;
  commentCount: number;
}

/** 投递集（本人端）。 */
export interface ApplicationCollection {
  id: string;
  name: string;
  shareLinkId: string | null;
  shareUuid: string | null;
  isPublic: boolean;
  password?: string | null;
  allowComment: boolean;
  allowAnonymousComment: boolean;
  enabled: boolean;
  startAt: string;
  endAt: string;
  itemCount: number;
  totalLikes: number;
  totalDislikes: number;
  createdAt: string;
  updatedAt: string;
}

/** 投递集子项：父子关系行 + 投递详情。 */
export interface ApplicationCollectionItem {
  id: string;
  collectionId: string;
  applicationId: string;
  sortOrder: number;
  application: Application;
}

export interface ApplicationCollectionItemPage {
  items: ApplicationCollectionItem[];
  total: number;
  page: number;
  pageSize: number;
}

export interface ShareReactionResult {
  likes: number;
  dislikes: number;
  /** 当前操作者操作后的反应方向：like / dislike / null（已取消）。 */
  mine: "like" | "dislike" | null;
}

export interface Preferences {
  idleLockEnabled: boolean;
  idleLockMinutes: number;
  browserNotificationEnabled: boolean;
}

export interface OnlineStatus {
  mode: "redis" | "memory";
  onlineUsers: number;
  online: boolean;
}

export type DatabaseDriver = "mysql" | "postgresql";

export interface DatabaseSettings {
  type: DatabaseDriver | string;
  host: string;
  port: number;
  name: string;
  username: string;
  password: string;
  params: string;
  maxPoolSize: number;
  url?: string;
  driver?: string;
}

export interface DatabaseInfo {
  settings: DatabaseSettings;
  supportedTypes: DatabaseDriver[];
  profile: string;
  configFile: string;
  dataDir: string;
  editable: boolean;
}

export interface DatabaseTestResult {
  ok: boolean;
  message: string;
}

export interface SystemInfo {
  javaVersion: string;
  driver: string;
  database: string;
  location: string;
  profile: string;
  dataDir: string;
  onlineMode: "redis" | "memory";
}

export interface DeleteResult {
  deleted: number;
}

export interface QuickEntryDefaults {
  defaultCategory: Category;
  serverTime: string;
}

export interface YearList {
  items: number[];
}

/** 仪表盘待处理事项类型：待定 / 笔试 / 面试。 */
export type PendingEventType = "pending" | "written" | "interview";
export const PENDING_EVENT_TYPES: PendingEventType[] = ["pending", "written", "interview"];

/** 服务器时间推导的事项状态。 */
export type PendingEventState = "notStarted" | "comingSoon" | "ongoing" | "ended";

export interface PendingEvent {
  id: string;
  /** 来源：pendingEvent 手工事项 / jobFair 招聘会；招聘会条目只读，点击跳转招聘会详情。 */
  sourceType?: "pendingEvent" | "jobFair";
  companyName: string;
  eventType: PendingEventType;
  state?: PendingEventState;
  startAt: string;
  endAt: string;
  link: string;
  notes?: string;
  /** 携带投递编号且类型为笔试/面试时，后端已同步修改投递状态。 */
  applicationSynced?: boolean;
  /** 事项关联的投递记录编号，纯手工输入的事项为空。 */
  applicationId?: string;
  /** 事项关联的投递记录（application_changes）编号。 */
  applicationChangeId?: string;
}

export interface PendingEventInput {
  /**
   * 公司搜索选中的投递记录编号；纯手工输入时不传。
   * 显式传 null 表示解除关联（修改时前端清空联想选中后提交）。
   */
  applicationId?: string | null;
  companyName: string;
  eventType: PendingEventType;
  startAt: string;
  endAt: string;
  link: string;
  notes?: string;
}

/** 事项表单公司搜索联想项（按年度降序）。 */
export interface ApplicationSuggest {
  id: string;
  companyName: string;
  category: Category;
  year?: number;
  status: Status;
  link: string;
}

/** 联想分页返回，结构与 ApplicationList 一致。 */
export interface ApplicationSuggestList {
  items: ApplicationSuggest[];
  total: number;
  page: number;
  pageSize: number;
}

export interface DashboardSummary {
  categoryCounts: Record<Category, number>;
  todayCount: number;
}

export interface CalendarItem {
  id: string;
  companyName: string;
  eventType: PendingEventType;
  /** 来源：pendingEvent 手工事项 / jobFair 招聘会。 */
  sourceType?: "pendingEvent" | "jobFair";
  startAt: string;
  endAt: string;
}

export interface DashboardCalendar {
  month: string;
  days: Record<string, CalendarItem[]>;
}

export interface DashboardDayDetail {
  date: string;
  items: PendingEvent[];
}

export interface DashboardData {
  serverTime: string;
  greeting: "morning" | "noon" | "evening";
  today: string;
  summary: DashboardSummary;
  pending: PendingEvent[];
  calendar: DashboardCalendar;
}

/** 招聘会状态：由后端按服务器时间计算。 */
export type JobFairStatus = "not_started" | "coming_soon" | "ongoing" | "ended";

/** 招聘会类型：normal 普通招聘会，private 私人投递。 */
export type JobFairType = "normal" | "private";

/** 招聘会意向岗位：一个企业可维护多个岗位，每个岗位记录工作地点与薪资。 */
export interface JobFairPosition {
  id?: string;
  type?: JobFairType;
  /** 是否投递完毕：私人投递可用。 */
  isFaired?: boolean;
  position: string;
  location?: string;
  salary?: string;
  requirement?: string;
  sortOrder?: number;
}

/** 招聘会意向企业。 */
export interface JobFairCompany {
  id: string;
  jobFairId: string;
  type?: JobFairType;
  /** 是否投递完毕：私人投递可用。 */
  isFaired?: boolean;
  companyName: string;
  booth: string;
  industry?: string;
  position?: string;
  /** 意向岗位列表：一个企业一组岗位，展示时按「岗位-工作地点-薪资」组合。 */
  positions?: JobFairPosition[];
  contact?: string;
  contactPhone?: string;
  remark?: string;
  createdAt?: string;
  updatedAt?: string;
}

/** 招聘会列表 / 详情：详情接口额外返回 companies 与实时状态。 */
export interface JobFair {
  id: string;
  type: JobFairType;
  /** 关联分享链接 UUID（普通公开链接或私人投递专属链接）。 */
  shareUuid?: string;
  name: string;
  province: string;
  city: string;
  district: string;
  address: string;
  location: string;
  expectedCompanyCount?: number;
  startAt: string;
  endAt: string;
  remarks?: string;
  status: JobFairStatus;
  companyCount: number;
  /** 公开链接是否处于启用状态；启用期间禁止修改或删除招聘会基本信息。 */
  publicLinkEnabled?: boolean;
  companies?: JobFairCompany[];
  createdAt?: string;
  updatedAt?: string;
}

/** 招聘会分页返回。 */
export interface JobFairPage {
  items: JobFair[];
  total: number;
  page: number;
  pageSize: number;
}

/** 新增 / 修改招聘会请求体（requestId 通过 X-Request-Id 请求头发送）。 */
export interface JobFairInput {
  name: string;
  province: string;
  city: string;
  district: string;
  address: string;
  expectedCompanyCount?: number | null;
  startAt: string;
  endAt: string;
  remarks?: string;
}

/** 新增 / 修改意向岗位请求体。 */
export interface JobFairPositionInput {
  position: string;
  location?: string;
  salary?: string;
  requirement?: string;
}

/** 新增 / 修改意向企业请求体（requestId 通过 X-Request-Id 请求头发送）。 */
export interface JobFairCompanyInput {
  companyName: string;
  booth: string;
  industry?: string;
  contact?: string;
  contactPhone?: string;
  remark?: string;
  /** 意向岗位列表：一个企业一组岗位，随企业一起保存。 */
  positions?: JobFairPositionInput[];
}

/** 招聘会公开链接设置（本人端）。 */
export interface JobFairShare {
  id: string;
  jobFairId: string;
  shareUuid: string;
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
  enabled: boolean;
  startAt: string;
  endAt: string;
  createdAt?: string;
  updatedAt?: string;
}

/** 生成 / 修改招聘会公开链接的请求体（requestId 通过 X-Request-Id 请求头发送）。 */
export interface JobFairShareInput {
  startAt: string;
  endAt: string;
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/** 从公开招聘会加入私人投递的请求体。 */
export interface PrivateJobFairCreateInput {
  shareUuid: string;
  password?: string;
  companyIds: string[];
}

/** 招聘会公开页评论。 */
export interface JobFairComment {
  id: string;
  parentId?: string | null;
  nickname: string;
  content: string;
  anonymous: boolean;
  likes: number;
  dislikes: number;
  liked: boolean;
  disliked: boolean;
  /** 登录评论者头像地址；匿名或未设置头像时为空。 */
  avatarUrl?: string | null;
  createdAt: string;
  children: JobFairComment[];
}

/** 招聘会公开页视图：只读内容 + 评论设置 + 评论列表。 */
export interface JobFairPublicView {
  jobFair: JobFair;
  allowComment: boolean;
  allowAnonymousComment: boolean;
  startAt: string;
  endAt: string;
  comments: JobFairComment[];
}

/** 招聘会公开页评论请求体。 */
export interface JobFairCommentInput {
  content: string;
  parentId?: string | null;
  nickname?: string;
  contact?: string;
  anonymous?: boolean;
}

/** 招聘会公开页评论点赞 / 点踩请求体。 */
export interface JobFairReactionInput {
  reaction: "like" | "dislike";
  action?: "add" | "remove";
  visitorId: string;
}
