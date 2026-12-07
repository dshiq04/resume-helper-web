import { useEffect } from "react";

type Translate = (key: string, params?: Record<string, string | number>) => string;

const BUTTON_KEYS: Record<string, string> = {
  "< Prev": "jobFair.print.prev",
  "Next >": "jobFair.print.next",
  Reset: "common.reset",
  Print: "jobFair.print.button",
  Download: "common.download",
  Close: "common.close",
};

/**
 * PrintKit 1.3.x 的预览工具栏文案是写死的英文，没有 locale 配置。
 * 这里在预览弹窗挂载后，把工具栏按钮与页码替换成当前界面语言；
 * 翻页 / 缩放后 PrintKit 会重写文本，MutationObserver 会再次翻译。
 */
export function usePrintKitLocale(t: Translate, previewTitle: string) {
  useEffect(() => {
    const translate = () => {
      const toolbar = document.querySelector<HTMLElement>(".printkit-preview-toolbar");
      if (!toolbar) {
        return;
      }

      toolbar.querySelectorAll<HTMLButtonElement>("button").forEach((button) => {
        let source = button.dataset.printkitLabel;
        if (!source) {
          const text = button.textContent?.trim();
          if (!text || !BUTTON_KEYS[text]) {
            return;
          }
          source = text;
          button.dataset.printkitLabel = text;
        }
        const key = BUTTON_KEYS[source];
        const next = t(key);
        if (key && button.textContent !== next) {
          button.textContent = next;
        }
      });

      const pageInfo = toolbar.querySelector<HTMLElement>(".printkit-page-info");
      if (pageInfo) {
        const match = pageInfo.textContent?.match(/^Page (\d+) of (\d+)$/);
        if (match) {
          pageInfo.dataset.printkitCurrent = match[1];
          pageInfo.dataset.printkitTotal = match[2];
        }
        const current = pageInfo.dataset.printkitCurrent;
        const total = pageInfo.dataset.printkitTotal;
        if (current && total) {
          const next = t("jobFair.print.pageOf", { current, total });
          if (pageInfo.textContent !== next) {
            pageInfo.textContent = next;
          }
        }
      }

      const heading = toolbar
        .closest(".printkit-preview-container")
        ?.querySelector<HTMLElement>("h2");
      if (heading) {
        const next = t("jobFair.print.previewTitle", { name: previewTitle });
        if (heading.textContent !== next) {
          heading.textContent = next;
        }
      }
    };

    translate();
    const observer = new MutationObserver(translate);
    observer.observe(document.body, { childList: true, subtree: true });
    return () => observer.disconnect();
  }, [previewTitle, t]);
}
