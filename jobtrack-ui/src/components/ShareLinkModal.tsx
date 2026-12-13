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
import { shareApi, sharePageUrl, type ShareLinkInput } from "../api/share";
import type { Application, ShareLink } from "../api/types";
import { useI18n } from "../i18n";
import { copyText } from "../utils/clientInfo";
import { errorMessage } from "../utils/errors";
import { uuidv4 } from "../utils/uuid";

interface FormValues {
  range: [Dayjs, Dayjs] | null;
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/**
 * 生成只读分享链接弹窗：
 * 限时（起止时间范围）、公开可见、是否支持评论 / 匿名评论。
 *
 * <p>关闭弹窗时先关闭，再清空表单与已生成链接，再次打开重新填写。</p>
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
  const [requestId, setRequestId] = useState("");

  useEffect(() => {
    if (!open || !application) return;
    // 每次打开弹窗生成新的请求 ID；失败重试沿用同一个，成功后换新。
    setRequestId(uuidv4());
    void shareApi
      .list(application.id)
      .then((result) => setLinks(result))
      .catch(() => setLinks([]));
  }, [application, open]);

  const shareUrl = created ? sharePageUrl(created.shareUuid) : "";

  /** 关闭弹窗：先通知父组件关闭，再清空表单、请求 ID 与已生成链接。 */
  const close = () => {
    onClose();
    form.resetFields();
    setCreated(null);
    setLinks([]);
    setRequestId("");
  };

  const generate = async () => {
    if (!requestId) {
      message.error(t("collection.requestMissing"));
      return;
    }
    setSubmitting(true);
    try {
      const values = await form.validateFields();
      const input: ShareLinkInput = {
        requestId,
        // 发送本地墙上时间：后端用 LocalDateTime 保存，转成 UTC 会整体偏移 8 小时。
        startAt: values.range?.[0]
          ? values.range[0].startOf("day").format("YYYY-MM-DDTHH:mm:ss")
          : null,
        endAt: values.range?.[1]
          ? values.range[1].endOf("day").format("YYYY-MM-DDTHH:mm:ss")
          : null,
        isPublic: values.isPublic,
        // 公开链接不需要密码；未公开时必须填写（表单层已校验）。
        password: values.isPublic ? undefined : values.password,
        allowComment: values.allowComment,
        allowAnonymousComment: values.allowAnonymousComment,
      };
      const link = await shareApi.create(application.id, input);
      setCreated(link);
      setLinks((previous) => [link, ...previous]);
      // 成功后再准备一个新的请求 ID，便于继续生成下一条链接。
      setRequestId(uuidv4());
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
      onCancel={close}
      width={560}
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{
          range: null,
          isPublic: true,
          password: "",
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
          <Form.Item
            noStyle
            shouldUpdate={(previous, next) => previous.isPublic !== next.isPublic}
          >
            {() => !form.getFieldValue("isPublic") && (
              <Form.Item
                name="password"
                label={t("share.password")}
                extra={t("share.passwordHint")}
                rules={[
                  { required: true, whitespace: true, message: t("share.passwordRequired") },
                  { max: 6, message: t("share.passwordMax") },
                ]}
                style={{ marginBottom: 8 }}
              >
                <Input.Password
                  maxLength={6}
                  placeholder={t("share.passwordPlaceholder")}
                  autoComplete="new-password"
                />
              </Form.Item>
            )}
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
              {!created.isPublic && created.password && (
                <Typography.Text type="secondary">
                  {t("share.password")}: <strong>{created.password}</strong>
                </Typography.Text>
              )}
              <Input
                size="small"
                readOnly
                value={shareUrl}
                addonAfter={
                  <CopyOutlined
                    onClick={() => {
                      void copyText(shareUrl);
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
              <Typography.Text copyable={{ text: sharePageUrl(link.shareUuid) }}>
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
