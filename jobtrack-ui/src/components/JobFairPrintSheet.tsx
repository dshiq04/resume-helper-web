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
          <linearGradient id="jfpBrandGradient" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#6366f1" />
            <stop offset="1" stopColor="#8b5cf6" />
          </linearGradient>
        </defs>
        <rect width="64" height="64" rx="18" fill="url(#jfpBrandGradient)" />
        <path
          d="M20 13h17.6L48 23.4V51H20z"
          fill="none"
          stroke="#fff"
          strokeWidth="3.2"
          strokeLinejoin="round"
        />
        <path
          d="M37 13v10.8h10.8"
          fill="none"
          stroke="#fff"
          strokeWidth="3.2"
          strokeLinejoin="round"
        />
        <path
          d="m26.6 36.2 5.2 5.2 10.6-10.8"
          fill="none"
          stroke="#fff"
          strokeWidth="3.6"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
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
