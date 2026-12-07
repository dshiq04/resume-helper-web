import dayjs from "dayjs";
import type { JobFair } from "../api/types";
import { useI18n } from "../i18n";
import { APP_NAME } from "../utils/appInfo";
import { formatDate } from "../utils/format";

/**
 * 招聘会 A5 竖版打印模板。
 *
 * <p>纯 React 页面，不依赖任何打印设计器。移动端预览时由 PrintKit 按比例缩放；
 * 打印时固定 A5 竖版，企业列表按卡片行排列并在分页处保持整行不拆分。</p>
 */
export function JobFairPrintSheet({ fair }: { fair: JobFair }) {
  const { t } = useI18n();
  const companies = fair.companies ?? [];
  const statusLabel = t(`jobFair.status.${fair.status}`);

  return (
    <article className="job-fair-print-sheet">
      <header className="jfp-head">
        <div className="jfp-brand">
          {/* 内联品牌图标：打印窗口和保存图片时都不依赖外部资源加载。 */}
          <svg className="jfp-brand-logo" viewBox="0 0 64 64" role="img" aria-label={APP_NAME}>
            <defs>
              <linearGradient id="jfpBrandGradient" x1="0" y1="0" x2="1" y2="1">
                <stop offset="0" stopColor="#6366f1" />
                <stop offset="1" stopColor="#8b5cf6" />
              </linearGradient>
            </defs>
            <rect width="64" height="64" rx="18" fill="url(#jfpBrandGradient)" />
            <path d="M20 13h17.6L48 23.4V51H20z" fill="none" stroke="#fff" strokeWidth="3.2"
              strokeLinejoin="round" />
            <path d="M37 13v10.8h10.8" fill="none" stroke="#fff" strokeWidth="3.2"
              strokeLinejoin="round" />
            <path d="m26.6 36.2 5.2 5.2 10.6-10.8" fill="none" stroke="#fff" strokeWidth="3.6"
              strokeLinecap="round" strokeLinejoin="round" />
          </svg>
          <div className="jfp-brand-copy">
            <strong>{APP_NAME}</strong>
            <span>RESUMETRAIL</span>
          </div>
          <span className="jfp-brand-divider">·</span>
          <span className="jfp-brand-section">{t("nav.jobFairs")}</span>
        </div>
        <div className="jfp-title-row">
          <h1>{fair.name}</h1>
          <span className={`jfp-status is-${fair.status}`}>{statusLabel}</span>
        </div>
        <p className="jfp-location">{fair.location}</p>
      </header>

      <section className="jfp-info">
        <div>
          <span>{t("jobFair.detail.time")}</span>
          <strong>
            {formatDate(fair.startAt, true)}
            <br />
            {formatDate(fair.endAt, true)}
          </strong>
        </div>
        <div>
          <span>{t("jobFair.detail.expected")}</span>
          <strong>{fair.expectedCompanyCount == null ? "—" : fair.expectedCompanyCount}</strong>
        </div>
        <div>
          <span>{t("jobFair.column.companies")}</span>
          <strong>{t("jobFair.unit.companies", { count: fair.companyCount })}</strong>
        </div>
        <div>
          <span>{t("jobFair.column.status")}</span>
          <strong>{statusLabel}</strong>
        </div>
      </section>

      {fair.remarks && (
        <section className="jfp-remarks">
          <span>{t("jobFair.detail.remarks")}</span>
          <p>{fair.remarks}</p>
        </section>
      )}

      <section className="jfp-companies">
        <div className="jfp-section-head">
          <h2>{t("jobFair.print.companies")}</h2>
          <span>{t("jobFair.print.companyCount", { count: companies.length })}</span>
        </div>
        {companies.length === 0 ? (
          <p className="jfp-empty">{t("jobFair.print.empty")}</p>
        ) : (
          <div className="jfp-company-list">
            {/* 意向岗位、行业单独成列，最右侧留出空白「投递」列供线下投递后手动标记。 */}
            <div className="jfp-company jfp-company-head">
              <span className="jfp-index">#</span>
              <span>{t("field.company")}</span>
              <span>{t("jobFair.detail.position")}</span>
              <span>{t("jobFair.detail.industry")}</span>
              <span>{t("jobFair.detail.booth")}</span>
              <span>{t("jobFair.print.submitted")}</span>
            </div>
            {companies.map((company, index) => (
              <div className="jfp-company" key={company.id}>
                <span className="jfp-index">{String(index + 1).padStart(2, "0")}</span>
                <div className="jfp-company-main">
                  <strong>{company.companyName}</strong>
                  {(company.contact || company.contactPhone) && (
                    <span>{company.contact || company.contactPhone}</span>
                  )}
                </div>
                <span className="jfp-company-cell">{company.position || t("common.none")}</span>
                <span className="jfp-company-cell">{company.industry || t("common.none")}</span>
                <span className="jfp-company-cell jfp-booth">{company.booth || "—"}</span>
                <span className="jfp-company-submit" aria-hidden="true" />
              </div>
            ))}
          </div>
        )}
      </section>

      <footer className="jfp-foot">
        <span>
          {t("jobFair.print.printedAt")}: {dayjs().format("YYYY-MM-DD HH:mm")}
        </span>
        <span>{t("jobFair.print.footer")}</span>
      </footer>
    </article>
  );
}
