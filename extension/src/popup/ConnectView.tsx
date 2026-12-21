import { useEffect, useRef } from "react";
import { Alert, Button, Input, type InputRef } from "antd";
import { useI18n } from "../i18n";
import { usePopupContext } from "./context";

export function ConnectView() {
  const { t } = useI18n();
  const popup = usePopupContext();
  const accessCodeRef = useRef<InputRef>(null);

  useEffect(() => {
    accessCodeRef.current?.focus();
  }, []);

  return (
    <section className="view connect-view">
      <p className="lead">{t("popup.connectLead")}</p>
      <form
        className="form"
        onSubmit={(event) => {
          event.preventDefault();
          void popup.handleConnect();
        }}
      >
        <label>
          <span>{t("popup.currentEnv")}</span>
          <Input
            className="current-env-input"
            readOnly
            value={popup.activeEnvName}
            placeholder={t("popup.currentEnvPlaceholder")}
          />
        </label>
        <Button
          className="primary block sso-button"
          type="primary"
          block
          loading={popup.busy === "sso"}
          onClick={() => void popup.handleSsoLogin()}
        >
          <span className="sso-badge">OAUTH2.1</span>
          <span>{t("popup.ssoLogin")}</span>
        </Button>
        <div className="auth-divider">
          <span>{t("popup.ssoOrCode")}</span>
        </div>
        <label>
          <span>{t("common.accessCode")}</span>
          <Input
            ref={accessCodeRef}
            value={popup.accessCode}
            placeholder="rt_..."
            autoComplete="off"
            onChange={(event) => popup.setAccessCode(event.target.value)}
          />
        </label>
        <Button
          className="primary block"
          type="primary"
          htmlType="submit"
          block
          loading={popup.busy === "connect"}
        >
          {t("common.saveAndVerify")}
        </Button>
      </form>
      {popup.connectError ? (
        <Alert className="error" type="error" showIcon message={popup.connectError} />
      ) : null}
      <p className="foot-note">{t("popup.footNote")}</p>
    </section>
  );
}
