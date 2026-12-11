import { useMemo, useRef, useState } from "react";
import { App as AntdApp, Button, Segmented, Space } from "antd";
import { DownloadOutlined, PrinterOutlined } from "@ant-design/icons";
import { PrintPreview } from "@oxog/printkit/react";
import { toPng } from "html-to-image";
import type { JobFair } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { usePrintKitLocale } from "../utils/usePrintKitLocale";
import { JobFairPrintSheet, type JobFairPaperSize } from "./JobFairPrintSheet";

/**
 * 招聘会打印按钮（PrintKit React）。
 *
 * <p>打印内容由 React 组件 {@link JobFairPrintSheet} 渲染，支持 A4 / A5 竖版切换；
 * PrintKit 提供预览弹窗、缩放、翻页、浏览器打印与 PDF 下载。保存图片使用同一纸张尺寸。
 * 移动端会自动降低预览缩放比例，避免页面超出屏幕。</p>
 */
export function JobFairPrintButton({ fair }: { fair: JobFair }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const printRef = useRef<HTMLDivElement>(null);
  const [savingImage, setSavingImage] = useState(false);
  const [paper, setPaper] = useState<JobFairPaperSize>("A5");
  // PrintKit 工具栏没有多语言配置，这里按当前界面语言同步翻译。
  usePrintKitLocale(t, fair.name);

  // 手机屏幕宽度有限，预览时自动缩小；桌面保持接近实际尺寸。
  const zoom = useMemo(
    () => (typeof window !== "undefined" && window.innerWidth < 768 ? 56 : 92),
    [],
  );

  /** 直接把 React 打印模板保存为 PNG，保留图片保存能力。 */
  const saveImage = async () => {
    const node = printRef.current;
    if (!node) {
      return;
    }
    setSavingImage(true);
    try {
      const dataUrl = await toPng(node, {
        cacheBust: true,
        pixelRatio: 2,
        backgroundColor: "#ffffff",
        width: node.offsetWidth,
        height: node.offsetHeight,
        style: {
          position: "static",
          left: "0",
          top: "0",
          margin: "0",
        },
      });
      const anchor = document.createElement("a");
      anchor.href = dataUrl;
      anchor.download = `${fair.name || "job-fair"}-${paper}.png`;
      anchor.click();
      message.success(t("jobFair.print.imageSaved"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSavingImage(false);
    }
  };

  return (
    <>
      <Space wrap size={8}>
        <Segmented<JobFairPaperSize>
          value={paper}
          onChange={(value) => setPaper(value)}
          options={[
            { value: "A4", label: "A4" },
            { value: "A5", label: "A5" },
          ]}
          aria-label={t("jobFair.print.paper")}
          title={t("jobFair.print.paper")}
        />
        <Space.Compact>
          <PrintPreview
            targetRef={printRef}
            trigger={<Button icon={<PrinterOutlined />}>{t("jobFair.print.button")}</Button>}
            title={fair.name}
            pageSize={paper}
            orientation="portrait"
            margin={{ top: 9, bottom: 0, left: 0, right: 0 }}
            printBackground
            modal={{
              width: "min(96vw, 820px)",
              height: "88vh",
              zoom,
              showToolbar: true,
              showPageNumbers: true,
            }}
            toolbar={{
              print: true,
              download: true,
              zoom: true,
              navigation: true,
              close: true,
            }}
            footer={`${t("jobFair.print.printedAt")} · ${t("jobFair.print.footer")} · {page}/{pages}`}
          />
          <Button
            icon={<DownloadOutlined />}
            loading={savingImage}
            onClick={() => void saveImage()}
          >
            {t("jobFair.print.image")}
          </Button>
        </Space.Compact>
      </Space>

      {/* 打印源保持离屏渲染，供 PrintKit 克隆到预览 / 打印窗口。 */}
      <div
        className="job-fair-print-source"
        style={{ width: paper === "A4" ? "210mm" : "148mm" }}
        aria-hidden="true"
      >
        <div ref={printRef}>
          <JobFairPrintSheet fair={fair} paper={paper} />
        </div>
      </div>
    </>
  );
}
