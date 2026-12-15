import { useEffect, useState } from "react";
import {
  Alert,
  App as AntdApp,
  Button,
  Checkbox,
  DatePicker,
  Form,
  Input,
  Modal,
  Space,
  Spin,
  Typography,
} from "antd";
import { CopyOutlined, LinkOutlined } from "@ant-design/icons";
import type { Dayjs } from "dayjs";
import { shareApi, sharePageUrl, type ShareLinkInput } from "../api/share";
import type { Application, ShareLink } from "../api/types";
import { useI18n } from "../i18n";
import { copyText } from "../utils/clientInfo";
import { errorMessage } from "../utils/errors";
import { openExternalLink } from "../utils/format";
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
 * <p>一个投递条目只能生成一条链接：打开弹窗时先查询该投递是否已有分享链接，
 * 已有则只展示现有链接与提示，不再显示生成表单；没有才允许填写并生成。</p>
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
  const [linksLoaded, setLinksLoaded] = useState(false);
  const [requestId, setRequestId] = useState("");

  useEffect(() => {
    if (!open || !application) return;
    // 每次打开弹窗生成新的请求 ID；失败重试沿用同一个，成功后换新。
    setRequestId(uuidv4());
    setLinksLoaded(false);
    void shareApi
      .list(application.id)
      .then((result) => setLinks(result))
      .catch(() => setLinks([]))
      .finally(() => setLinksLoaded(true));
  }, [application, open]);

  const existingLink = created ?? links[0] ?? null;
  const hasExisting = linksLoaded && existingLink !== null;
  const canCreate = linksLoaded && !hasExisting;
  const shareUrl = existingLink ? sharePageUrl(existingLink.shareUuid) : "";

  /** 关闭弹窗：先通知父组件关闭，再清空表单、请求 ID 与已生成链接。 */
  const close = () => {
    onClose();
    form.resetFields();
    setCreated(null);
    setLinks([]);
    setLinksLoaded(false);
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
      const link = await shareApi.create(application.id, input, requestId);
      setCreated(link);
      setLinks([link]);
      setLinksLoaded(true);
      setRequestId("");
      message.success(t("share.generated"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open={open}
      title={t("share.title")}
      onCancel={close}
      width={560}
      footer={
        <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
          {existingLink && (
            <Button
              icon={<LinkOutlined />}
              onClick={() => openExternalLink(shareUrl)}
            >
              {t("detail.open")}
            </Button>
          )}
          {canCreate ? (
            <>
              <Button onClick={close}>{t("common.close")}</Button>
              <Button
                type="primary"
                loading={submitting}
                onClick={() => void generate()}
              >
                {t("share.generate")}
              </Button>
            </>
          ) : (
            <Button onClick={close}>{t("common.close")}</Button>
          )}
        </div>
      }
    >
      {!linksLoaded && (
        <div style={{ display: "grid", placeItems: "center", padding: "32px 0" }}>
          <Spin />
        </div>
      )}

      <Form
        form={form}
        layout="vertical"
        style={{ display: canCreate ? undefined : "none" }}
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

      {existingLink && (
        <Alert
          style={{ marginTop: canCreate ? 16 : 0 }}
          type={created ? "success" : "info"}
          showIcon
          message={
            <Space direction="vertical" style={{ width: "100%" }}>
              {!created && (
                <>
                  <Typography.Text strong>{t("share.onePerApplication")}</Typography.Text>
                  <Typography.Text type="secondary">{t("share.existingHint")}</Typography.Text>
                </>
              )}
              {created && <Typography.Text>{t("share.generated")}</Typography.Text>}
              <Typography.Text copyable={{ text: shareUrl }}>{shareUrl}</Typography.Text>
              {!existingLink.isPublic && existingLink.password && (
                <Typography.Text type="secondary">
                  {t("share.password")}: <strong>{existingLink.password}</strong>
                </Typography.Text>
              )}
              {!existingLink.enabled && (
                <Typography.Text type="secondary">{t("share.manage.closedTag")}</Typography.Text>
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
    </Modal>
  );
}
