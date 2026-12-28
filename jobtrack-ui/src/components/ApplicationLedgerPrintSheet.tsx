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
            <linearGradient id="lpBrandBg" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stopColor="#060918" />
              <stop offset=".55" stopColor="#101235" />
              <stop offset="1" stopColor="#1d1145" />
            </linearGradient>
            <linearGradient id="lpBrandNeon" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stopColor="#22d3ee" />
              <stop offset=".5" stopColor="#6366f1" />
              <stop offset="1" stopColor="#e879f9" />
            </linearGradient>
            <linearGradient id="lpBrandCore" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stopColor="#a5f3fc" />
              <stop offset=".45" stopColor="#ffffff" />
              <stop offset="1" stopColor="#e9d5ff" />
            </linearGradient>
            <radialGradient id="lpBrandHalo" cx=".5" cy=".5" r=".5">
              <stop offset="0" stopColor="#818cf8" stopOpacity=".6" />
              <stop offset=".65" stopColor="#6366f1" stopOpacity=".16" />
              <stop offset="1" stopColor="#6366f1" stopOpacity="0" />
            </radialGradient>
          </defs>
          <rect x="1" y="1" width="62" height="62" rx="17" fill="url(#lpBrandBg)" />
          <rect
            x="1.6"
            y="1.6"
            width="60.8"
            height="60.8"
            rx="16.4"
            fill="none"
            stroke="url(#lpBrandNeon)"
            strokeWidth="1.6"
            opacity=".9"
          />
          <path
            d="M9 22h8M47 42h8M22 9v4M42 51v4"
            fill="none"
            stroke="url(#lpBrandNeon)"
            strokeWidth="1.1"
            strokeLinecap="round"
            opacity=".35"
          />
          <circle cx="32" cy="32" r="21" fill="url(#lpBrandHalo)" />
          <path
            d="M32 8 51.8 19.2v25.6L32 56 12.2 44.8V19.2Z"
            fill="none"
            stroke="url(#lpBrandNeon)"
            strokeWidth="2.2"
            strokeLinejoin="round"
          />
          <path
            d="M18 27c4.6 5.4 9.4 5.4 14 0s9.4-5.4 14 0"
            fill="none"
            stroke="#67e8f9"
            strokeWidth="2"
            strokeLinecap="round"
            opacity=".85"
          />
          <path
            d="M18 37c4.6-5.4 9.4-5.4 14 0s9.4 5.4 14 0"
            fill="none"
            stroke="#f0abfc"
            strokeWidth="2"
            strokeLinecap="round"
            opacity=".85"
          />
          <path
            d="M32 17.5c1.5 8.3 6.2 13 14.5 14.5C38.2 33.5 33.5 38.2 32 46.5 30.5 38.2 25.8 33.5 17.5 32 25.8 30.5 30.5 25.8 32 17.5Z"
            fill="url(#lpBrandCore)"
          />
          <path
            d="m46.5 11.5 1.4 3.1 3.1 1.4-3.1 1.4-1.4 3.1-1.4-3.1-3.1-1.4 3.1-1.4Z"
            fill="#67e8f9"
          />
          <circle cx="12.2" cy="19.2" r="2.1" fill="#0b1026" stroke="#22d3ee" strokeWidth="1.4" />
          <circle cx="51.8" cy="44.8" r="2.1" fill="#0b1026" stroke="#e879f9" strokeWidth="1.4" />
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
