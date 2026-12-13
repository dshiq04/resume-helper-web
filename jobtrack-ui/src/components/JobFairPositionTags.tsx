import { Space, Tag } from "antd";
import type { JobFairPosition } from "../api/types";

/** 把岗位组合成「岗位-工作地点-薪资」，缺失的部分自动跳过。 */
export function formatJobFairPosition(position?: Partial<JobFairPosition> | null): string {
  if (!position) {
    return "";
  }
  return [position.position, position.location, position.salary]
    .map((value) => value?.trim())
    .filter((value): value is string => Boolean(value))
    .join(" - ");
}

/**
 * 意向岗位标签：一个企业一组岗位，每个岗位按「岗位-工作地点-薪资」组合成 antd Tag。
 */
export function JobFairPositionTags({
  positions,
  empty = "—",
  fallback,
}: {
  positions?: JobFairPosition[];
  empty?: string;
  /** 旧数据的单岗位字段：岗位列表为空时用它兜底展示。 */
  fallback?: string;
}) {
  const items = (positions ?? []).filter((item) => item.position?.trim());
  if (items.length === 0) {
    if (fallback?.trim()) {
      return (
        <Space size={[6, 6]} wrap className="job-fair-positions">
          <Tag color="blue" bordered={false} className="job-fair-position-tag">
            {fallback.trim()}
          </Tag>
        </Space>
      );
    }
    return <span className="job-fair-position-empty">{empty}</span>;
  }
  return (
    <Space size={[6, 6]} wrap className="job-fair-positions">
      {items.map((item, index) => (
        <Tag
          key={item.id ?? `${item.position}-${item.location ?? ""}-${index}`}
          color="blue"
          bordered={false}
          className="job-fair-position-tag"
        >
          {formatJobFairPosition(item)}
        </Tag>
      ))}
    </Space>
  );
}
