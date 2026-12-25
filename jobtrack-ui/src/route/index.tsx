import { lazy, Suspense, type ReactNode } from "react";
import type { RouteObject } from "react-router-dom";
import { Navigate, useParams } from "react-router-dom";
import { Spin } from "antd";
import { useAuth } from "../context/AuthContext";
import { AppLayout } from "../layouts/AppLayout";
import {
  canGrantPermissions,
  canManageMaintenance,
  canManageNotifications,
  canManageOAuthApps,
  canManageUsers,
  canViewOnline,
  canViewOperations,
  hasAdminPermission,
  isAdminUser,
} from "../utils/permissions";

/** 路由懒加载期间的兜底占位。 */
function PageSuspense({ children }: { children: ReactNode }) {
  return (
    <Suspense
      fallback={
        <div style={{ display: "grid", placeItems: "center", minHeight: "60vh" }}>
          <Spin size="large" />
        </div>
      }
    >
      {children}
    </Suspense>
  );
}

// 所有业务页面按路由懒加载，各自独立分包，避免进入首屏主包。
const AccountCancelEntryPage = lazy(() =>
  import("../pages/AccountCancelEntryPage").then((module) => ({ default: module.AccountCancelEntryPage })),
);
const AccountCancelPage = lazy(() =>
  import("../pages/AccountCancelPage").then((module) => ({ default: module.AccountCancelPage })),
);
const AccountPage = lazy(() =>
  import("../pages/AccountPage").then((module) => ({ default: module.AccountPage })),
);
const AccountProfilePage = lazy(() =>
  import("../pages/AccountProfilePage").then((module) => ({ default: module.AccountProfilePage })),
);
const AccountTokensPage = lazy(() =>
  import("../pages/AccountTokensPage").then((module) => ({ default: module.AccountTokensPage })),
);
const AccountSsoPage = lazy(() =>
  import("../pages/AccountSsoPage").then((module) => ({ default: module.AccountSsoPage })),
);
const OAuthLoginPage = lazy(() =>
  import("../pages/OAuthLoginPage").then((module) => ({ default: module.OAuthLoginPage })),
);
const OAuthConsentPage = lazy(() =>
  import("../pages/OAuthConsentPage").then((module) => ({ default: module.OAuthConsentPage })),
);
const OAuthCallbackPage = lazy(() =>
  import("../pages/OAuthCallbackPage").then((module) => ({ default: module.OAuthCallbackPage })),
);
const AccountResumePage = lazy(() =>
  import("../features/profile/AccountResumePage").then((module) => ({ default: module.AccountResumePage })),
);
const PublicProfileLayout = lazy(() =>
  import("../features/profile/PublicProfilePage").then((module) => ({ default: module.PublicProfileLayout })),
);
const PublicProfileIndex = lazy(() =>
  import("../features/profile/PublicProfilePage").then((module) => ({ default: module.PublicProfileIndex })),
);
const PublicProfileResumeTab = lazy(() =>
  import("../features/profile/PublicProfilePage").then((module) => ({ default: module.PublicProfileResumeTab })),
);
const PublicProfileCollectionsTab = lazy(() =>
  import("../features/profile/PublicProfilePage").then((module) => ({ default: module.PublicProfileCollectionsTab })),
);
const PublicProfileSharesTab = lazy(() =>
  import("../features/profile/PublicProfilePage").then((module) => ({ default: module.PublicProfileSharesTab })),
);
const PublicProfileJobFairsTab = lazy(() =>
  import("../features/profile/PublicProfilePage").then((module) => ({ default: module.PublicProfileJobFairsTab })),
);
const TwoFactorPage = lazy(() =>
  import("../pages/TwoFactorPage").then((module) => ({ default: module.TwoFactorPage })),
);
const ApplicationDetailPage = lazy(() =>
  import("../pages/ApplicationDetailPage").then((module) => ({ default: module.ApplicationDetailPage })),
);
const DashboardPage = lazy(() =>
  import("../pages/DashboardPage").then((module) => ({ default: module.DashboardPage })),
);
const AiPage = lazy(() =>
  import("../pages/AiPage").then((module) => ({ default: module.AiPage })),
);
const JobFairSharedPage = lazy(() =>
  import("../pages/JobFairSharedPage").then((module) => ({ default: module.JobFairSharedPage })),
);
const OverviewPage = lazy(() =>
  import("../pages/OverviewPage").then((module) => ({ default: module.OverviewPage })),
);
const ResumesPage = lazy(() =>
  import("../pages/ResumesPage").then((module) => ({ default: module.ResumesPage })),
);
const ShareManagePage = lazy(() =>
  import("../pages/ShareManagePage").then((module) => ({ default: module.ShareManagePage })),
);
const SharedApplicationPage = lazy(() =>
  import("../pages/SharedApplicationPage").then((module) => ({ default: module.SharedApplicationPage })),
);
const ServiceStatusPage = lazy(() =>
  import("../pages/ServiceStatusPage").then((module) => ({ default: module.ServiceStatusPage })),
);
const SettingsPage = lazy(() =>
  import("../pages/SettingsPage").then((module) => ({ default: module.SettingsPage })),
);
const TrashPage = lazy(() =>
  import("../pages/TrashPage").then((module) => ({ default: module.TrashPage })),
);
const StatisticsPage = lazy(() =>
  import("../pages/StatisticsPage").then((module) => ({ default: module.StatisticsPage })),
);
const JobFairsPage = lazy(() =>
  import("../pages/JobFairsPage").then((module) => ({ default: module.JobFairsPage })),
);
const JobFairDetailPage = lazy(() =>
  import("../pages/JobFairDetailPage").then((module) => ({ default: module.JobFairDetailPage })),
);
const AdminOnlinePage = lazy(() =>
  import("../pages/admin/AdminOnlinePage").then((module) => ({ default: module.AdminOnlinePage })),
);
const AdminOperationsPage = lazy(() =>
  import("../pages/admin/AdminOperationsPage").then((module) => ({ default: module.AdminOperationsPage })),
);
const AdminNotificationsPage = lazy(() =>
  import("../pages/admin/AdminNotificationsPage").then((module) => ({ default: module.AdminNotificationsPage })),
);
const NotificationsPage = lazy(() =>
  import("../pages/NotificationsPage").then((module) => ({ default: module.NotificationsPage })),
);
const AdminPage = lazy(() =>
  import("../pages/admin/AdminPage").then((module) => ({ default: module.AdminPage })),
);
const AdminPermissionsPage = lazy(() =>
  import("../pages/admin/AdminPermissionsPage").then((module) => ({ default: module.AdminPermissionsPage })),
);
const AdminOAuthAppsPage = lazy(() =>
  import("../pages/admin/AdminOAuthAppsPage").then((module) => ({ default: module.AdminOAuthAppsPage })),
);
const AdminMaintenancePage = lazy(() =>
  import("../pages/admin/AdminMaintenancePage").then((module) => ({ default: module.AdminMaintenancePage })),
);
const AdminUserDetailPage = lazy(() =>
  import("../pages/admin/AdminUserDetailPage").then((module) => ({ default: module.AdminUserDetailPage })),
);
const AdminUsersPage = lazy(() =>
  import("../pages/admin/AdminUsersPage").then((module) => ({ default: module.AdminUsersPage })),
);

