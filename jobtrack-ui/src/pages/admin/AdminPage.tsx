import { Result } from "antd";
import { Outlet } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { useI18n } from "../../i18n";
import { isAdminUser } from "../../utils/permissions";

/**
 * 管理员控制台外壳：三个子功能由侧边栏菜单切换，页面顶部不显示重复标题。
 */
export function AdminPage() {
  const { t } = useI18n();
  const { user } = useAuth();

  if (!isAdminUser(user)) {
    return <Result status="403" title={t("admin.forbidden")} />;
  }

  return <Outlet />;
}
