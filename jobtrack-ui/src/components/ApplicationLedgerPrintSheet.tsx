import dayjs from "dayjs";
import type { Application } from "../api/types";
import { useI18n } from "../i18n";
import { APP_NAME } from "../utils/appInfo";
import { formatDate } from "../utils/format";

interface SheetProps {
  records: Application[];
}

interface PageProps {
  /** 当前页展示的记录。 */
  records: Application[];
  /** 首页汇总卡片统计的完整记录集。 */
  allRecords?: Application[];
  /** 是否展示汇总卡片（仅首页）。 */
  showSummary?: boolean;
}

function LedgerHead() {
  const { t } = useI18n();

  return (
    <header className="lp-head">
      <div className="lp-brand">
        <svg className="lp-logo" viewBox="0 0 64 64" role="img" aria-label={APP_NAME}>
          <defs>
            <linearGradient id="lpBrandGradient" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stopColor="#6366f1" />
              <stop offset="1" stopColor="#8b5cf6" />
            </linearGradient>
          </defs>
          <rect width="64" height="64" rx="18" fill="url(#lpBrandGradient)" />
          <path d="M20 13h17.6L48 23.4V51H20z" fill="none" stroke="#fff" strokeWidth="3.2"
            strokeLinejoin="round" />
          <path d="M37 13v10.8h10.8" fill="none" stroke="#fff" strokeWidth="3.2"
            strokeLinejoin="round" />
          <path d="m26.6 36.2 5.2 5.2 10.6-10.8" fill="none" stroke="#fff" strokeWidth="3.6"
            strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        <div className="lp-brand-copy">
          <strong>{APP_NAME}</strong>
          <span>RESUMETRAIL</span>
        </div>
      </div>
      <div className="lp-meta">
        <span>{t("export.pdfTitle")}</span>
        <em>{dayjs().format("YYYY-MM-DD HH:mm")}</em>
      </div>
    </header>
  );
}

function LedgerSummary({ records }: SheetProps) {
  const { t } = useI18n();

  return (
    <div className="lp-summary">
      <div>
        <span>{t("common.items")}</span>
        <strong>{records.length}</strong>
      </div>
      <div>
        <span>{t("field.status")}</span>
        <strong>{Array.from(new Set(records.map((record) => record.status))).length}</strong>
      </div>
      <div>
        <span>{t("field.category")}</span>
        <strong>{Array.from(new Set(records.map((record) => record.category))).length}</strong>
      </div>
      <div>
        <span>{t("nav.all")}</span>
        <strong>{records.filter((record) => record.pinned).length}</strong>
      </div>
    </div>
  );
}

function LedgerTable({ records }: SheetProps) {
  const { t } = useI18n();

  return (
    <table className="lp-table">
      <thead>
        <tr>
          <th style={{ width: "28%" }}>{t("field.company")}</th>
          <th style={{ width: "25%" }}>{t("field.position")}</th>
          <th style={{ width: "8%" }}>{t("field.category")}</th>
          <th style={{ width: "9%" }}>{t("field.status")}</th>
          <th style={{ width: "8%" }}>{t("field.city")}</th>
          <th style={{ width: "13%" }}>{t("field.appliedAt")}</th>
          <th style={{ width: "9%" }}>{t("field.statusDays")}</th>
        </tr>
      </thead>
      <tbody>
        {records.map((record) => (
          <tr key={record.id}>
            <td>
              <strong>{record.companyName}</strong>
              {record.channel ? <em>· {record.channel}</em> : null}
            </td>
            <td>{record.position || "—"}</td>
            <td>{t(`category.${record.category}`)}</td>
            <td>{t(`status.${record.status}`)}</td>
            <td>{record.city || "—"}</td>
            <td>{formatDate(record.appliedAt, true)}</td>
            <td>{record.statusDays ?? 0}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function LedgerFoot() {
  const { t } = useI18n();

  return (
    <footer className="lp-foot">
      <span>{t("export.pdfFooter")}</span>
      <span>{dayjs().format("YYYY-MM-DD")}</span>
    </footer>
  );
}

/**
 * 隐藏的整表模板：仅用于按真实列宽测量每一行的高度，
 * 导出时据此把记录切分成一页页 A4 横向页面。
 */
export function ApplicationLedgerPrintSheet({ records }: SheetProps) {
  return (
    <div className="ledger-print-sheet">
      <LedgerTable records={records} />
    </div>
  );
}

/**
 * 投递记录 PDF 单页模板（A4 横向）。
 *
 * <p>左上角为履途品牌标识与文字，与主页面右上角品牌区保持一致；
 * 表格按投递时间倒序。导出时按页克隆该模板并填充对应记录。</p>
 */
export function ApplicationLedgerPrintPage({ records, allRecords, showSummary = true }: PageProps) {
  return (
    <article className="ledger-print-page">
      <LedgerHead />
      {showSummary ? <LedgerSummary records={allRecords ?? records} /> : null}
      <div className="lp-body">
        <LedgerTable records={records} />
      </div>
      <LedgerFoot />
    </article>
  );
}
