import {
  useEffect,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type MouseEvent as ReactMouseEvent,
} from "react";
import {
  AppstoreOutlined,
  BarChartOutlined,
  BellOutlined,
  CloseOutlined,
  DashboardOutlined,
  DeleteOutlined,
  FileTextOutlined,
  InboxOutlined,
  KeyOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuOutlined,
  MenuUnfoldOutlined,
  MoonOutlined,
  ProfileOutlined,
  SearchOutlined,
  SettingOutlined,
  ShareAltOutlined,
  SafetyCertificateOutlined,
  ShopOutlined,
  SolutionOutlined,
  StarOutlined,
  SunOutlined,
  TeamOutlined,
  ToolOutlined,
  UserSwitchOutlined,
  AuditOutlined,
  HistoryOutlined,
} from "@ant-design/icons";
import { App as AntdApp, Breadcrumb, Drawer, Dropdown, Menu as AntdMenu, Tooltip, type MenuProps } from "antd";
import dayjs from "dayjs";
import {
  NavLink,
  Outlet,
  useLocation,
  useNavigate,
} from "react-router-dom";
import type { PageTab } from "../store/slices/tabsSlice";
import { useAuth } from "../context/AuthContext";
import { useMediaQuery } from "../hooks/useMediaQuery";
import { BrowserNotificationToggle } from "../components/BrowserNotificationToggle";
import { UserSearchModal } from "../features/profile/UserSearchModal";
import { useProfileText } from "../features/profile/useProfileText";
import { useI18n } from "../i18n";
import { useAppDispatch, useAppSelector } from "../store/hooks";
import { closeAllTabs, closeTab, syncRoute } from "../store/slices/tabsSlice";
import { setSidebarCollapsed, toggleTheme } from "../store/slices/uiSlice";
import { APP_NAME } from "../utils/appInfo";
import aigcLogo from "../assets/aigc-logo.svg";
import {
  canGrantPermissions,
  canManageMaintenance,
  canManageNotifications,
  canManageUsers,
  canViewOnline,
  canViewOperations,
  isAdminUser,
} from "../utils/permissions";

function withCount(label: string, count?: number) {
  return (
    <span className="menu-label">
      <span>{label}</span>
      <span className="menu-count">{count ?? 0}</span>
    </span>
  );
}

const PATH_KEYS: Record<string, string> = {
  "/dashboard": "nav.overview",
  "/all": "nav.all",
  "/spring": "nav.spring",
  "/autumn": "nav.autumn",
  "/internship": "nav.internship",
  "/social": "nav.social",
  "/resumes": "nav.resumes",
  "/job-fairs": "nav.jobFairs",
  "/shares": "nav.shares",
  "/notifications": "nav.notifications",
  "/ai": "nav.ai",
  "/statistics": "nav.statistics",
  "/trash": "nav.trash",
  "/settings": "nav.settings",
  "/account": "account.title",
  "/account/profile": "account.profileTab",
  "/account/resume": "profile.resumeTab",
  "/account/two-factor": "account.twoFactorTab",
  "/account/tokens": "account.tokensTab",
  "/account/sso": "account.ssoTab",
  "/admin": "admin.title",
  "/admin/users": "admin.users",
  "/admin/operations": "admin.operations",
  "/admin/online": "admin.online",
  "/admin/notifications": "admin.notifications",
  "/admin/permissions": "admin.permissions",
  "/admin/maintenance": "admin.maintenance",
};

