import { useEffect, useState } from "react";
import {
  Alert,
  App as AntdApp,
  Checkbox,
  DatePicker,
  Form,
  Input,
  Modal,
  Space,
  Typography,
} from "antd";
import { CopyOutlined } from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import { shareApi, type ShareLinkInput } from "../api/share";
import type { Application, ShareLink } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

interface FormValues {
  range: [Dayjs, Dayjs] | null;
  isPublic: boolean;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/**
 * 生成只读分享链接弹窗：
 * 限时（起止时间范围）、公开可见、是否支持评论 / 匿名评论。
 *
 * <p>关闭弹窗时保留上一次填写的内容（不重置表单），再次打开继续编辑。</p>
 */
export function ShareLinkModal({
  open,
  application,
  onClose,
}: {
  open: boolean;
  application: Application;
  onClose: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<FormValues>();
  const [submitting, setSubmitting] = useState(false);
  const [created, setCreated] = useState<ShareLink | null>(null);
  const [links, setLinks] = useState<ShareLink[]>([]);

  useEffect(() => {
    if (!open || !application) return;
    void shareApi
      .list(application.id)
      .then((result) => setLinks(result))
      .catch(() => setLinks([]));
  }, [application, open]);

  const shareUrl = created ? `${window.location.origin}/resume-detail/${created.shareUuid}` : "";

  const generate = async () => {
    setSubmitting(true);
    try {
      const values = await form.validateFields();
      const input: ShareLinkInput = {
        startAt: values.range?.[0] ? values.range[0].startOf("day").toISOString() : null,
        endAt: values.range?.[1] ? values.range[1].endOf("day").toISOString() : null,
        isPublic: values.isPublic,
        allowComment: values.allowComment,
        allowAnonymousComment: values.allowAnonymousComment,
      };
      const link = await shareApi.create(application.id, input);
      setCreated(link);
      setLinks((previous) => [link, ...previous]);
      message.success(t("share.generated"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSubmitting(false);
    }
  };

  const existing = links.filter((link) => link.enabled);

  return (
    <Modal
      open={open}
      title={t("share.title")}
      okText={t("share.generate")}
      cancelText={t("common.close")}
      confirmLoading={submitting}
      onOk={() => {
        void generate();
      }}
      onCancel={onClose}
      width={560}
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{
          range: null,
          isPublic: true,
          allowComment: true,
          allowAnonymousComment: false,
        }}
      >
        <Form.Item name="range" label={t("share.range")}>
          <DatePicker.RangePicker
            style={{ width: "100%" }}
            showTime
            placeholder={[t("share.startAt"), t("share.endAt")]}
          />
        </Form.Item>
        <Space direction="vertical" size={4} style={{ width: "100%" }}>
          <Form.Item name="isPublic" valuePropName="checked" style={{ marginBottom: 0 }}>
            <Checkbox>{t("share.isPublic")}</Checkbox>
          </Form.Item>
          <Form.Item name="allowComment" valuePropName="checked" style={{ marginBottom: 0 }}>
            <Checkbox>{t("share.allowComment")}</Checkbox>
          </Form.Item>
          <Form.Item noStyle shouldUpdate={(previous, next) => previous.allowComment !== next.allowComment}>
            {() => (
              <Form.Item name="allowAnonymousComment" valuePropName="checked" style={{ marginBottom: 0 }}>
                <Checkbox disabled={!form.getFieldValue("allowComment")}>
                  {t("share.allowAnonymousComment")}
                </Checkbox>
              </Form.Item>
            )}
          </Form.Item>
        </Space>
      </Form>

      {created && (
        <Alert
          style={{ marginTop: 16 }}
          type="success"
          showIcon
          message={
            <Space direction="vertical" style={{ width: "100%" }}>
              <Typography.Text copyable={{ text: shareUrl }}>{shareUrl}</Typography.Text>
              <Input
                size="small"
                readOnly
                value={shareUrl}
                addonAfter={
                  <CopyOutlined
                    onClick={() => {
                      void navigator.clipboard.writeText(shareUrl);
                    }}
                  />
                }
              />
            </Space>
          }
        />
      )}

      {existing.length > 0 && (
        <div className="share-links-history">
          <div className="share-links-title">{t("share.existing")}</div>
          {existing.map((link) => (
            <div key={link.id} className="share-links-row">
              <Typography.Text
                copyable={{ text: `${window.location.origin}/resume-detail/${link.shareUuid}` }}
              >
                {t("share.short", {
                  start: link.startAt ? dayjs(link.startAt).format("YYYY-MM-DD") : "—",
                  end: link.endAt ? dayjs(link.endAt).format("YYYY-MM-DD") : "∞",
                  likes: link.totalLikes,
                  dislikes: link.totalDislikes,
                })}
              </Typography.Text>
            </div>
          ))}
        </div>
      )}
    </Modal>
  );
}
