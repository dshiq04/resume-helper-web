import { useCallback, useEffect, useRef, useState } from "react";
import { App as AntdApp, Button, Checkbox, Form, Input, Segmented, Select } from "antd";
import {
  ArrowRightOutlined,
  MoonOutlined,
  ReloadOutlined,
  SunOutlined,
} from "@ant-design/icons";
import { authApi } from "../api/auth";
import { configApi } from "../api/config";
import { maintenanceApi } from "../api/maintenance";
import type { CaptchaResponse, MaintenancePublicStatus, PublicConfig } from "../api/types";
import { MaintenanceNoticeModal } from "../components/MaintenanceNoticeModal";
import { UserAgreementModal } from "../components/UserAgreementModal";
import { useAuth } from "../context/AuthContext";
import { LANGUAGES, useI18n } from "../i18n";
import { useAppDispatch, useAppSelector } from "../store/hooks";
import { toggleTheme } from "../store/slices/uiSlice";
import { APP_NAME, appVersionLabel } from "../utils/appInfo";
import { COUNTRY_CODES, joinPhone } from "../utils/countryCodes";
import { getTimeZone } from "../utils/clientInfo";
import { errorMessage } from "../utils/errors";
import { EMAIL_PATTERN, FULL_PHONE_PATTERN, LOCAL_PHONE_PATTERN } from "../utils/validation";

type Mode = "login" | "register" | "forgot";

/** 维护中登录接口返回 503；错误对象可能是 ApiError 或 Redux 序列化后的普通对象。 */
function isMaintenanceUnavailable(error: unknown) {
  if (!error || typeof error !== "object") {
    return false;
  }
  return (error as { status?: unknown }).status === 503;
}

/** 验证码过期：后端返回稳定错误码，旧版本或代理丢失 errorCode 时回退到文案匹配。 */
function isCaptchaExpiredError(error: unknown) {
  if (!error || typeof error !== "object") {
    return false;
  }
  const value = error as { code?: unknown; message?: unknown };
  if (value.code === "captcha_expired") {
    return true;
  }
  return typeof value.message === "string"
    && /验证码已过期|captcha\s*(code\s*)?(is\s*)?expired/i.test(value.message);
}

interface AuthValues {
  username: string;
  password: string;
  confirmPassword?: string;
  displayName?: string;
  tenantName?: string;
  captchaCode?: string;
  contactType?: "phone" | "email";
  countryCode?: string;
  phone?: string;
  email?: string;
  agreement?: boolean;
}

interface ForgotValues {
  username: string;
  contactType: "phone" | "email";
  countryCode: string;
  phone: string;
  email: string;
  newPassword: string;
  confirmPassword: string;
}

