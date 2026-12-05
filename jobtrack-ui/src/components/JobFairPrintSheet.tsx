import dayjs from "dayjs";
import type { JobFair } from "../api/types";
import { useI18n } from "../i18n";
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
        <div className="jfp-brand">ResumeTrail · {t("nav.jobFairs")}</div>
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
            {companies.map((company, index) => (
              <div className="jfp-company" key={company.id}>
                <span className="jfp-index">{String(index + 1).padStart(2, "0")}</span>
                <div className="jfp-company-main">
                  <strong>{company.companyName}</strong>
                  <span>
                    {[company.industry, company.position].filter(Boolean).join(" · ")
                      || t("common.none")}
                  </span>
                </div>
                <div className="jfp-company-side">
                  <span className="jfp-booth">
                    {t("jobFair.detail.booth")} {company.booth}
                  </span>
                  {(company.contact || company.contactPhone) && (
                    <span>{company.contact || company.contactPhone}</span>
                  )}
                </div>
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