/** 面包屑层级：group 为一级菜单，key 为当前页对应的二级菜单 / 顶级菜单。 */
const PATH_CRUMB: Record<string, { group?: string; key: string }> = {
  "/dashboard": { key: "nav.overview" },
  "/all": { group: "dash.eyebrow", key: "nav.all" },
  "/spring": { group: "dash.eyebrow", key: "nav.spring" },
  "/autumn": { group: "dash.eyebrow", key: "nav.autumn" },
  "/internship": { group: "dash.eyebrow", key: "nav.internship" },
  "/social": { group: "dash.eyebrow", key: "nav.social" },
  "/resumes": { group: "nav.resumes", key: "nav.resumeList" },
  "/job-fairs": { key: "nav.jobFairs" },
  "/shares": { key: "nav.shares" },
  "/notifications": { key: "nav.notifications" },
  "/ai": { key: "nav.ai" },
  "/statistics": { key: "nav.statistics" },
  "/trash": { key: "nav.trash" },
  "/settings": { key: "nav.settings" },
  "/account": { group: "nav.account", key: "account.title" },
  "/account/profile": { group: "nav.account", key: "account.profileTab" },
  "/account/resume": { group: "nav.account", key: "profile.resumeTab" },
  "/account/two-factor": { group: "nav.account", key: "account.twoFactorTab" },
  "/account/tokens": { group: "nav.account", key: "account.tokensTab" },
  "/account/sso": { group: "nav.account", key: "account.ssoTab" },
  "/admin": { group: "admin.group", key: "admin.title" },
  "/admin/users": { group: "admin.group", key: "admin.users" },
  "/admin/operations": { group: "admin.group", key: "admin.operations" },
  "/admin/online": { group: "admin.group", key: "admin.online" },
  "/admin/notifications": { group: "admin.group", key: "admin.notifications" },
  "/admin/permissions": { group: "admin.group", key: "admin.permissions" },
  "/admin/maintenance": { group: "admin.group", key: "admin.maintenance" },
};

function tabForPath(path: string): PageTab | null {
  if (path.startsWith("/applications/")) {
    return { path, labelKey: "detail.title", closable: true };
  }
  if (path.startsWith("/job-fairs/")) {
    return { path, labelKey: "nav.jobFairs", closable: true };
  }
  if (/^\/admin\/users\/\d+\/applications\/\d+$/.test(path)) {
    return { path, labelKey: "detail.title", closable: true };
  }
  if (path.startsWith("/admin/users/")) {
    return { path, labelKey: "admin.detailTitle", closable: true };
  }
  const labelKey = PATH_KEYS[path];
  if (!labelKey) {
    return null;
  }
  return { path, labelKey, closable: path !== "/dashboard" };
}

