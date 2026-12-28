import { Component, type ErrorInfo, type ReactNode } from "react";
import { Button, Result } from "antd";
import { useI18n } from "../i18n";

/** 判断是否为路由懒加载 chunk 加载失败（常见于发版后仍持有旧 index.html）。 */
function isChunkLoadError(error: unknown): boolean {
  const text = error instanceof Error ? `${error.name} ${error.message}` : String(error ?? "");
  return /Failed to fetch dynamically imported module|Importing a module script failed|ChunkLoadError|Loading chunk|error loading dynamically imported module/i
    .test(text);
}

interface InnerProps {
  t: (key: string) => string;
  children: ReactNode;
}

interface InnerState {
  error: Error | null;
}

class ErrorBoundaryInner extends Component<InnerProps, InnerState> {
  state: InnerState = { error: null };

  static getDerivedStateFromError(error: Error): InnerState {
    return { error };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error("页面渲染异常:", error, info.componentStack);
  }

  private reset = () => {
    this.setState({ error: null });
  };

  private reload = () => {
    window.location.reload();
  };

  render() {
    const { error } = this.state;
    const { t, children } = this.props;
    if (!error) {
      return children;
    }
    const chunkError = isChunkLoadError(error);
    return (
      <div style={{ display: "grid", placeItems: "center", minHeight: "70vh", padding: 24 }}>
        <Result
          status="error"
          title={chunkError ? t("error.boundaryChunkTitle") : t("error.boundaryTitle")}
          subTitle={chunkError ? t("error.boundaryChunkDesc") : t("error.boundaryDesc")}
          extra={[
            <Button key="reload" type="primary" onClick={this.reload}>
              {t("error.reloadPage")}
            </Button>,
            !chunkError && (
              <Button key="retry" onClick={this.reset}>
                {t("common.retry")}
              </Button>
            ),
          ]}
        />
      </div>
    );
  }
}

/** 全局错误边界：捕获渲染期异常，避免整页白屏；懒加载失败时提示刷新页面。 */
export function ErrorBoundary({ children }: { children: ReactNode }) {
  const { t } = useI18n();
  return <ErrorBoundaryInner t={t}>{children}</ErrorBoundaryInner>;
}
