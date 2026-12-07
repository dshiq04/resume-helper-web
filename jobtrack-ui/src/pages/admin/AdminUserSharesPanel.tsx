import { ShareManagePage } from "../ShareManagePage";

/** 管理员查看指定用户生成的投递分享：复用普通用户分享管理页。 */
export function AdminUserSharesPanel({ userId }: { userId: string }) {
  return <ShareManagePage adminUserId={userId} />;
}
