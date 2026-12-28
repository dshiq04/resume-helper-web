import { Checkbox, Descriptions, Empty, Modal, Tag } from "antd";
import type { JobFairCompany, JobFairPosition } from "../api/types";
import { useI18n } from "../i18n";

/**
 * 意向企业只读详情：展示企业名称、展位、行业、联系人、岗位列表（含岗位要求）与备注。
 * 本人端「查看」操作与公开分享页的企业名称超链接共用；私人投递模式下可逐岗位标记投递。
 */
export function JobFairCompanyViewModal({
  open,
  company,
  onClose,
  privateMode = false,
  saving = false,
  onTogglePosition,
}: {
  open: boolean;
  company: JobFairCompany | null;
  onClose: () => void;
  /** 私人投递：在岗位详情中显示「是否投递」勾选。 */
  privateMode?: boolean;
  saving?: boolean;
  onTogglePosition?: (position: JobFairPosition, next: boolean) => void | Promise<void>;
}) {
  const { t } = useI18n();
  const positions = company?.positions ?? [];

  return (
    <Modal
      open={open}
      onCancel={onClose}
      footer={null}
      width={720}
      destroyOnHidden
      title={t("jobFair.detail.companyDetail")}
    >
      {!company ? (
        <Empty description={t("common.none")} />
      ) : (
        <>
          <Descriptions column={2} bordered size="small" className="job-fair-company-detail">
            <Descriptions.Item label={t("jobFair.detail.companyName")} span={2}>
              <strong>{company.companyName}</strong>
            </Descriptions.Item>
            <Descriptions.Item label={t("jobFair.detail.booth")}>{company.booth}</Descriptions.Item>
            <Descriptions.Item label={t("jobFair.detail.industry")}>
              {company.industry || "—"}
            </Descriptions.Item>
            <Descriptions.Item label={t("jobFair.detail.contact")}>
              {company.contact || "—"}
            </Descriptions.Item>
            <Descriptions.Item label={t("jobFair.detail.contactPhone")}>
              {company.contactPhone || "—"}
            </Descriptions.Item>
            <Descriptions.Item label={t("jobFair.detail.remark")} span={2}>
              <span className="job-fair-company-remark">{company.remark || "—"}</span>
            </Descriptions.Item>
          </Descriptions>

          <div className="job-fair-company-detail-positions">
            <h3>{t("jobFair.detail.positions")}</h3>
            {positions.length === 0 ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={t("common.none")} />
            ) : (
              positions.map((item, index) => (
                <article key={item.id ?? index} className="job-fair-company-position-detail">
                  <div className="job-fair-company-position-detail-head">
                    <strong>
                      {index + 1}. {item.position}
                    </strong>
                    <div>
                      {item.location && <Tag>{item.location}</Tag>}
                      {item.salary && <Tag color="blue">{item.salary}</Tag>}
                    </div>
                  </div>
                  {privateMode && (
                    <div className="job-fair-position-faired">
                      <Checkbox
                        checked={Boolean(item.isFaired)}
                        disabled={saving || !item.id}
                        onChange={(event) => void onTogglePosition?.(item, event.target.checked)}
                      >
                        {item.isFaired
                          ? t("jobFair.private.faired")
                          : t("jobFair.private.markPositionDone")}
                      </Checkbox>
                      {item.isFaired && (
                        <Tag color="green">{t("jobFair.private.faired")}</Tag>
                      )}
                    </div>
                  )}
                  {item.requirement && (
                    <p>
                      <span>{t("jobFair.detail.positionRequirement")}</span>
                      {item.requirement}
                    </p>
                  )}
                </article>
              ))
            )}
          </div>
        </>
      )}
    </Modal>
  );
}
