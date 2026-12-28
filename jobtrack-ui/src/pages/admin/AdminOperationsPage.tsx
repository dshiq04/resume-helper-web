import { OperationLogTable } from "./OperationLogTable";

/** 管理员 · 用户操作记录。 */
export function AdminOperationsPage() {
  return (
    <div className="admin-detail-sections">
      <OperationLogTable />
    </div>
  );
}