/** 管理员路由守卫：按子功能权限决定是否渲染管理员页面。 */
function AdminRoute({ children, permission }: { children: ReactNode; permission?: string }) {
  const { user } = useAuth();
  const allowed = permission
    ? hasAdminPermission(user, permission)
    : isAdminUser(user);
  return allowed ? <>{children}</> : <Navigate to="/" replace />;
}

/** 进入 /admin 时跳到当前账号拥有的第一个管理子页面。 */
function AdminIndexRedirect() {
  const { user } = useAuth();
  if (canManageUsers(user)) return <Navigate to="users" replace />;
  if (canViewOnline(user)) return <Navigate to="online" replace />;
  if (canViewOperations(user)) return <Navigate to="operations" replace />;
  if (canManageNotifications(user)) return <Navigate to="notifications" replace />;
  if (canManageOAuthApps(user)) return <Navigate to="oauth-apps" replace />;
  if (canGrantPermissions(user)) return <Navigate to="permissions" replace />;
  if (canManageMaintenance(user)) return <Navigate to="maintenance" replace />;
  return <Navigate to="/" replace />;
}

/**
 * 登录完成后的跳转：支持 ?next=/resume-detail/{uuid} 这类
 * 「未登录评论 → 去登录 → 回到分享页」的重定向链路。
 */
