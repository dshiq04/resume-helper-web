import { App as AntdApp, Button, Input, Modal, QRCode, Space, Typography } from "antd";
import { CopyOutlined } from "@ant-design/icons";
import { sharePageUrl } from "../api/share";
import type { ShareInfo } from "../api/types";
import { useI18n } from "../i18n";
import { copyText } from "../utils/clientInfo";

/**
 * 分享操作弹窗：二维码 + 分享链接 + 未公开链接的访问密码。
 * 链接与密码右侧都提供 Ant Design 复制按钮。
 */
export function ShareInfoModal({
  info,
  onClose,
}: {
  info: ShareInfo | null;
  onClose: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const url = info ? sharePageUrl(info.shareUuid) : "";

  const copy = (text: string) => {
    void copyText(text);
    message.success(t("common.copied"));
  };

  return (
    <Modal
      open={info !== null}
      title={t("share.info.title", {
        company: info?.companyName || t("common.unknown"),
      })}
      footer={null}
      onCancel={onClose}
      width={480}
    >
      {info && (
        <div className="share-info">
          <div className="share-info-qr">
            <QRCode value={url} size={180} />
          </div>
          <Space direction="vertical" size={14} style={{ width: "100%" }}>
            <div className="share-info-field">
              <span className="share-info-label">{t("share.info.link")}</span>
              <Input
                readOnly
                value={url}
                addonAfter={
                  <Button
                    type="text"
                    size="small"
                    icon={<CopyOutlined />}
                    aria-label={t("common.copy")}
                    onClick={() => copy(url)}
                  />
                }
              />
            </div>
            {!info.isPublic && info.password && (
              <div className="share-info-field">
                <span className="share-info-label">{t("share.password")}</span>
                <Input.Password
                  readOnly
                  value={info.password}
                  addonAfter={
                    <Button
                      type="text"
                      size="small"
                      icon={<CopyOutlined />}
                      aria-label={t("common.copy")}
                      onClick={() => copy(info.password ?? "")}
                    />
                  }
                />
                <Typography.Text type="secondary" className="share-info-hint">
                  {t("share.info.privateHint")}
                </Typography.Text>
              </div>
            )}
          </Space>
        </div>
      )}
    </Modal>
  );
}
