import { useEffect, useMemo, useState } from "react";
import { App as AntdApp, Button, Modal, type TableColumnsType } from "antd";
import { ResponsiveTable } from "./ResponsiveTable";
import { jobFairApi } from "../api/jobFairs";
import type { JobFairCompany, JobFairShare } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { uuidv4 } from "../utils/uuid";
import { JobFairPositionTags } from "./JobFairPositionTags";

interface Props {
  open: boolean;
  shareUuid: string;
  password?: string;
  companies: JobFairCompany[];
  onClose: () => void;
  onCreated: (share: JobFairShare) => void;
}

/**
 * 加入私人投递弹窗：列出公开招聘会中的意向企业，供用户勾选后复制生成
 * 仅本人登录后可见的私人招聘会与专属链接。
 */
export function PrivateDeliveryModal({
  open,
  shareUuid,
  password,
  companies,
  onClose,
  onCreated,
}: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [selectedRowKeys, setSelectedRowKeys] = useState<React.Key[]>([]);
  const [creating, setCreating] = useState(false);

  useEffect(() => {
    if (open) {
      setSelectedRowKeys([]);
    }
  }, [open]);

  const columns = useMemo<TableColumnsType<JobFairCompany>>(
    () => [
      {
        title: t("jobFair.detail.companyName"),
        dataIndex: "companyName",
        width: 240,
        render: (value: string) => <strong>{value}</strong>,
      },
      { title: t("jobFair.detail.booth"), dataIndex: "booth", width: 110 },
      {
        title: t("jobFair.detail.position"),
        dataIndex: "positions",
        render: (_, record) => (
          <JobFairPositionTags
            positions={record.positions}
            fallback={record.position}
            empty={t("common.none")}
          />
        ),
      },
    ],
    [t],
  );

  const create = async () => {
    if (selectedRowKeys.length === 0) {
      message.warning(t("jobFair.private.selectRequired"));
      return;
    }
    setCreating(true);
    try {
      const created = await jobFairApi.createPrivateDelivery(
        {
          shareUuid,
          password: password || undefined,
          companyIds: selectedRowKeys.map(String),
        },
        uuidv4(),
      );
      message.success(t("jobFair.private.created"));
      onCreated(created);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setCreating(false);
    }
  };

  return (
    <Modal
      open={open}
      title={t("jobFair.private.add")}
      width={780}
      destroyOnHidden
      onCancel={onClose}
      footer={
        <div className="modal-actions">
          <Button onClick={onClose} disabled={creating}>
            {t("common.cancel")}
          </Button>
          <Button type="primary" loading={creating} onClick={() => void create()}>
            {t("jobFair.private.confirm")}
            {selectedRowKeys.length > 0 ? ` (${selectedRowKeys.length})` : ""}
          </Button>
        </div>
      }
    >
      <p className="job-fair-private-modal-hint">{t("jobFair.private.selectHint")}</p>
      <ResponsiveTable<JobFairCompany>
        rowKey="id"
        size="small"
        columns={columns}
        dataSource={companies}
        rowSelection={{
          selectedRowKeys,
          onChange: setSelectedRowKeys,
        }}
        pagination={false}
        scroll={{ y: 360, x: 620 }}
      />
    </Modal>
  );
}
