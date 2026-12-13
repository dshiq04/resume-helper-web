import type { ReactNode } from "react";
import { App as AntdApp, Button, Dropdown, type MenuProps } from "antd";
import { HomeOutlined, LogoutOutlined, UserOutlined } from "@ant-design/icons";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n";
import { APP_NAME } from "../utils/appInfo";
import { errorMessage } from "../utils/errors";

/**
 * 独立页面题头（注销页、公开分享页等不套控制台外壳的页面）。
 *
 * <p>左侧是品牌与页面标题，右侧是登录入口或用户头像菜单：
 * 已登录时点击头像可选择「回到主页」或「退出登录」；未登录时点击登录，
 * 登录成功后通过 next 参数回到当前页面。</p>
 */
export function StandaloneHeader({ title }: { title: string }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const { user, loading, logout } = useAuth();
  const navigate = useNavigate();

  const goLogin = () => {
    const next = `${window.location.pathname}${window.location.search}`;
    navigate(`/login?next=${encodeURIComponent(next)}`);
  };

  const handleLogout = async () => {
    try {
      await logout();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const userMenu: MenuProps = {
    items: [
      {
        key: "home",
        icon: <HomeOutlined />,
        label: t("standalone.home"),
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
      if (key === "home") {
        navigate("/dashboard");
        return;
      }
      if (key === "logout") {
        void handleLogout();
      }
    },
  };

  return (
    <header className="standalone-header">
      <div className="standalone-heading">
        <div className="login-brand standalone-brand">
          <img className="brand-logo is-large" src="/logo.svg" alt={APP_NAME} />
          <div>
            <strong>{APP_NAME}</strong>
            <span>RESUMETRAIL</span>
          </div>
        </div>
        <span className="standalone-divider" aria-hidden="true" />
        <h1 className="standalone-title">{title}</h1>
      </div>

      <div className="standalone-account">
        {loading ? null : user ? (
          <Dropdown trigger={["click"]} placement="bottomRight" menu={userMenu}>
            <button type="button" className="standalone-user">
              <span className="standalone-avatar">
                {user.avatarUrl ? (
                  <img src={user.avatarUrl} alt={user.displayName || user.username} />
                ) : (
                  user.displayName?.slice(0, 1) || user.username.slice(0, 1) || "U"
                )}
              </span>
              <span className="standalone-user-name">{user.displayName || user.username}</span>
            </button>
          </Dropdown>
        ) : (
          <Button type="primary" icon={<UserOutlined />} onClick={goLogin}>
            {t("auth.login")}
          </Button>
        )}
      </div>
    </header>
  );
}

/** 独立页面外壳：题头 + 页面内容。 */
export function StandaloneShell({
  title,
  children,
  className,
}: {
  title: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <div className={`standalone-shell${className ? ` ${className}` : ""}`}>
      <StandaloneHeader title={title} />
      {children}
    </div>
  );
}
