import { TrashPage } from "../TrashPage";

/** 管理员查看指定用户的回收站：复用回收站页面，接口切换到目标用户工作区。 */
export function AdminUserTrashPanel({ userId }: { userId: string }) {
  return (
    <section className="admin-detail-card admin-user-trash">
      <TrashPage adminUserId={userId} />
    </section>
  );
}
