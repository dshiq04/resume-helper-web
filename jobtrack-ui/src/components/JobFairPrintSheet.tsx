import dayjs from "dayjs";
import { Checkbox } from "antd";
import type { JobFair, JobFairPosition } from "../api/types";
import { useI18n } from "../i18n";
import { APP_NAME } from "../utils/appInfo";
import { formatDate } from "../utils/format";
import { formatJobFairPosition } from "./JobFairPositionTags";

/** 打印 / 保存图片可选纸张。 */
export type JobFairPaperSize = "A4" | "A5";

/**
 * 招聘会打印模板（A4 / A5 竖版可选）。
 *
 * <p>纯 React 页面，不依赖任何打印设计器。移动端预览时由 PrintKit 按比例缩放；
 * 企业按「一个企业一组意向岗位」组织成表格：每个岗位单独占一行并以
 * 「岗位-工作地点-薪资」组合展示，最右侧「是否投递」列放置正方形虚线框。</p>
 */
export function JobFairPrintSheet({
  fair,
  paper = "A5",
}: {
  fair: JobFair;
  paper?: JobFairPaperSize;
}) {
  const { t } = useI18n();
  const companies = fair.companies ?? [];
  const statusLabel = t(`jobFair.status.${fair.status}`);

  /** 品牌标识：只渲染一份，放进版式表格的 thead，打印时浏览器会在每一页重复表头。 */
  const renderBrand = () => (
    <div className="jfp-brand">
      {/* 内联品牌图标：打印窗口和保存图片时都不依赖外部资源加载。 */}
      <svg className="jfp-brand-logo" viewBox="0 0 64 64" role="img" aria-label={APP_NAME}>
        <defs>
          <linearGradient id="jfpBrandBg" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#060918" />
            <stop offset=".55" stopColor="#101235" />
            <stop offset="1" stopColor="#1d1145" />
          </linearGradient>
          <linearGradient id="jfpBrandNeon" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#22d3ee" />
            <stop offset=".5" stopColor="#6366f1" />
            <stop offset="1" stopColor="#e879f9" />
          </linearGradient>
          <linearGradient id="jfpBrandCore" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#a5f3fc" />
            <stop offset=".45" stopColor="#ffffff" />
            <stop offset="1" stopColor="#e9d5ff" />
          </linearGradient>
          <radialGradient id="jfpBrandHalo" cx=".5" cy=".5" r=".5">
            <stop offset="0" stopColor="#818cf8" stopOpacity=".6" />
            <stop offset=".65" stopColor="#6366f1" stopOpacity=".16" />
            <stop offset="1" stopColor="#6366f1" stopOpacity="0" />
          </radialGradient>
        </defs>
        <rect x="1" y="1" width="62" height="62" rx="17" fill="url(#jfpBrandBg)" />
        <rect
          x="1.6"
          y="1.6"
          width="60.8"
          height="60.8"
          rx="16.4"
          fill="none"
          stroke="url(#jfpBrandNeon)"
          strokeWidth="1.6"
          opacity=".9"
        />
        <path
          d="M9 22h8M47 42h8M22 9v4M42 51v4"
          fill="none"
          stroke="url(#jfpBrandNeon)"
          strokeWidth="1.1"
          strokeLinecap="round"
          opacity=".35"
        />
        <circle cx="32" cy="32" r="21" fill="url(#jfpBrandHalo)" />
        <path
          d="M32 8 51.8 19.2v25.6L32 56 12.2 44.8V19.2Z"
          fill="none"
          stroke="url(#jfpBrandNeon)"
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
          fill="url(#jfpBrandCore)"
        />
        <path
          d="m46.5 11.5 1.4 3.1 3.1 1.4-3.1 1.4-1.4 3.1-1.4-3.1-3.1-1.4 3.1-1.4Z"
          fill="#67e8f9"
        />
        <circle cx="12.2" cy="19.2" r="2.1" fill="#0b1026" stroke="#22d3ee" strokeWidth="1.4" />
        <circle cx="51.8" cy="44.8" r="2.1" fill="#0b1026" stroke="#e879f9" strokeWidth="1.4" />
      </svg>
      <div className="jfp-brand-copy">
        <strong>{APP_NAME}</strong>
        <span>RESUMETRAIL</span>
      </div>
      <span className="jfp-brand-divider">·</span>
      <span className="jfp-brand-section">{t("nav.jobFairs")}</span>
    </div>
  );

  return (
    <article className={`job-fair-print-sheet is-${paper.toLowerCase()}`}>
      {/* 用版式表格承载整页内容：thead 里的品牌行会在每一页顶部重复，
          既避免多页时 logo 与表格重叠，也避免复制出第二个 logo。 */}
      <table className="jfp-layout">
        <thead>
          <tr>
            <td className="jfp-layout-brand">{renderBrand()}</td>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td className="jfp-layout-body">
              <div className="jfp-content">
                <header className="jfp-head">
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
                    <strong>
                      {fair.expectedCompanyCount == null ? "—" : fair.expectedCompanyCount}
                    </strong>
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
                    <table className="jfp-table">
                      <thead>
                        <tr>
                          <th className="jfp-col-index">#</th>
                          <th>{t("field.company")}</th>
                          <th>{t("jobFair.detail.position")}</th>
                          <th className="jfp-col-industry">{t("jobFair.detail.industry")}</th>
                          <th className="jfp-col-booth">{t("jobFair.detail.booth")}</th>
                          <th className="jfp-col-submit">{t("jobFair.print.submitted")}</th>
                        </tr>
                      </thead>
                      <tbody>
                        {companies.map((company, index) => {
                          // 一个企业一组岗位：没有岗位时保留一行占位，仍可在「是否投递」列打勾。
                          const positions: Array<JobFairPosition | null> =
                            company.positions && company.positions.length > 0
                              ? company.positions
                              : company.position
                                ? [{ position: company.position }]
                                : [null];
                          return positions.map((position, positionIndex) => (
                            <tr key={`${company.id}-${position?.id ?? positionIndex}`}>
                              {positionIndex === 0 && (
                                <>
                                  <td className="jfp-index" rowSpan={positions.length}>
                                    {String(index + 1).padStart(2, "0")}
                                  </td>
                                  <td className="jfp-company-main" rowSpan={positions.length}>
                                    <strong>{company.companyName}</strong>
                                    {(company.contact || company.contactPhone) && (
                                      <span>{company.contact || company.contactPhone}</span>
                                    )}
                                  </td>
                                </>
                              )}
                              <td className="jfp-company-cell jfp-position-cell">
                                {position ? formatJobFairPosition(position) : t("common.none")}
                              </td>
                              {positionIndex === 0 && (
                                <>
                                  <td
                                    className="jfp-company-cell jfp-col-industry"
                                    rowSpan={positions.length}
                                  >
                                    {company.industry || t("common.none")}
                                  </td>
                                  <td
                                    className="jfp-company-cell jfp-booth"
                                    rowSpan={positions.length}
                                  >
                                    {company.booth || "—"}
                                  </td>
                                </>
                              )}
                              <td className="jfp-company-submit">
                                <Checkbox
                                  className="jfp-submit-box"
                                  aria-label={t("jobFair.print.submitted")}
                                />
                              </td>
                            </tr>
                          ));
                        })}
                      </tbody>
                    </table>
                  )}
                </section>

                <footer className="jfp-foot">
                  <span>
                    {t("jobFair.print.printedAt")}: {dayjs().format("YYYY-MM-DD HH:mm")}
                  </span>
                  <span>{t("jobFair.print.footer")}</span>
                </footer>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </article>
  );
}
