import { Tag } from "antd";
import type { JobFairStatus } from "../api/types";
import { useI18n } from "../i18n";

/** 招聘会状态标签：按状态区分颜色，状态值由后端按服务器时间计算。 */
export function JobFairStatusTag({ status }: { status: JobFairStatus }) {
  const { t } = useI18n();
  const color = STATUS_COLOR[status] ?? "default";
  return (
    <Tag color={color} className="job-fair-status">
      {t(`jobFair.status.${status}`)}
    </Tag>
  );
}

const STATUS_COLOR: Record<JobFairStatus, string> = {
  not_started: "blue",
  coming_soon: "gold",
  ongoing: "green",
  ended: "default",
};

/** 招聘会开始后不允许维护意向企业。 */
export function isJobFairClosed(status: JobFairStatus) {
  return status === "ongoing" || status === "ended";
}
