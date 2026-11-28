import { App as AntdApp, Button, Descriptions, Modal, Tag } from "antd";
import type { PendingEvent } from "../api/types";
import { useI18n } from "../i18n";
import { formatDate } from "../utils/format";
import { openExternalLink } from "../utils/format";

interface Props {
  open: boolean;
  event: PendingEvent | null;
  onClose: () => void;
  onDelete: (event: PendingEvent) => void;
  onEdit: (event: PendingEvent) => void;
}

/** 待处理事项详情：底部按钮 GO（新开链接）与关闭，另提供删除（超链接） / 修改入口。 */
export function PendingEventDetailModal({ open, event, onClose, onDelete, onEdit }: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();

  if (!event) {
    return (
      <Modal open={open} onCancel={onClose} footer={null} title={t("board.detailTitle")} />
    );
  }

  const go = () => {
    if (!event.link) {
      message.warning(t("board.linkMissing"));
      return;
    }
    // _blank 新开窗口打开链接内容。
    openExternalLink(event.link);
  };

  return (
    <Modal
      open={open}
      onCancel={onClose}
      title={t("board.detailTitle")}
      width={520}
      className="pending-event-detail"
      footer={
        <div className="board-detail-footer">
          <div className="board-detail-footer-left">
            <Button type="link" danger onClick={() => onDelete(event)}>
              {t("common.delete")}
            </Button>
            <Button type="text" onClick={() => onEdit(event)}>
              {t("common.edit")}
            </Button>
          </div>
          <div className="board-detail-footer-right">
            <Button type="primary" onClick={go}>
              {t("board.go")}
            </Button>
            <Button onClick={onClose}>{t("common.close")}</Button>
          </div>
        </div>
      }
    >
      <Descriptions column={1} size="small" className="board-detail-list">
        <Descriptions.Item label={t("field.company")}>
          <strong>{event.companyName}</strong>
        </Descriptions.Item>
        <Descriptions.Item label={t("board.eventType")}>
          <Tag className={`board-tag type-${event.eventType}`}>
            {t(`board.type.${event.eventType}`)}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label={t("board.state")}>
          {event.state && (
            <Tag className={`board-tag state-${event.state}`}>
              {t(`board.state.${event.state}`)}
            </Tag>
          )}
        </Descriptions.Item>
        <Descriptions.Item label={t("board.startAt")}>
          {formatDate(event.startAt, true)}
        </Descriptions.Item>
        <Descriptions.Item label={t("board.endAt")}>
          {formatDate(event.endAt, true)}
        </Descriptions.Item>
        <Descriptions.Item label={t("field.link")}>
          <span className="board-detail-link">{event.link}</span>
        </Descriptions.Item>
        <Descriptions.Item label={t("field.notes")}>
          {event.notes || "—"}
        </Descriptions.Item>
      </Descriptions>
    </Modal>
  );
}
