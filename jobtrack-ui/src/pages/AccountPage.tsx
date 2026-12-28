import { Tabs } from "antd";
import { Outlet, useLocation, useNavigate } from "react-router-dom";
import { PageHeader } from "../components/PageHeader";
import { useI18n } from "../i18n";
import { useProfileText } from "../features/profile/useProfileText";

/**
 * 账户设置的二级路由外壳：顶部菜单，内容区域由子路由渲染。
 */
export function AccountPage() {
  const { t } = useI18n();
  const pt = useProfileText();
  const navigate = useNavigate();
  const location = useLocation();
  const path = location.pathname;
  const activeKey = path.includes("/account/cancel")
    ? "cancel"
    : path.endsWith("/two-factor")
      ? "two-factor"
      : path.endsWith("/tokens")
        ? "tokens"
        : path.endsWith("/sso")
          ? "sso"
          : path.endsWith("/resume")
            ? "resume"
            : "profile";

  return (
    <>
      <PageHeader
        eyebrow={t("nav.account")}
        title={t("account.title")}
        subtitle={t("account.subtitle")}
      />
      <Tabs
        className="account-tabs"
        activeKey={activeKey}
        onChange={(key) => navigate(`/account/${key}`)}
        items={[
          { key: "profile", label: t("account.profileTab") },
          { key: "resume", label: pt("个人简历") },
          { key: "two-factor", label: t("account.twoFactorTab") },
          { key: "tokens", label: t("account.tokensTab") },
          { key: "sso", label: t("account.ssoTab") },
          { key: "cancel", label: t("account.cancelTab") },
        ]}
      />
      <Outlet />
    </>
  );
}
