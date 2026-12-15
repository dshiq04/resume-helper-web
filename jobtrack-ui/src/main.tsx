import React from "react";
import ReactDOM from "react-dom/client";
import { App as AntdApp, ConfigProvider } from "antd";
import { Provider } from "react-redux";
import { BrowserRouter } from "react-router-dom";
import App from "./App";
import { AuthProvider } from "./context/AuthContext";
import { ErrorBoundary } from "./components/ErrorBoundary";
import { I18nProvider, useI18n } from "./i18n";
import { store } from "./store";
import { useAppSelector } from "./store/hooks";
import { createTheme } from "./theme";
import "./styles/index.scss";

/**
 * 全局注册 Ant Design 的国际化与主题。
 * 放在应用最外层，确保登录页、弹窗、日期组件等也跟随设置中的语言切换。
 */
function AntdProviders({ children }: { children: React.ReactNode }) {
  const { antdLocale } = useI18n();
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const uiStyle = useAppSelector((state) => state.ui.uiStyle);
  const theme = React.useMemo(() => createTheme(themeMode, uiStyle), [themeMode, uiStyle]);

  React.useEffect(() => {
    document.documentElement.dataset.ui = uiStyle;
    document.documentElement.dataset.theme = themeMode;
  }, [themeMode, uiStyle]);

  return (
    <ConfigProvider theme={theme} locale={antdLocale}>
      <AntdApp>{children}</AntdApp>
    </ConfigProvider>
  );
}

// 发版后旧页面懒加载新 chunk 失败时，自动刷新一次获取最新 index.html（防止刷新循环）。
window.addEventListener("vite:preloadError", (event) => {
  const key = "jobtrack.chunkReload";
  const lastReload = Number(sessionStorage.getItem(key) ?? "0");
  if (Date.now() - lastReload < 10_000) {
    return;
  }
  event.preventDefault();
  sessionStorage.setItem(key, String(Date.now()));
  window.location.reload();
});

ReactDOM.createRoot(document.getElementById("root") as HTMLElement).render(
  <React.StrictMode>
    <Provider store={store}>
      <BrowserRouter>
        <I18nProvider>
          <AntdProviders>
            <ErrorBoundary>
              <AuthProvider>
                <App />
              </AuthProvider>
            </ErrorBoundary>
          </AntdProviders>
        </I18nProvider>
      </BrowserRouter>
    </Provider>
  </React.StrictMode>,
);

// PWA：生产构建注册 Service Worker，开发环境保持热更新行为不变。
if (import.meta.env.PROD && "serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    void navigator.serviceWorker.register("/sw.js").catch(() => undefined);
  });
}