export function AppLayout() {
  const { t } = useI18n();
  const pt = useProfileText();
  const { message } = AntdApp.useApp();
  const { user, logout } = useAuth();
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const location = useLocation();
  const pageRef = useRef<HTMLDivElement>(null);
  const isMobile = useMediaQuery("(max-width: 900px)");
  const isTablet = useMediaQuery("(min-width: 901px) and (max-width: 1180px)");
  const isPhone = useMediaQuery("(max-width: 767px)");
  const stats = useAppSelector((state) => state.meta.stats);
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const uiStyle = useAppSelector((state) => state.ui.uiStyle);
  const collapsed = useAppSelector((state) => state.ui.sidebarCollapsed);
  const rail = !isMobile && (isTablet || collapsed);
  const tabs = useAppSelector((state) => state.tabs.tabs);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [userSearchOpen, setUserSearchOpen] = useState(false);
  const [openKeys, setOpenKeys] = useState<string[]>([
    "group:applications",
    "group:resumes",
  ]);
  const menuInteracted = useRef(false);

  useEffect(() => {
    const tab = tabForPath(location.pathname);
    if (tab) {
      dispatch(syncRoute(tab));
    }
  }, [dispatch, location.pathname]);

  useEffect(() => {
    const path = location.pathname;
    const group = path === "/resumes"
      ? "group:resumes"
      : path.startsWith("/admin/")
        ? "group:admin"
        : (path === "/all" || ["/spring", "/autumn", "/internship", "/social"].includes(path)
          || path.startsWith("/applications/"))
          ? "group:applications"
          : null;
    if (group) {
      setOpenKeys((current) => (current.includes(group) ? current : [...current, group]));
    }
  }, [location.pathname]);

  // 路由切换时重新触发页面进入动画，但不卸载页面组件。
  useLayoutEffect(() => {
    const node = pageRef.current;
    if (!node) return;
    node.classList.remove("is-entering");
    void node.offsetWidth;
    node.classList.add("is-entering");
  }, [location.pathname]);

  const menuItems = useMemo<MenuProps["items"]>(
    () => [
      // 一级菜单：仪表盘，位于菜单最顶部，默认打开；普通用户的通知紧跟在仪表盘下方。
      { key: "/dashboard", icon: <DashboardOutlined />, label: t("nav.overview") },
      { key: "/notifications", icon: <BellOutlined />, label: t("nav.notifications") },
      {
        key: "/ai",
        icon: <img className="nav-ai-logo" src={aigcLogo} alt="" aria-hidden="true" />,
        label: t("nav.ai"),
      },
      {
        key: "group:applications",
        icon: <InboxOutlined />,
        label: t("dash.eyebrow"),
        children: [
          { key: "/all", icon: <AppstoreOutlined />, label: withCount(t("nav.all"), stats?.total) },
          {
            key: "/spring",
            icon: <SunOutlined />,
            label: withCount(t("nav.spring"), stats?.byCategory?.spring),
          },
          {
            key: "/autumn",
            icon: <StarOutlined />,
            label: withCount(t("nav.autumn"), stats?.byCategory?.autumn),
          },
          {
            key: "/internship",
            icon: <SolutionOutlined />,
            label: withCount(t("nav.internship"), stats?.byCategory?.internship),
          },
          {
            key: "/social",
            icon: <TeamOutlined />,
            label: withCount(t("nav.social"), stats?.byCategory?.social),
          },
        ],
      },
      {
        key: "group:resumes",
        icon: <FileTextOutlined />,
        label: t("nav.resumes"),
        children: [
          {
            key: "/resumes",
            icon: <ProfileOutlined />,
            label: withCount(t("nav.resumeList"), stats?.resumes),
          },
        ],
      },
      // 一级菜单：投递分享（分享链接管理，见 ShareManagePage）。
      { key: "/job-fairs", icon: <ShopOutlined />, label: t("nav.jobFairs") },
      { key: "/shares", icon: <ShareAltOutlined />, label: t("nav.shares") },
      { key: "/statistics", icon: <BarChartOutlined />, label: t("nav.statistics") },
      { key: "/trash", icon: <DeleteOutlined />, label: t("nav.trash") },
      { key: "/settings", icon: <SettingOutlined />, label: t("nav.settings") },
      ...(isAdminUser(user)
        ? [{
            key: "group:admin",
            icon: <SafetyCertificateOutlined />,
            label: t("admin.group"),
            children: [
              ...(canManageUsers(user)
                ? [{ key: "/admin/users", icon: <UserSwitchOutlined />, label: t("admin.users") }]
                : []),
              ...(canViewOperations(user)
                ? [{ key: "/admin/operations", icon: <HistoryOutlined />, label: t("admin.operations") }]
                : []),
              ...(canViewOnline(user)
                ? [{ key: "/admin/online", icon: <TeamOutlined />, label: t("admin.online") }]
                : []),
              ...(canManageNotifications(user)
                ? [{ key: "/admin/notifications", icon: <BellOutlined />, label: t("admin.notifications") }]
                : []),
              ...(canGrantPermissions(user)
                ? [{ key: "/admin/permissions", icon: <AuditOutlined />, label: t("admin.permissions") }]
                : []),
              ...(canManageMaintenance(user)
                ? [{ key: "/admin/maintenance", icon: <ToolOutlined />, label: t("admin.maintenance") }]
                : []),
            ],
          }]
        : []),
    ],
    [stats, t, user],
  );

  const selectedKeys = useMemo(() => {
    const path = location.pathname;
    if (path.startsWith("/admin/users/")) {
      return ["/admin/users"];
    }
    if (path.startsWith("/job-fairs/")) {
      return ["/job-fairs"];
    }
    const known = ["/dashboard", "/all", "/spring", "/autumn", "/internship", "/social",
      "/resumes", "/job-fairs", "/shares", "/notifications", "/ai", "/statistics", "/trash",
      "/settings", "/admin/users", "/admin/operations", "/admin/online", "/admin/notifications",
      "/admin/permissions", "/admin/maintenance"];
    return known.includes(path) ? [path] : [];
  }, [location.pathname]);


  const meta = useMemo<{ trail: string[] }>(() => {
    const path = location.pathname;
    if (path.startsWith("/applications/")) {
      return { trail: [t("dash.eyebrow"), t("nav.all"), t("detail.title")] };
    }
    if (path.startsWith("/job-fairs/")) {
      return { trail: [t("nav.jobFairs"), t("jobFair.title")] };
    }
    if (path.startsWith("/admin/users/")) {
      if (/^\/admin\/users\/\d+\/applications\/\d+$/.test(path)) {
        return { trail: [t("admin.group"), t("admin.users"), t("detail.title")] };
      }
      return { trail: [t("admin.group"), t("admin.users"), t("admin.detailTitle")] };
    }
    const item = PATH_CRUMB[path];
    if (!item) {
      return { trail: [t("dash.eyebrow"), t("nav.all")] };
    }
    return { trail: item.group ? [t(item.group), t(item.key)] : [t(item.key)] };
  }, [location.pathname, t]);

  const handleLogout = async () => {
    await logout();
    message.success(t("auth.goLogin"));
  };

  const handleCloseTab = (event: ReactMouseEvent, path: string) => {
    event.stopPropagation();
    const remaining = tabs.filter((tab) => tab.path !== path);
    dispatch(closeTab(path));
    if (path === location.pathname) {
      navigate(remaining.length > 0 ? remaining[remaining.length - 1].path : "/dashboard");
    }
  };

  /** 一键关闭全部可关闭标签页（至少存在 2 个标签时显示），并给出 Ant Design 提示。 */
  const handleCloseAllTabs = () => {
    const currentClosed = tabs.some(
      (tab) => tab.closable && tab.path === location.pathname,
    );
    dispatch(closeAllTabs());
    if (currentClosed || location.pathname !== "/dashboard") {
      navigate("/dashboard");
    }
    message.success(t("tabs.closedAll"));
  };

  const sidebarContent = (
    <>
      <div className="brand">
        <img className="brand-logo" src="/logo.svg" alt={APP_NAME} />
        {!rail && (
          <div className="brand-text">
            <strong>{APP_NAME}</strong>
            <span>RESUMETRAIL</span>
          </div>
        )}
      </div>

      <nav className="side-nav">
        <AntdMenu
          mode="inline"
          theme={uiStyle === "modern" ? "light" : "dark"}
          inlineCollapsed={rail}
          selectedKeys={selectedKeys}
          openKeys={rail ? undefined : openKeys}
          onOpenChange={(keys) => {
            const next = keys as string[];
            if (next.length > 0) {
              menuInteracted.current = true;
            } else if (!menuInteracted.current) {
              // 忽略挂载阶段内部触发的空数组，保留默认展开的两组菜单。
              return;
            }
            setOpenKeys(next);
          }}
          onClick={({ key }) => {
            if (key.startsWith("group:")) return;
            navigate(key);
            setDrawerOpen(false);
          }}
          items={menuItems}
        />
      </nav>

      <div className="side-foot">
        <Dropdown
          trigger={["click"]}
          placement="topLeft"
          menu={{
            items: [
              {
                key: "/account/profile",
                icon: <ProfileOutlined />,
                label: t("account.profileTab"),
              },
              {
                key: "/account/two-factor",
                icon: <SafetyCertificateOutlined />,
                label: t("account.twoFactorTab"),
              },
              {
                key: "/account/tokens",
                icon: <KeyOutlined />,
                label: t("account.tokensTab"),
              },
              {
                key: "search-user",
                icon: <SearchOutlined />,
                label: pt("查询他人"),
              },
              { type: "divider" },
              {
                key: "logout",
                icon: <LogoutOutlined />,
                label: t("nav.logout"),
                danger: true,
              },
            ],
            onClick: ({ key }) => {
              if (key === "logout") {
                void handleLogout();
                return;
              }
              if (key === "search-user") {
                setUserSearchOpen(true);
                return;
              }
              navigate(key);
              setDrawerOpen(false);
            },
          }}
        >
          <button type="button" className="side-user" title={t("account.title")}>
            <div className="avatar">
              {user?.avatarUrl ? (
                <img src={user.avatarUrl} alt={user.displayName || user.username} />
              ) : (
                user?.displayName?.slice(0, 1) || "U"
              )}
            </div>
            {!rail && (
              <div className="side-user-text">
                <strong>{user?.displayName || user?.username}</strong>
                <span>
                  <i className="online-dot" />
                  {user?.tenantName}
                </span>
              </div>
            )}
          </button>
        </Dropdown>
        {!rail && (
          <div className="side-foot-actions">
            <NavLink to="/settings" className="ghost-icon" title={t("nav.settings")}>
              <SettingOutlined />
            </NavLink>
            <button
              type="button"
              className="ghost-icon"
              title={t("nav.logout")}
              onClick={() => void handleLogout()}
            >
              <LogoutOutlined />
            </button>
          </div>
        )}
      </div>
    </>
  );

  return (
    <div className={`app-shell ui-${uiStyle}${rail ? " is-collapsed" : ""}`}>
      {!isMobile && (
        <aside className="sidebar">
          {sidebarContent}
        </aside>
      )}

      <div className="app-stage">
        <header className="topbar">
          <div className="topbar-left">
            {isMobile && (
              <button
                type="button"
                className="ghost-icon"
                onClick={() => setDrawerOpen(true)}
                title={t("nav.all")}
              >
                <MenuOutlined />
              </button>
            )}
            {!isMobile && !isTablet && (
              <button
                type="button"
                className="topbar-collapse"
                onClick={() => dispatch(setSidebarCollapsed(!collapsed))}
                title={rail ? t("common.view") : t("common.close")}
              >
                {rail ? <MenuUnfoldOutlined /> : <MenuFoldOutlined />}
              </button>
            )}
            <Breadcrumb
              className="topbar-crumb"
              items={meta.trail.map((label, index) => ({
                title: (
                  <span
                    className={index === meta.trail.length - 1 ? "crumb-page" : "crumb-section"}
                  >
                    {label}
                  </span>
                ),
              }))}
            />
          </div>
          <div className="topbar-right">
            <span className="topbar-date">{dayjs().format("YYYY.MM.DD")}</span>
            <BrowserNotificationToggle />
            <button
              type="button"
              className="ghost-icon"
              onClick={() => dispatch(toggleTheme())}
              title={themeMode === "light" ? t("settings.dark") : t("settings.light")}
            >
              {themeMode === "light" ? <MoonOutlined /> : <SunOutlined />}
            </button>
          </div>
        </header>

        <div className="page-tabs">
          {tabs.length >= 2 && (
            <Tooltip title={t("tabs.closeAll")}>
              <a
                href="#close-all-tabs"
                className="page-tabs-close-all"
                aria-label={t("tabs.closeAll")}
                onClick={(event) => {
                  event.preventDefault();
                  handleCloseAllTabs();
                }}
              >
                <DeleteOutlined />
              </a>
            </Tooltip>
          )}
          <div className="page-tabs-scroll" role="tablist">
            {tabs.map((tab) => {
              const active = location.pathname === tab.path;
              const suffix = tab.path.startsWith("/applications/")
                || /^\/admin\/users\/\d+\/applications\/\d+$/.test(tab.path)
                ? ` #${tab.path.split("/").pop()}`
                : "";
              return (
                <button
                  key={tab.path}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  className={`page-tab${active ? " is-active" : ""}`}
                  onClick={() => navigate(tab.path)}
                >
                  <span className="page-tab-dot" />
                  <span>{t(tab.labelKey)}{suffix}</span>
                  {tab.closable && (
                    <span
                      className="page-tab-close"
                      role="button"
                      tabIndex={0}
                      onClick={(event) => handleCloseTab(event, tab.path)}
                      onKeyDown={(event) => {
                        if (event.key === "Enter") {
                          handleCloseTab(event as unknown as ReactMouseEvent, tab.path);
                        }
                      }}
                    >
                      <CloseOutlined />
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </div>

        <main className="page-scroll">
          <div className="page-view is-entering" ref={pageRef}>
            <div className="page-inner">
              <Outlet />
            </div>
          </div>
        </main>
      </div>

      {isPhone && (
        <nav className="mobile-bottom-nav">
          <NavLink to="/dashboard" className={({ isActive }) => (isActive ? "is-active" : "")}>
            <DashboardOutlined />
            <span>{t("nav.overview")}</span>
          </NavLink>
          <NavLink to="/all" end className={({ isActive }) => (isActive ? "is-active" : "")}>
            <InboxOutlined />
            <span>{t("nav.all")}</span>
          </NavLink>
          <NavLink to="/resumes" className={({ isActive }) => (isActive ? "is-active" : "")}>
            <FileTextOutlined />
            <span>{t("nav.resumes")}</span>
          </NavLink>
          <NavLink to="/statistics" className={({ isActive }) => (isActive ? "is-active" : "")}>
            <BarChartOutlined />
            <span>{t("nav.statistics")}</span>
          </NavLink>
          <NavLink to="/trash" className={({ isActive }) => (isActive ? "is-active" : "")}>
            <DeleteOutlined />
            <span>{t("nav.trash")}</span>
          </NavLink>
          <NavLink to="/settings" className={({ isActive }) => (isActive ? "is-active" : "")}>
            <SettingOutlined />
            <span>{t("nav.settings")}</span>
          </NavLink>
        </nav>
      )}

      <Drawer
        placement="left"
        width={252}
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        closable={false}
        className="mobile-drawer"
      >
        <div className="drawer-sidebar">
          {sidebarContent}
        </div>
      </Drawer>

      <UserSearchModal open={userSearchOpen} onClose={() => setUserSearchOpen(false)} />
    </div>
  );
}
