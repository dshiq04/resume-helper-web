import { JobFairsPage } from "../JobFairsPage";

/** 管理员查看指定用户的招聘会：复用普通用户招聘会列表，接口切换到目标用户工作区。 */
export function AdminUserJobFairsPanel({ userId }: { userId: string }) {
  return <JobFairsPage adminUserId={userId} />;
}
