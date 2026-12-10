import { useRef } from "react";
import { App as AntdApp, Button } from "antd";
import { FilePdfOutlined } from "@ant-design/icons";
import { usePDF } from "@oxog/printkit/react";
import dayjs from "dayjs";
import type { Application } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { ApplicationLedgerPrintSheet } from "./ApplicationLedgerPrintSheet";

interface Props {
  records: Application[];
  disabled?: boolean;
}

/** 使用 PrintKit 的 usePDF 直接把模板导出为 PDF。 */
export function ApplicationPdfButton({ records, disabled }: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const targetRef = useRef<HTMLDivElement>(null);
  const { download, isExporting, error, clearError } = usePDF({
    pageSize: "A4",
    orientation: "portrait",
    margin: 10,
    printBackground: true,
    metadata: { title: t("export.pdfTitle"), creator: "ResumeTrail" },
  });

  const save = async () => {
    if (!targetRef.current) return;
    clearError();
    try {
      await download(
        targetRef.current,
        `履途-投递记录-${dayjs().format("YYYYMMDD-HHmm")}.pdf`,
        { pageSize: "A4", orientation: "portrait", margin: 10, printBackground: true },
      );
      message.success(t("export.success"));
    } catch (exception) {
      message.error(error ? errorMessage(error) : errorMessage(exception));
    }
  };

  return (
    <>
      <Button
        icon={<FilePdfOutlined />}
        loading={isExporting}
        disabled={disabled || records.length === 0}
        onClick={() => void save()}
      >
        {t("export.pdf")}
      </Button>
      <div className="ledger-pdf-source" aria-hidden="true">
        <div ref={targetRef}>
          <ApplicationLedgerPrintSheet records={records} />
        </div>
      </div>
    </>
  );
}