function LoginRedirect() {
  const { user } = useAuth();
  const next = new URLSearchParams(window.location.search).get("next");
  if (user && next && next.startsWith("/") && !next.startsWith("//")) {
    return <Navigate to={next} replace />;
  }
  return <Navigate to="/" replace />;
}

/** 管理员查看指定用户的投递详情，详情接口会切换到目标用户的工作区。 */
function AdminApplicationDetailRoute() {
  const params = useParams();
  const userId = params.userId && /^[0-9]{1,50}$/.test(params.userId) ? params.userId : null;
  if (!userId) {
    return <Navigate to="/admin/users" replace />;
  }
  return (
    <PageSuspense>
      <ApplicationDetailPage adminUserId={userId} />
    </PageSuspense>
  );
}

/** 管理员查看指定用户的招聘会详情，详情接口会切换到目标用户的工作区。 */
function AdminJobFairDetailRoute() {
  const params = useParams();
  const userId = params.userId && /^[0-9]{1,50}$/.test(params.userId) ? params.userId : null;
  if (!userId) {
    return <Navigate to="/admin/users" replace />;
  }
  return (
    <PageSuspense>
      <JobFairDetailPage adminUserId={userId} />
    </PageSuspense>
  );
}

const page = (element: ReactNode) => <PageSuspense>{element}</PageSuspense>;

/**
 * 应用路由表。
 *
 * <p>这里只维护路由属性（路径、页面元素、子路由与权限守卫），
 * 具体渲染交给 App.tsx 的 useRoutes。所有业务页面均按路由懒加载，
 * 避免非首屏页面（管理后台、分享管理、简历库等）进入首屏主包。</p>
 */
