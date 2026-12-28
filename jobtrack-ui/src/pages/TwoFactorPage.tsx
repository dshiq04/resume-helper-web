import { useCallback, useEffect, useState } from "react";
import { App as AntdApp, Alert, Button, Input, Modal, Popconfirm, QRCode, Spin, Tag } from "antd";
import { CheckCircleOutlined, CopyOutlined, SafetyCertificateOutlined } from "@ant-design/icons";
import { accountApi } from "../api/account";
import type { TwoFactorSetup, TwoFactorStatus } from "../api/types";
import dayjs from "dayjs";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

type BusyAction = "setup" | "enable" | "test" | "disable" | null;

/**
 * 二次验证（2FA / TOTP）设置页：创建密钥 → 扫码绑定 → 用 6 位验证码测试/开启 → 关闭。
 * 二维码与验证码输入均使用 Ant Design 的 QRCode / Input.OTP 组件。
 */
export function TwoFactorPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [status, setStatus] = useState<TwoFactorStatus | null>(null);
  const [setup, setSetup] = useState<TwoFactorSetup | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<BusyAction>(null);
  const [enableCode, setEnableCode] = useState("");
  const [testCode, setTestCode] = useState("");
  const [disableCode, setDisableCode] = useState("");
  const [passwordOpen, setPasswordOpen] = useState(false);
  const [password, setPassword] = useState("");

  const load = useCallback(async () => {
    try {
      setStatus(await accountApi.twoFactorStatus());
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [message]);

  useEffect(() => {
    void load();
  }, [load]);

  const openPasswordVerify = () => {
    setPassword("");
    setPasswordOpen(true);
  };

  const closePasswordVerify = () => {
    if (busy === "setup") return;
    setPasswordOpen(false);
    setPassword("");
  };

  const startSetup = async () => {
    if (!password.trim()) {
      message.warning(t("account.twoFactorPasswordRequired"));
      return;
    }
    setBusy("setup");
    try {
      setSetup(await accountApi.setupTwoFactor(password));
      setEnableCode("");
      setPassword("");
      setPasswordOpen(false);
    } catch (error) {
      message.error(errorMessage(error));
      setPassword("");
    } finally {
      setBusy(null);
    }
  };

  const enable = async () => {
    if (enableCode.length !== 6) {
      message.warning(t("account.twoFactorCodeRequired"));
      return;
    }
    setBusy("enable");
    try {
      setStatus(await accountApi.enableTwoFactor(enableCode));
      setSetup(null);
      setEnableCode("");
      message.success(t("account.twoFactorEnabledToast"));
    } catch (error) {
      message.error(errorMessage(error));
      setEnableCode("");
    } finally {
      setBusy(null);
    }
  };

  const test = async (value: string = testCode) => {
    if (value.length !== 6) {
      message.warning(t("account.twoFactorCodeRequired"));
      return;
    }
    setBusy("test");
    try {
      await accountApi.testTwoFactor(value);
      message.success(t("account.twoFactorTestPassed"));
      setTestCode("");
    } catch (error) {
      message.error(errorMessage(error));
      setTestCode("");
    } finally {
      setBusy(null);
    }
  };

  const disable = async () => {
    if (disableCode.length !== 6) {
      message.warning(t("account.twoFactorCodeRequired"));
      return;
    }
    setBusy("disable");
    try {
      setStatus(await accountApi.disableTwoFactor(disableCode));
      setDisableCode("");
      message.success(t("account.twoFactorDisabledToast"));
    } catch (error) {
      message.error(errorMessage(error));
      setDisableCode("");
    } finally {
      setBusy(null);
    }
  };

  const copySecret = async () => {
    if (!setup) return;
    try {
      await navigator.clipboard.writeText(setup.secret);
      message.success(t("common.copied"));
    } catch {
      message.error(t("error.generic"));
    }
  };

  if (loading) {
    return (
      <div style={{ display: "grid", placeItems: "center", minHeight: 220 }}>
        <Spin />
      </div>
    );
  }

  return (
    <div className="account-layout">
      <section className="setting-card two-factor-card">
        <div className="setting-card-head">
          <h2>
            <SafetyCertificateOutlined /> {t("account.twoFactorTitle")}
          </h2>
          <Tag color={status?.enabled ? "green" : "default"}>
            {status?.enabled ? t("account.twoFactorOn") : t("account.twoFactorOff")}
          </Tag>
        </div>

        <p className="setting-hint two-factor-lead">{t("account.twoFactorLead")}</p>

        {status?.enabled ? (
          <>
            <Alert
              type="success"
              showIcon
              icon={<CheckCircleOutlined />}
              message={t("account.twoFactorEnabledHint")}
              description={
                status.enabledAt
                  ? t("account.twoFactorEnabledAt", {
                    time: dayjs(status.enabledAt).format("YYYY-MM-DD HH:mm"),
                  })
                  : undefined
              }
            />

            <div className="account-divider" />

            <div className="form-section-label">{t("account.twoFactorTestTitle")}</div>
            <p className="setting-hint">{t("account.twoFactorTestHint")}</p>
            <div className="two-factor-code-row">
              <Input.OTP
                length={6}
                value={testCode}
                onChange={(value) => setTestCode(value.replace(/\D/g, ""))}
                inputMode="numeric"
              />
              <Button loading={busy === "test"} onClick={() => void test()}>
                {t("account.twoFactorTestButton")}
              </Button>
            </div>

            <div className="account-divider" />

            <div className="form-section-label danger">{t("account.twoFactorDisableTitle")}</div>
            <p className="setting-hint">{t("account.twoFactorDisableHint")}</p>
            <div className="two-factor-code-row">
              <Input.OTP
                length={6}
                value={disableCode}
                onChange={(value) => setDisableCode(value.replace(/\D/g, ""))}
                inputMode="numeric"
              />
              <Popconfirm
                title={t("account.twoFactorDisableConfirm")}
                okText={t("common.confirm")}
                cancelText={t("common.cancel")}
                onConfirm={() => void disable()}
              >
                <Button danger loading={busy === "disable"}>
                  {t("account.twoFactorDisableButton")}
                </Button>
              </Popconfirm>
            </div>
          </>
        ) : setup ? (
          <>
            <div className="form-section-label">{t("account.twoFactorScanTitle")}</div>
            <div className="two-factor-setup">
              <div className="two-factor-qr">
                <QRCode value={setup.otpauthUrl} size={196} bordered />
              </div>
              <div className="two-factor-steps">
                <p>{t("account.twoFactorStepScan")}</p>
                <p>{t("account.twoFactorStepManual")}</p>
                <div className="two-factor-secret">
                  <code>{setup.secret}</code>
                  <Button
                    size="small"
                    icon={<CopyOutlined />}
                    onClick={() => void copySecret()}
                  >
                    {t("common.copy")}
                  </Button>
                </div>
                <p className="setting-hint">{t("account.twoFactorStepCode")}</p>
                <div className="two-factor-code-row">
                  <Input.OTP
                    length={6}
                    value={enableCode}
                    onChange={(value) => setEnableCode(value.replace(/\D/g, ""))}
                    inputMode="numeric"
                  />
                  <Button loading={busy === "test"} onClick={() => void test(enableCode)}>
                    {t("account.twoFactorTestButton")}
                  </Button>
                  <Button
                    type="primary"
                    loading={busy === "enable"}
                    onClick={() => void enable()}
                  >
                    {t("account.twoFactorEnableButton")}
                  </Button>
                </div>
              </div>
            </div>
          </>
        ) : (
          <>
            <Alert
              type="info"
              showIcon
              message={t("account.twoFactorIntroTitle")}
              description={t("account.twoFactorIntro")}
            />
            <div className="two-factor-actions">
              <Button
                type="primary"
                size="large"
                onClick={openPasswordVerify}
              >
                {t("account.twoFactorSetupButton")}
              </Button>
            </div>
          </>
        )}
      </section>

      <Modal
        open={passwordOpen}
        title={t("account.twoFactorVerifyTitle")}
        okText={t("account.twoFactorVerifyButton")}
        cancelText={t("common.cancel")}
        confirmLoading={busy === "setup"}
        onOk={() => void startSetup()}
        onCancel={closePasswordVerify}
        width={420}
        destroyOnHidden
      >
        <p className="setting-hint">{t("account.twoFactorVerifyHint")}</p>
        <div className="two-factor-password-field">
          <label htmlFor="two-factor-password">{t("account.twoFactorPasswordLabel")}</label>
          <Input.Password
            id="two-factor-password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            placeholder={t("account.twoFactorPasswordPlaceholder")}
            autoComplete="current-password"
            autoFocus
            onPressEnter={() => {
              if (busy !== "setup") void startSetup();
            }}
          />
        </div>
      </Modal>
    </div>
  );
}
