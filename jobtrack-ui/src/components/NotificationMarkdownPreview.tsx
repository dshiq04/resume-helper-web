import { useId } from "react";
import { MdPreview } from "md-editor-rt";
import "md-editor-rt/lib/style.css";
import { useI18n } from "../i18n";
import { useAppSelector } from "../store/hooks";

/** 通知正文 Markdown 预览：与 md-editor-rt 编辑器保持一致的渲染效果与主题。 */
export function NotificationMarkdownPreview({
  value,
  className,
}: {
  value: string;
  className?: string;
}) {
  const { lang } = useI18n();
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const id = `notification-preview-${useId().replace(/[^a-zA-Z0-9_-]/g, "")}`;
  return (
    <div className={className ? `notification-markdown ${className}` : "notification-markdown"}>
      <MdPreview
        id={id}
        value={value}
        theme={themeMode === "dark" ? "dark" : "light"}
        language={lang}
      />
    </div>
  );
}