export function LoginPage() {
  const { t, lang, setLang } = useI18n();
  const { message } = AntdApp.useApp();
  const { login, register, loginTotp } = useAuth();
  const dispatch = useAppDispatch();
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const [mode, setMode] = useState<Mode>("login");
  const [config, setConfig] = useState<PublicConfig | null>(null);
  const [captcha, setCaptcha] = useState<CaptchaResponse | null>(null);
  const [captchaIssuedAt, setCaptchaIssuedAt] = useState(0);
  const [captchaExpired, setCaptchaExpired] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [agreementOpen, setAgreementOpen] = useState(false);
  const [agreementAccepted, setAgreementAccepted] = useState(false);
  const [forgotStep, setForgotStep] = useState<1 | 2>(1);
  const [forgotSubmitting, setForgotSubmitting] = useState(false);
  const [forgotContact, setForgotContact] = useState("");
  const [forgotContactType, setForgotContactType] = useState<"phone" | "email">("phone");
  const [forgotUsername, setForgotUsername] = useState("");
  const [mfaTicket, setMfaTicket] = useState("");
  const [mfaCode, setMfaCode] = useState("");
  const [mfaSubmitting, setMfaSubmitting] = useState(false);
  const mfaAutoSubmitRef = useRef("");
  const mfaSubmitRef = useRef<(code?: string) => Promise<void>>(async () => {});
  const [maintenanceNoticeOpen, setMaintenanceNoticeOpen] = useState(false);
  const [maintenanceInfo, setMaintenanceInfo] = useState<MaintenancePublicStatus | null>(null);
  const [forgotForm] = Form.useForm<ForgotValues>();
  const forgotContactTypeWatch =
    Form.useWatch("contactType", mode === "forgot" ? forgotForm : undefined) ?? "phone";
  const [form] = Form.useForm<AuthValues>();
  const contactType = Form.useWatch("contactType", form) ?? "phone";

  const loadCaptcha = useCallback(async () => {
    try {
      const next = await authApi.captcha();
      setCaptcha(next);
      setCaptchaIssuedAt(Date.now());
      setCaptchaExpired(false);
    } catch {
      setCaptcha(null);
      setCaptchaIssuedAt(0);
    }
  }, []);

  const loadConfig = useCallback(async () => {
    try {
      const value = await configApi.get();
      setConfig(value);
      return value;
    } catch {
      setConfig(null);
      return null;
    }
  }, []);

  useEffect(() => {
    void loadConfig();
  }, [loadConfig]);

  const showMaintenanceNotice = useCallback(async () => {
    try {
      const info = await maintenanceApi.status();
      if (info.active) {
        setMaintenanceInfo(info);
        setMaintenanceNoticeOpen(true);
        return true;
      }
      setMaintenanceNoticeOpen(false);
    } catch {
      // 维护公告接口失败时回退为普通错误提示。
    }
    return false;
  }, []);

  useEffect(() => {
    // 登录页打开时如果正在维护，直接弹出维护公告。
    void showMaintenanceNotice();
  }, [showMaintenanceNotice]);

  useEffect(() => {
    if (config?.captchaEnabled) {
      void loadCaptcha();
    } else {
      setCaptcha(null);
      setCaptchaIssuedAt(0);
      setCaptchaExpired(false);
    }
  }, [config?.captchaEnabled, loadCaptcha]);

  // 按服务端返回的有效期倒计时，过期后在验证码下方提示点击刷新。
  useEffect(() => {
    if (!captcha || !captchaIssuedAt) {
      setCaptchaExpired(false);
      return;
    }
    const ttl = Math.max(1, captcha.expiresIn) * 1000;
    const remaining = Math.max(0, captchaIssuedAt + ttl - Date.now());
    const timer = window.setTimeout(() => setCaptchaExpired(true), remaining);
    return () => window.clearTimeout(timer);
  }, [captcha, captchaIssuedAt]);

  useEffect(() => {
    form.resetFields();
    setAgreementAccepted(false);
  }, [form, mode]);

  const forgotContactValue = (values: ForgotValues) => {
    const isPhone = values.contactType !== "email";
    return isPhone ? joinPhone(values.countryCode ?? "+86", values.phone ?? "") : values.email?.trim() ?? "";
  };

  /** 忘记密码：先验证用户名与手机号/邮箱，验证通过后允许修改密码。 */
  const handleForgot = async (values: ForgotValues) => {
    if (forgotStep === 1) {
      const isPhone = values.contactType !== "email";
      const contact = forgotContactValue(values);
      if (isPhone && !FULL_PHONE_PATTERN.test(contact)) {
        message.error(t("settings.phoneInvalid"));
        return;
      }
      if (!isPhone && !EMAIL_PATTERN.test(contact)) {
        message.error(t("settings.emailInvalid"));
        return;
      }
      setForgotSubmitting(true);
      try {
        await authApi.forgotPasswordVerify({
          username: values.username.trim(),
          contactType: isPhone ? "phone" : "email",
          contact,
        });
        // 记住第一步已验证通过的联系方式，第二步提交时直接复用；
        // 第二步表单只有新密码字段，不能再从表单里重新解析联系方式。
        setForgotContact(contact);
        setForgotContactType(isPhone ? "phone" : "email");
        setForgotUsername(values.username.trim());
        setForgotStep(2);
        message.success(t("auth.forgotVerified"));
      } catch (error) {
        message.error(errorMessage(error));
      } finally {
        setForgotSubmitting(false);
      }
      return;
    }
    // 第二步：设置新密码。联系方式使用第一步验证通过时保存的值。
    if (values.newPassword !== values.confirmPassword) {
      message.error(t("settings.passwordMismatch"));
      return;
    }
    setForgotSubmitting(true);
    try {
      await authApi.forgotPasswordReset({
        username: forgotUsername,
        contactType: forgotContactType,
        contact: forgotContact,
        newPassword: values.newPassword,
        confirmPassword: values.confirmPassword ?? "",
      });
      message.success(t("auth.forgotResetDone"));
      // 服务端已注销该用户全部旧令牌，这里回到登录页让用户用新密码登录。
      setForgotStep(1);
      setMode("login");
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setForgotSubmitting(false);
    }
  };

  const handleSubmit = async (values: AuthValues) => {
    // 首次进入页面时配置可能还没返回，先等待，避免漏掉验证码字段导致登录失败。
    let currentConfig = config;
    if (!currentConfig) {
      currentConfig = await loadConfig();
    }
    if (!currentConfig) {
      message.error(t("error.network"));
      return;
    }
    if (currentConfig.captchaEnabled && !captcha) {
      message.warning(t("auth.captchaRefresh"));
      void loadCaptcha();
      return;
    }
    if (currentConfig.captchaEnabled
        && (captchaExpired || Date.now() >= captchaIssuedAt + (captcha?.expiresIn ?? 0) * 1000)) {
      setCaptchaExpired(true);
      message.warning(t("auth.captchaExpired"));
      return;
    }
    if (currentConfig.captchaEnabled && !values.captchaCode) {
      message.warning(t("auth.captchaPlaceholder"));
      return;
    }
    const registerContactType = values.contactType === "email" ? "email" : "phone";
    if (mode === "register") {
      if (values.password !== values.confirmPassword) {
        message.error(t("settings.passwordMismatch"));
        return;
      }
      if (registerContactType === "phone") {
        if (!values.phone?.trim()) {
          message.warning(t("settings.phoneRequired"));
          return;
        }
        if (!FULL_PHONE_PATTERN.test(joinPhone(values.countryCode ?? "+86", values.phone))) {
          message.error(t("settings.phoneInvalid"));
          return;
        }
      } else {
        const email = values.email?.trim() ?? "";
        if (!email) {
          message.warning(t("settings.emailRequired"));
          return;
        }
        if (!EMAIL_PATTERN.test(email)) {
          message.error(t("settings.emailInvalid"));
          return;
        }
      }
    }
    if (!agreementAccepted) {
      message.warning(t("auth.agreementRequired"));
      return;
    }
    setSubmitting(true);
    try {
      if (mode === "login") {
        const result = await login({
          username: values.username,
          password: values.password,
          captchaId: captcha?.captchaId,
          captchaCode: values.captchaCode,
        });
        // 账号开启 2FA：密码已通过，但此时还没有登录态，进入动态验证码步骤。
        if ("mfaRequired" in result && result.mfaRequired) {
          setMfaTicket(result.ticket);
          setMfaCode("");
          form.setFieldValue("captchaCode", "");
        }
      } else {
        await register({
          username: values.username,
          password: values.password,
          confirmPassword: values.confirmPassword,
          displayName: values.displayName,
          tenantName: values.tenantName,
          contactType: registerContactType,
          countryCode: registerContactType === "phone" ? values.countryCode : undefined,
          phone: registerContactType === "phone" ? values.phone?.trim() : undefined,
          email: registerContactType === "email" ? values.email?.trim() : undefined,
          agreementAccepted: true,
          agreementLanguage: lang,
          agreementTimezone: getTimeZone(),
          captchaId: captcha?.captchaId,
          captchaCode: values.captchaCode,
        });
      }
    } catch (error) {
      // 维护中：登录接口返回 503，改为弹出维护公告，避免只显示一条 toast。
      if (isMaintenanceUnavailable(error) && await showMaintenanceNotice()) {
        form.setFieldValue("captchaCode", "");
        if (currentConfig.captchaEnabled) {
          void loadCaptcha();
        }
        return;
      }
      // 验证码已过期：保留当前图片并提示点击刷新，由用户主动换一张。
      if (currentConfig.captchaEnabled && isCaptchaExpiredError(error)) {
        setCaptchaExpired(true);
        form.setFieldValue("captchaCode", "");
        message.warning(t("auth.captchaExpired"));
        return;
      }
      // 登录失败统一提示，避免显示通用错误或暴露账号是否存在。
      message.error(errorMessage(error));
      form.setFieldValue("captchaCode", "");
      if (currentConfig.captchaEnabled) {
        void loadCaptcha();
      }
    } finally {
      setSubmitting(false);
    }
  };

  /** 登录第二步：提交 6 位 TOTP 验证码，成功后才真正建立会话。 */
  const handleMfaSubmit = async (rawCode?: string) => {
    if (mfaSubmitting) {
      return;
    }
    const code = (rawCode ?? mfaCode).replace(/\D/g, "");
    if (code.length !== 6) {
      message.warning(t("auth.mfaCodeRequired"));
      return;
    }
    // 验证码只提交一次：提交瞬间立即从界面状态中销毁，避免残留在输入框或内存。
    setMfaCode("");
    setMfaSubmitting(true);
    try {
      await loginTotp(mfaTicket, code);
    } catch (error) {
      if (isMaintenanceUnavailable(error) && await showMaintenanceNotice()) {
        return;
      }
      message.error(errorMessage(error));
      const errorCode = (error as { code?: string } | null)?.code;
      // 票据过期、已使用或错误次数过多时，必须回到第一步重新输入密码。
      if (
        errorCode === "mfa_ticket_expired"
        || errorCode === "mfa_ticket_used"
        || errorCode === "mfa_ticket_invalid"
        || errorCode === "mfa_too_many_attempts"
      ) {
        setMfaTicket("");
        form.resetFields();
        if (config?.captchaEnabled) {
          void loadCaptcha();
        }
      }
    } finally {
      setMfaSubmitting(false);
    }
  };

  // 6 位动态验证码输入完成后自动提交后端校验，无需再点按钮。
  mfaSubmitRef.current = handleMfaSubmit;
  useEffect(() => {
    if (!mfaTicket) {
      mfaAutoSubmitRef.current = "";
      return;
    }
    const code = mfaCode.replace(/\D/g, "");
    if (code.length !== 6) {
      mfaAutoSubmitRef.current = "";
      return;
    }
    if (mfaSubmitting || mfaAutoSubmitRef.current === code) {
      return;
    }
    mfaAutoSubmitRef.current = code;
    void mfaSubmitRef.current(code);
  }, [mfaCode, mfaSubmitting, mfaTicket]);

  const backToPassword = () => {
    setMfaTicket("");
    setMfaCode("");
    mfaAutoSubmitRef.current = "";
    form.resetFields();
    if (config?.captchaEnabled) {
      void loadCaptcha();
    }
  };

  return (
    <div className="login-page">
      <section className="login-editorial">
        <div className="login-brand">
          <img className="brand-logo is-large" src="/logo.svg" alt={APP_NAME} />
          <div>
            <strong>{APP_NAME}</strong>
            <span>RESUMETRAIL</span>
          </div>
        </div>
        <div className="editorial-body">
          <span className="eyebrow">{t("login.eyebrow")}</span>
          <h1>{t("app.tagline")}</h1>
          <p>{t("app.desc")}</p>
          <ul className="editorial-list">
            <li>{t("login.point1")}</li>
            <li>{t("login.point2")}</li>
            <li>{t("login.point3")}</li>
            <li>{t("login.point4")}</li>
          </ul>
        </div>
        <div className="editorial-foot">
          <span>{t("login.selfHosted")}</span>
          <span>{appVersionLabel()}</span>
        </div>
      </section>

      <section className="login-panel">
        <div className="login-toolbar">
          <Select
            size="small"
            className="lang-select"
            value={lang}
            onChange={(value) => setLang(value)}
            options={LANGUAGES}
          />
          <button
            type="button"
            className="ghost-icon"
            onClick={() => dispatch(toggleTheme())}
            title={themeMode === "light" ? t("settings.dark") : t("settings.light")}
          >
            {themeMode === "light" ? <MoonOutlined /> : <SunOutlined />}
          </button>
        </div>

        <div className="login-form-wrap">
          {/* 忘记密码有自己的标题，这里隐藏共享标题，避免同时出现两个 heading。 */}
          {mode !== "forgot" && !mfaTicket && (
            <div className="login-heading">
              <span className="eyebrow">
                {mode === "login" ? t("auth.signInEyebrow") : t("auth.createAccountEyebrow")}
              </span>
              <h2>{mode === "login" ? t("auth.loginTitle") : t("auth.registerTitle")}</h2>
              {mode === "login" && <p>{t("auth.loginSubtitle")}</p>}
            </div>
          )}

          {!mfaTicket && (
          <div className="auth-switch">
            <button
              type="button"
              className={mode === "login" ? "is-active" : ""}
              onClick={() => {
                setForgotStep(1);
                setMode("login");
              }}
            >
              {t("auth.login")}
            </button>
            <button
              type="button"
              className={mode === "register" ? "is-active" : ""}
              onClick={() => {
                setForgotStep(1);
                setMode("register");
              }}
            >
              {t("auth.register")}
            </button>
          </div>
          )}

          {mfaTicket ? (
            <div className="mfa-step">
              <div className="login-heading">
                <span className="eyebrow">{t("auth.mfaEyebrow")}</span>
                <h2>{t("auth.mfaTitle")}</h2>
                <p>{t("auth.mfaSubtitle")}</p>
              </div>
              <div className="mfa-otp-wrap">
                <Input.OTP
                  size="large"
                  length={6}
                  value={mfaCode}
                  onChange={(value) => setMfaCode(value.replace(/\D/g, ""))}
                  inputMode="numeric"
                  autoFocus
                />
              </div>
              <Button
                type="primary"
                size="large"
                block
                loading={mfaSubmitting}
                className="login-submit"
                onClick={() => void handleMfaSubmit()}
              >
                {t("auth.mfaSubmit")}
                <ArrowRightOutlined />
              </Button>
              <button type="button" className="forgot-back-link" onClick={backToPassword}>
                {t("auth.mfaBack")}
              </button>
            </div>
          ) : mode === "forgot" ? (
            <>
              <div className="login-heading">
                <span className="eyebrow">{t("auth.forgotEyebrow")}</span>
                <h2>{t("auth.forgotTitle")}</h2>
                <p>{t("auth.forgotSubtitle")}</p>
              </div>
              <Form
                form={forgotForm}
                layout="vertical"
                onFinish={handleForgot}
                onFinishFailed={() => message.warning(t("settings.fixErrors"))}
                requiredMark={false}
              >
                {forgotStep === 1 ? (
                  <>
                    <Form.Item
                      name="username"
                      label={t("auth.username")}
                      rules={[{ required: true, message: t("auth.username") }]}
                    >
                      <Input size="large" autoComplete="username" placeholder={t("auth.usernamePlaceholder")} />
                    </Form.Item>
                    <Form.Item
                      name="contactType"
                      label={t("settings.contactMethod")}
                      initialValue="phone"
                    >
                      <Segmented
                        options={[
                          { value: "phone", label: t("auth.phone") },
                          { value: "email", label: t("auth.email") },
                        ]}
                      />
                    </Form.Item>
                    {forgotContactTypeWatch === "phone" ? (
                      <div className="form-grid two">
                        <Form.Item
                          name="countryCode"
                          label={t("auth.countryCode")}
                          initialValue="+86"
                        >
                          <Select size="large" showSearch optionFilterProp="label" options={COUNTRY_CODES} />
                        </Form.Item>
                        <Form.Item
                          name="phone"
                          label={t("auth.phone")}
                          rules={[
                            { required: true, message: t("settings.phoneRequired") },
                            { pattern: LOCAL_PHONE_PATTERN, message: t("settings.phoneInvalid") },
                          ]}
                        >
                          <Input size="large" inputMode="tel" maxLength={15} placeholder="13800138000" />
                        </Form.Item>
                      </div>
                    ) : (
                      <Form.Item
                        name="email"
                        label={t("auth.email")}
                        rules={[
                          { required: true, message: t("settings.emailRequired") },
                          { type: "email", message: t("settings.emailInvalid") },
                        ]}
                      >
                        <Input size="large" autoComplete="email" maxLength={128} />
                      </Form.Item>
                    )}
                  </>
                ) : (
                  <>
                    {/* 新密码与确认密码上下排列 */}
                    <Form.Item
                      name="newPassword"
                      label={t("settings.newPassword")}
                      rules={[
                        { required: true, message: t("settings.newPasswordRequired") },
                        { min: 8, max: 64, message: t("settings.newPasswordInvalid") },
                      ]}
                    >
                      <Input.Password size="large" autoComplete="new-password" />
                    </Form.Item>
                    <Form.Item
                      name="confirmPassword"
                      label={t("settings.confirmPassword")}
                      dependencies={["newPassword"]}
                      rules={[
                        { required: true, message: t("settings.confirmPasswordRequired") },
                        ({ getFieldValue }) => ({
                          validator(_, value) {
                            if (!value || value === getFieldValue("newPassword")) {
                              return Promise.resolve();
                            }
                            return Promise.reject(new Error(t("settings.passwordMismatch")));
                          },
                        }),
                      ]}
                    >
                      <Input.Password size="large" autoComplete="new-password" />
                    </Form.Item>
                    <p className="forgot-hint">{t("auth.forgotResetHint")}</p>
                  </>
                )}
                <Button
                  type="primary"
                  htmlType="submit"
                  size="large"
                  block
                  loading={forgotSubmitting}
                  className="login-submit"
                >
                  {forgotStep === 1 ? t("auth.forgotVerify") : t("auth.forgotReset")}
                  <ArrowRightOutlined />
                </Button>
              </Form>
              <button
                type="button"
                className="forgot-back-link"
                onClick={() => {
                  setForgotStep(1);
                  setMode("login");
                }}
              >
                {t("auth.forgotBack")}
              </button>
            </>
          ) : (
          <Form form={form} layout="vertical" onFinish={handleSubmit}>
            <Form.Item
              name="username"
              label={t("auth.username")}
              rules={[
                { required: true, message: t("auth.username") },
                ...(mode === "register"
                  ? [{ pattern: /^[A-Za-z0-9_.-]{3,32}$/, message: t("account.usernameHint") }]
                  : []),
              ]}
            >
              <Input size="large" autoComplete="username" placeholder={t("auth.usernamePlaceholder")} />
            </Form.Item>
            <Form.Item
              name="password"
              label={t("auth.password")}
              rules={[
                { required: true, message: t("auth.password") },
                ...(mode === "register"
                  ? [{ min: 8, max: 64, message: t("settings.newPasswordInvalid") }]
                  : []),
              ]}
            >
              <Input.Password
                size="large"
                autoComplete={mode === "login" ? "current-password" : "new-password"}
                placeholder={t("auth.passwordPlaceholder")}
              />
            </Form.Item>
            {mode === "register" && (
              <Form.Item
                name="confirmPassword"
                label={t("settings.confirmPassword")}
                dependencies={["password"]}
                rules={[
                  { required: true, message: t("settings.confirmPasswordRequired") },
                  ({ getFieldValue }) => ({
                    validator(_, value) {
                      if (!value || value === getFieldValue("password")) {
                        return Promise.resolve();
                      }
                      return Promise.reject(new Error(t("settings.passwordMismatch")));
                    },
                  }),
                ]}
              >
                <Input.Password
                  size="large"
                  autoComplete="new-password"
                  placeholder={t("settings.confirmPassword")}
                />
              </Form.Item>
            )}

            {mode === "register" && (
              <>
                <Form.Item
                  name="contactType"
                  label={t("settings.contactMethod")}
                  initialValue="phone"
                  rules={[{ required: true, message: t("auth.contactRequired") }]}
                >
                  <Segmented
                    options={[
                      { value: "phone", label: t("auth.phone") },
                      { value: "email", label: t("auth.email") },
                    ]}
                  />
                </Form.Item>
                {contactType === "phone" ? (
                  <div className="form-grid two">
                    <Form.Item
                      name="countryCode"
                      label={t("auth.countryCode")}
                      initialValue="+86"
                    >
                      <Select
                        size="large"
                        showSearch
                        optionFilterProp="label"
                        options={COUNTRY_CODES}
                      />
                    </Form.Item>
                    <Form.Item
                      name="phone"
                      label={t("auth.phone")}
                      extra={t("auth.contactHint")}
                      rules={[
                        { required: true, message: t("settings.phoneRequired") },
                        { pattern: LOCAL_PHONE_PATTERN, message: t("settings.phoneInvalid") },
                      ]}
                    >
                      <Input
                        size="large"
                        inputMode="tel"
                        maxLength={15}
                        placeholder="13800138000"
                      />
                    </Form.Item>
                  </div>
                ) : (
                  <Form.Item
                    name="email"
                    label={t("auth.email")}
                    extra={t("auth.contactHint")}
                    rules={[
                      { required: true, message: t("settings.emailRequired") },
                      { type: "email", message: t("settings.emailInvalid") },
                    ]}
                  >
                    <Input
                      size="large"
                      autoComplete="email"
                      maxLength={128}
                      placeholder={t("auth.email")}
                    />
                  </Form.Item>
                )}
                <Form.Item
                  name="displayName"
                  label={t("auth.displayName")}
                  rules={[{ required: true, message: t("auth.displayName") }]}
                >
                  <Input size="large" maxLength={64} placeholder={t("auth.displayName")} />
                </Form.Item>
                <Form.Item
                  name="tenantName"
                  label={t("auth.workspace")}
                  rules={[{ required: true, message: t("auth.workspace") }]}
                >
                  <Input size="large" maxLength={64} placeholder={t("auth.workspace")} />
                </Form.Item>
              </>
            )}

            {config?.captchaEnabled && (
              <Form.Item label={t("auth.captcha")} required>
                {/* 验证码输入与图片同行：内层 noStyle 的 Form.Item 直接包住 Input，
                    否则 value/onChange 会注入到外层 div 上导致表单状态丢失。 */}
                <div className="captcha-row">
                  <Form.Item
                    name="captchaCode"
                    noStyle
                    rules={[{ required: true, message: t("auth.captchaPlaceholder") }]}
                  >
                    <Input size="large" placeholder={t("auth.captchaPlaceholder")} maxLength={8} />
                  </Form.Item>
                  <button
                    type="button"
                    className="captcha-image"
                    onClick={() => void loadCaptcha()}
                    title={t("auth.captchaRefresh")}
                  >
                    {captcha ? (
                      <img src={captcha.image} alt={t("auth.captcha")} />
                    ) : (
                      <ReloadOutlined />
                    )}
                  </button>
                </div>
                {captchaExpired && (
                  <div className="captcha-expired-hint">
                    <span>{t("auth.captchaExpired")}</span>
                    <button type="button" onClick={() => void loadCaptcha()}>
                      {t("common.refresh")}
                    </button>
                  </div>
                )}
              </Form.Item>
            )}

            <div className="agreement-row">
              <Checkbox
                checked={agreementAccepted}
                onChange={() => setAgreementOpen(true)}
              >
                <span className="agreement-required">*</span>
                {t("auth.agreementPrefix")}
                <button
                  type="button"
                  className="agreement-link"
                  onClick={(event) => {
                    event.preventDefault();
                    event.stopPropagation();
                    setAgreementOpen(true);
                  }}
                >
                  {t("auth.agreementLink")}
                </button>
              </Checkbox>
            </div>

            <Button
              type="primary"
              htmlType="submit"
              size="large"
              block
              loading={submitting}
              className="login-submit"
            >
              {mode === "login" ? t("auth.submitLogin") : t("auth.submitRegister")}
              <ArrowRightOutlined />
            </Button>
          </Form>
          )}

          {mode === "login" && !mfaTicket && (
            <button
              type="button"
              className="forgot-link"
              onClick={() => {
                forgotForm.resetFields();
                setForgotStep(1);
                setMode("forgot");
              }}
            >
              {t("auth.forgotLink")}
            </button>
          )}
        </div>
        <div className="login-panel-foot">
          <a href="/service-status" target="_blank" rel="noopener noreferrer">
            {t("serviceStatus.link")}
          </a>
        </div>
      </section>

      <MaintenanceNoticeModal
        open={maintenanceNoticeOpen}
        info={maintenanceInfo}
        onClose={() => setMaintenanceNoticeOpen(false)}
      />

      <UserAgreementModal
        open={agreementOpen}
        onClose={() => setAgreementOpen(false)}
        onAgree={() => setAgreementAccepted(true)}
      />
    </div>
  );
}
