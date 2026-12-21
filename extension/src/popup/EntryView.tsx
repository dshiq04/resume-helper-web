import { useEffect } from "react";
import { Alert, Avatar, Button, Input, Tag } from "antd";
import {
  BankOutlined,
  CheckOutlined,
  ClearOutlined,
  LinkOutlined,
} from "@ant-design/icons";
import { useI18n } from "../i18n";
import { resolveAssetUrl, scopeLabel } from "../shared/utils";
import type { Category } from "../shared/types";
import { usePopupContext } from "./context";

const CATEGORY_KEYS: Record<Category, string> = {
  spring: "popup.categorySpring",
  autumn: "popup.categoryAutumn",
  internship: "popup.categoryInternship",
  social: "popup.categorySocial",
};

export function EntryView() {
  const { t } = useI18n();
  const popup = usePopupContext();
  const info = popup.info || {};
  const scope = info.scope || "";
  const readOnly = scope === "read";
  const accountName = info.displayName
    ? `${info.displayName} · @${info.username || ""}`
    : info.username || t("popup.connected");
  const avatarSrc = resolveAssetUrl(popup.serverUrl, info.avatarUrl);
  const avatarInitial = (info.displayName || info.username || "?").trim().charAt(0).toUpperCase() || "?";

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const target = info.scope === "read" ? popup.linkInputRef.current : popup.companyInputRef.current;
      target?.focus();
    }, 30);
    return () => window.clearTimeout(timer);
    // 仅在进入录入视图时聚焦一次。
  }, []);

  const categories: Category[] = ["spring", "autumn", "internship", "social"];

  return (
    <section className="view entry-view">
      <div className="account-line">
        <Avatar className="account-avatar" size={24} src={avatarSrc || undefined}>
          {avatarInitial}
        </Avatar>
        <span className="account-name" title={accountName}>{accountName}</span>
        {scope ? <Tag className="scope-pill">{scopeLabel(scope, t)}</Tag> : null}
        <Button type="link" size="small" className="link-button" onClick={popup.openConnect}>
          {t("popup.accountSettings")}
        </Button>
      </div>
      {readOnly ? (
        <Alert className="read-only-note" type="warning" showIcon message={t("popup.readOnlyNote")} />
      ) : null}

      <form
        className="quick-form"
        onSubmit={(event) => {
          event.preventDefault();
          void popup.handleSubmit();
        }}
      >
        <Input
          ref={popup.companyInputRef}
          className="field-input"
          prefix={<BankOutlined className="field-icon" />}
          placeholder={t("popup.companyPlaceholder")}
          value={popup.company}
          autoComplete="off"
          onChange={(event) => popup.updateCompany(event.target.value)}
        />

        <Input
          ref={popup.linkInputRef}
          className="field-input"
          prefix={<LinkOutlined className="field-icon" />}
          placeholder={t("popup.linkPlaceholder")}
          value={popup.link}
          onChange={(event) => popup.updateLink(event.target.value)}
        />

        <div className="quick-foot">
          <div className="category-pills">
            {categories.map((value) => (
              <button
                key={value}
                type="button"
                className={popup.category === value ? "is-active" : ""}
                onClick={() => popup.selectCategory(value)}
              >
                {t(CATEGORY_KEYS[value])}
              </button>
            ))}
          </div>
          <div className="quick-actions">
            <Button className="ghost" icon={<ClearOutlined />} onClick={popup.handleClear}>
              {t("popup.clear")}
            </Button>
            <Button
              className="primary"
              type="primary"
              htmlType="submit"
              icon={<CheckOutlined />}
              loading={popup.busy === "submit"}
              disabled={readOnly}
            >
              {t("popup.submit")}
            </Button>
          </div>
        </div>
      </form>

      <p className="foot-note">{t("popup.footEntry")}</p>
    </section>
  );
}
