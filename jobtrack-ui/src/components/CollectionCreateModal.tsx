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
  Segmented,
  Space,
  Typography,
} from "antd";
import type { Dayjs } from "dayjs";
import { collectionApi } from "../api/collections";
import { sharePageUrl } from "../api/share";
import type { ApplicationCollection } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

interface FormValues {
  name: string;
  range: [Dayjs, Dayjs];
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/**
 * 生成投递集弹窗：名称、有效期、公开方式（滑块）、访问密码（明文）必填；
 * 下方配置评论与匿名评论。请求携带前端随机 UUID，用于后端识别二次请求。
 */
export function CollectionCreateModal({
  open,
  applicationIds,
  onClose,
  onCreated,
}: {
  open: boolean;
  applicationIds: string[];
  onClose: () => void;
  onCreated: (collection: ApplicationCollection) => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<FormValues>();
  const [submitting, setSubmitting] = useState(false);
  const [requestId, setRequestId] = useState("");
  const [created, setCreated] = useState<ApplicationCollection | null>(null);

  useEffect(() => {
    if (!open) return;
    // 每次打开生成新的请求 ID；同一次提交被重试时沿用同一个，后端据此拒绝重复。
    setRequestId(crypto.randomUUID());
    setCreated(null);
    form.setFieldsValue({
      name: "",
      range: undefined,
      isPublic: true,
      password: "",
      allowComment: true,
      allowAnonymousComment: false,
    });
  }, [form, open]);

  const isPublic = Form.useWatch("isPublic", form) ?? true;
  const allowComment = Form.useWatch("allowComment", form) ?? true;

  const shareUrl = created?.shareUuid ? sharePageUrl(created.shareUuid) : "";

  const generate = async () => {
    if (applicationIds.length < 2) {
      message.warning(t("collection.minSelection"));
      return;
    }
    if (!requestId) {
      message.error(t("collection.requestMissing"));
      return;
    }
    setSubmitting(true);
    try {
      const values = await form.validateFields();
      const collection = await collectionApi.create({
        name: values.name.trim(),
        startAt: values.range[0].toISOString(),
        endAt: values.range[1].toISOString(),
        isPublic: values.isPublic,
        password: values.isPublic ? undefined : values.password,
        allowComment: values.allowComment,
        allowAnonymousComment: values.allowComment && values.allowAnonymousComment,
        applicationIds,
        requestId,
      });
      setCreated(collection);
      message.success(t("collection.generated"));
      onCreated(collection);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open={open}
      title={t("collection.createTitle")}
      okText={created ? t("common.close") : t("collection.generate")}
      cancelText={t("common.cancel")}
      confirmLoading={submitting}
      onOk={() => {
        if (created) {
          onClose();
          return;
        }
        void generate();
      }}
      onCancel={onClose}
      width={600}
    >
      {created ? (
        <Alert
          type="success"
          showIcon
          message={
            <Space direction="vertical" size={8} style={{ width: "100%" }}>
              <span>{t("collection.createdHint")}</span>
              <Typography.Text copyable={{ text: shareUrl }}>{shareUrl}</Typography.Text>
              {!created.isPublic && created.password && (
                <Typography.Text type="secondary">
                  {t("share.password")}: <strong>{created.password}</strong>
                </Typography.Text>
              )}
              <Button
                type="link"
                style={{ padding: 0 }}
                onClick={() => window.open(shareUrl, "_blank")}
              >
                {t("collection.preview")}
              </Button>
            </Space>
          }
        />
      ) : (
        <Form
          form={form}
          layout="vertical"
          initialValues={{
            name: "",
            isPublic: true,
            password: "",
            allowComment: true,
            allowAnonymousComment: false,
          }}
        >
          <Form.Item
            name="name"
            label={t("collection.name")}
            rules={[
              { required: true, whitespace: true, message: t("collection.nameRequired") },
              { max: 128, message: t("collection.nameTooLong") },
            ]}
          >
            <Input maxLength={128} placeholder={t("collection.namePlaceholder")} />
          </Form.Item>

          <Form.Item
            name="range"
            label={t("collection.range")}
            rules={[{ required: true, message: t("collection.rangeRequired") }]}
          >
            <DatePicker.RangePicker
              showTime
              style={{ width: "100%" }}
              placeholder={[t("share.startAt"), t("share.endAt")]}
            />
          </Form.Item>

          <Form.Item
            name="isPublic"
            label={t("collection.visibility")}
            required
            getValueProps={(value) => ({ value: value ? "public" : "private" })}
            normalize={(value) => value === "public"}
          >
            <Segmented
              block
              options={[
                { label: t("collection.public"), value: "public" },
                { label: t("collection.private"), value: "private" },
              ]}
            />
          </Form.Item>

          {!isPublic && (
            <Form.Item
              name="password"
              label={t("share.password")}
              extra={t("share.passwordHint")}
              rules={[
                { required: true, whitespace: true, message: t("share.passwordRequired") },
                { max: 6, message: t("share.passwordMax") },
              ]}
            >
              {/* 非公开密码按需求明文显示。 */}
              <Input
                maxLength={6}
                placeholder={t("share.passwordPlaceholder")}
                autoComplete="off"
              />
            </Form.Item>
          )}

          <Form.Item label={t("share.manage.comments")}>
            <Space direction="vertical" size={8}>
              <Form.Item name="allowComment" valuePropName="checked" noStyle>
                <Checkbox>{t("share.allowComment")}</Checkbox>
              </Form.Item>
              <Form.Item name="allowAnonymousComment" valuePropName="checked" noStyle>
                <Checkbox disabled={!allowComment}>
                  {t("share.allowAnonymousComment")}
                </Checkbox>
              </Form.Item>
            </Space>
          </Form.Item>
        </Form>
      )}
    </Modal>
  );
}
