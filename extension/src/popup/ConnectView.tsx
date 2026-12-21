import { useEffect, useRef, useState } from "react";
import { Alert, Button, Input, Segmented, type InputRef } from "antd";
import { useI18n } from "../i18n";
import { usePopupContext } from "./context";

type AuthMode = "sso" | "code";

export function ConnectView() {
  const { t } = useI18n();
  const popup = usePopupContext();
  const [mode, setMode] = useState<AuthMode>(() => (popup.accessCode ? "code" : "sso"));
  const accessCodeRef = useRef<InputRef>(null);

  useEffect(() => {
    if (mode === "code") {
      accessCodeRef.current?.focus();
    }
  }, [mode]);

  return (
    <section className="view connect-view">
      <p className="lead">{t("popup.connectLead")}</p>
      <label className="connect-env-field">
        <span>{t("popup.currentEnv")}</span>
        <Input
          className="current-env-input"
          readOnly
          value={popup.activeEnvName}
          placeholder={t("popup.currentEnvPlaceholder")}
        />
      </label>

      <Segmented
        className="auth-segmented"
        block
        value={mode}
        onChange={(value) => setMode(value as AuthMode)}
        options={[
          { label: t("popup.ssoLogin"), value: "sso" },
          { label: t("common.accessCode"), value: "code" },
        ]}
      />

      {mode === "sso" ? (
        <div className="sso-panel">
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
        </div>
      ) : (
        <form
          className="form auth-code-form"
          onSubmit={(event) => {
            event.preventDefault();
            void popup.handleConnect();
          }}
        >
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
      )}

      {popup.connectError ? (
        <Alert className="error" type="error" showIcon message={popup.connectError} />
      ) : null}
      <p className="foot-note">{t("popup.footNote")}</p>
    </section>
  );
}
