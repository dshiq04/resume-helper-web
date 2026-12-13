import { useRef, useState } from "react";
import { App as AntdApp, Button } from "antd";
import { FilePdfOutlined } from "@ant-design/icons";
import dayjs from "dayjs";
import type { Application } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import {
  A4_LANDSCAPE,
  buildImagePdf,
  collectPrintStyles,
  downloadBlob,
  rasterizePage,
  type PdfPageImage,
} from "../utils/pdfExport";
import { ApplicationLedgerPrintPage, ApplicationLedgerPrintSheet } from "./ApplicationLedgerPrintSheet";

interface Props {
  records: Application[];
  disabled?: boolean;
}

/** 分组时留出 2px 余量，避免亚像素误差把行挤到下一页。 */
const PAGE_SAFETY = 2;
const TOAST_KEY = "ledger-pdf-export";

/**
 * 按测量到的行高分页。
 *
 * <p>逐页渲染而不是把整张长表当作一个元素导出：后者会让页数乘以整表规模，
 * 记录一多就卡死甚至因为画布过大而导出失败。</p>
 */
function paginateRows(rowHeights: number[], firstLimit: number, restLimit: number) {
  const groups: Array<[number, number]> = [];
  let cursor = 0;
  while (cursor < rowHeights.length) {
    const limit = (groups.length === 0 ? firstLimit : restLimit) - PAGE_SAFETY;
    let used = 0;
    let end = cursor;
    while (end < rowHeights.length && used + rowHeights[end] <= Math.max(limit, 0)) {
      used += rowHeights[end];
      end += 1;
    }
    if (end === cursor) end = cursor + 1;
    groups.push([cursor, end]);
    cursor = end;
  }
  return groups;
}

/** 使用分页方式导出 PDF：一次只光栅化一页，记录多也不会卡住。 */
export function ApplicationPdfButton({ records, disabled }: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const sheetRef = useRef<HTMLDivElement>(null);
  const firstPageRef = useRef<HTMLDivElement>(null);
  const restPageRef = useRef<HTMLDivElement>(null);
  const [exporting, setExporting] = useState(false);

  const rowsAvailableHeight = (probe: HTMLElement | null) => {
    const body = probe?.querySelector<HTMLElement>(".lp-body");
    if (!body) return 0;
    const head = probe?.querySelector<HTMLElement>(".lp-table thead");
    return body.clientHeight - (head?.offsetHeight ?? 0);
  };

  const save = async () => {
    const sheet = sheetRef.current;
    const firstProbe = firstPageRef.current;
    const restProbe = restPageRef.current;
    if (!sheet || !firstProbe || !restProbe || exporting) return;

    const rows = Array.from(sheet.querySelectorAll<HTMLTableRowElement>(".lp-table tbody tr"));
    if (rows.length === 0) return;

    const firstTemplate = firstProbe.querySelector<HTMLElement>(".ledger-print-page");
    const restTemplate = restProbe.querySelector<HTMLElement>(".ledger-print-page");
    if (!firstTemplate || !restTemplate) return;

    setExporting(true);
    message.open({ key: TOAST_KEY, type: "loading", content: t("export.pdfLoading"), duration: 0 });

    const stage = document.createElement("div");
    stage.className = "ledger-pdf-pages";
    stage.setAttribute("aria-hidden", "true");

    try {
      const rowHeights = rows.map((row) => row.getBoundingClientRect().height);
      const groups = paginateRows(
        rowHeights,
        rowsAvailableHeight(firstProbe),
        rowsAvailableHeight(restProbe),
      );

      groups.forEach(([start, end], index) => {
        const page = (index === 0 ? firstTemplate : restTemplate).cloneNode(true) as HTMLElement;
        page.removeAttribute("aria-hidden");
        const tbody = page.querySelector("tbody");
        if (tbody) {
          rows.slice(start, end).forEach((row) => tbody.appendChild(row.cloneNode(true)));
        }
        stage.appendChild(page);
      });
      document.body.appendChild(stage);
      // 同步触发布局，避免依赖 rAF（标签页隐藏时 rAF 会被暂停）。
      void stage.offsetHeight;
      const pages = Array.from(stage.querySelectorAll<HTMLElement>(".ledger-print-page"));

      const images: PdfPageImage[] = [];
      const styles = collectPrintStyles();
      for (let index = 0; index < pages.length; index += 1) {
        images.push(await rasterizePage(pages[index], { styles }));
        message.open({
          key: TOAST_KEY,
          type: "loading",
          content: `${t("export.pdfLoading")} ${index + 1}/${pages.length}`,
          duration: 0,
        });
        // 让出主线程刷新进度；隐藏标签页不需要（也没有机会）绘制。
        if (document.visibilityState === "visible") {
          await new Promise((resolve) => window.setTimeout(resolve, 0));
        }
      }

      const blob = buildImagePdf(images, {
        width: A4_LANDSCAPE.width,
        height: A4_LANDSCAPE.height,
        title: t("export.pdfTitle"),
        creator: "ResumeTrail",
      });
      downloadBlob(blob, `履途-投递记录-${dayjs().format("YYYYMMDD-HHmm")}.pdf`);
      message.open({ key: TOAST_KEY, type: "success", content: t("export.success"), duration: 2 });
    } catch (exception) {
      message.open({ key: TOAST_KEY, type: "error", content: errorMessage(exception), duration: 3 });
    } finally {
      stage.remove();
      setExporting(false);
    }
  };

  return (
    <>
      <Button
        icon={<FilePdfOutlined />}
        loading={exporting}
        disabled={disabled || records.length === 0}
        onClick={() => void save()}
      >
        {t("export.pdf")}
      </Button>
      <div className="ledger-pdf-source" aria-hidden="true">
        {/* 整表模板：只用来测量行高，不参与导出渲染。 */}
        <div ref={sheetRef}>
          <ApplicationLedgerPrintSheet records={records} />
        </div>
        {/* 首页 / 后续页骨架：用来测量每页可容纳的行高与展示首页汇总。 */}
        <div ref={firstPageRef}>
          <ApplicationLedgerPrintPage records={[]} allRecords={records} />
        </div>
        <div ref={restPageRef}>
          <ApplicationLedgerPrintPage records={[]} showSummary={false} />
        </div>
      </div>
    </>
  );
}