export const appRoutes: RouteObject[] = [
  // 已登录时访问登录/注册页，回到工作台（或 next 参数指向的页面）。
  { path: "/login", element: <LoginRedirect /> },
  { path: "/register", element: <LoginRedirect /> },
  // OAuth 2.1 单点登录：独立整页，不套控制台外壳；登录页复用现有 LoginPage（含 2FA）。
  { path: "/oauth/login", element: page(<OAuthLoginPage />) },
  { path: "/oauth/consent", element: page(<OAuthConsentPage />) },
  { path: "/oauth/callback", element: page(<OAuthCallbackPage />) },
  { path: "/oauth/aigc-callback", element: <Navigate to="/oauth/callback" replace /> },
  // 申请注销是独立整页，不套控制台外壳。
  { path: "/account/cancel/flow", element: page(<AccountCancelPage />) },
  // 分享页是公开只读页面：访客无需登录即可查看，不套控制台外壳。
  { path: "resume-detail/:uuid", element: page(<SharedApplicationPage />) },
  // 招聘会公开页同样无需登录，只读查看招聘会、意向企业与评论。
  { path: "job-fair-share/:uuid", element: page(<JobFairSharedPage />) },
  // 服务状态页公开可读：展示当前维护状态与最近维护记录。
  { path: "service-status", element: page(<ServiceStatusPage />) },
  // 公开个人主页：题头 + 横向路由菜单（简历 / 投递集 / 投递链接 / 招聘会）。
  {
    path: "u/:userId",
    element: page(<PublicProfileLayout />),
    children: [
      { index: true, element: page(<PublicProfileIndex />) },
      { path: "resume", element: page(<PublicProfileResumeTab />) },
      { path: "collections", element: page(<PublicProfileCollectionsTab />) },
      { path: "shares", element: page(<PublicProfileSharesTab />) },
      { path: "job-fairs", element: page(<PublicProfileJobFairsTab />) },
    ],
  },
  {
    element: <AppLayout />,
    children: [
      // 进入页面默认打开仪表盘。
      { index: true, element: <Navigate to="/dashboard" replace /> },
      { path: "dashboard", element: page(<OverviewPage />) },
      { path: "ai", element: page(<AiPage />) },
      { path: "all", element: page(<DashboardPage category="all" />) },
      { path: "spring", element: page(<DashboardPage category="spring" />) },
      { path: "autumn", element: page(<DashboardPage category="autumn" />) },
      { path: "internship", element: page(<DashboardPage category="internship" />) },
      { path: "social", element: page(<DashboardPage category="social" />) },
      { path: "resumes", element: page(<ResumesPage />) },
      { path: "job-fairs", element: page(<JobFairsPage />) },
      { path: "job-fairs/:id", element: page(<JobFairDetailPage />) },
      { path: "shares", element: page(<ShareManagePage />) },
      { path: "notifications", element: page(<NotificationsPage />) },
      { path: "statistics", element: page(<StatisticsPage />) },
      { path: "trash", element: page(<TrashPage />) },
      { path: "settings", element: page(<SettingsPage />) },
      {
        path: "account",
        element: page(<AccountPage />),
        children: [
          { index: true, element: <Navigate to="profile" replace /> },
          { path: "profile", element: page(<AccountProfilePage />) },
          { path: "resume", element: page(<AccountResumePage />) },
          { path: "two-factor", element: page(<TwoFactorPage />) },
          { path: "tokens", element: page(<AccountTokensPage />) },
          { path: "sso", element: page(<AccountSsoPage />) },
          { path: "cancel", element: page(<AccountCancelEntryPage />) },
        ],
      },
      {
        path: "admin",
        element: (
          <AdminRoute>
            {page(<AdminPage />)}
          </AdminRoute>
        ),
        children: [
          { index: true, element: <AdminIndexRedirect /> },
          {
            path: "users",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                {page(<AdminUsersPage />)}
              </AdminRoute>
            ),
          },
          {
            path: "users/:id",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                {page(<AdminUserDetailPage />)}
              </AdminRoute>
            ),
          },
          {
            path: "users/:userId/applications/:id",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                <AdminApplicationDetailRoute />
              </AdminRoute>
            ),
          },
          {
            path: "users/:userId/job-fairs/:id",
            element: (
              <AdminRoute permission="ADMIN_USERS">
                <AdminJobFairDetailRoute />
              </AdminRoute>
            ),
          },
          {
            path: "online",
            element: (
              <AdminRoute permission="ADMIN_ONLINE">
                {page(<AdminOnlinePage />)}
              </AdminRoute>
            ),
          },
          {
            path: "operations",
            element: (
              <AdminRoute permission="ADMIN_OPERATIONS">
                {page(<AdminOperationsPage />)}
              </AdminRoute>
            ),
          },
          {
            path: "notifications",
            element: (
              <AdminRoute permission="ADMIN_NOTIFICATIONS">
                {page(<AdminNotificationsPage />)}
              </AdminRoute>
            ),
          },
          {
            path: "oauth-apps",
            element: (
              <AdminRoute permission="ADMIN_OAUTH_APPS">
                {page(<AdminOAuthAppsPage />)}
              </AdminRoute>
            ),
          },
          {
            path: "permissions",
            element: (
              <AdminRoute permission="ADMIN_PERMISSIONS">
                {page(<AdminPermissionsPage />)}
              </AdminRoute>
            ),
          },
          {
            path: "maintenance",
            element: (
              <AdminRoute permission="ADMIN_MAINTENANCE">
                {page(<AdminMaintenancePage />)}
              </AdminRoute>
            ),
          },
        ],
      },
      // 直接访问 /applications 时跳转到主列表，避免落到仪表盘造成困惑。
      { path: "applications", element: <Navigate to="/all" replace /> },
      { path: "applications/:id", element: page(<ApplicationDetailPage />) },
      { path: "*", element: <Navigate to="/" replace /> },
    ],
  },
];

export default appRoutes;
