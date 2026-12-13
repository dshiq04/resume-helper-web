import { useEffect, useState } from "react";
import {
  App as AntdApp,
  Checkbox,
  DatePicker,
  Form,
  Input,
  Modal,
  Segmented,
  Space,
} from "antd";
import type { Dayjs } from "dayjs";
import { collectionApi } from "../api/collections";
import type { ApplicationCollection } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { uuidv4 } from "../utils/uuid";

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

  useEffect(() => {
    if (!open) return;
    // 每次打开生成新的请求 ID；同一次提交被重试时沿用同一个，后端据此拒绝重复。
    setRequestId(uuidv4());
    form.setFieldsValue({
      name: "",
      range: undefined,
      isPublic: true,
      password: "",
      allowComment: true,
      allowAnonymousComment: false,
    });
  }, [form, open]);

  // 弹窗未打开时表单尚未挂载，传入 undefined 避免触发 useForm 未连接警告。
  const isPublic = Form.useWatch("isPublic", open ? form : undefined) ?? true;
  const allowComment = Form.useWatch("allowComment", open ? form : undefined) ?? true;

  /** 关闭弹窗：先通知父组件关闭，再清空表单与请求 ID。 */
  const close = () => {
    onClose();
    form.resetFields();
    setRequestId("");
  };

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
        // 本地墙上时间，避免后端 LocalDateTime 丢弃 Z 后有效期整体偏移。
        startAt: values.range[0].format("YYYY-MM-DDTHH:mm:ss"),
        endAt: values.range[1].format("YYYY-MM-DDTHH:mm:ss"),
        isPublic: values.isPublic,
        password: values.isPublic ? undefined : values.password,
        allowComment: values.allowComment,
        allowAnonymousComment: values.allowComment && values.allowAnonymousComment,
        applicationIds,
        requestId,
      });
      message.success(t("collection.generated"));
      onCreated(collection);
      // 添加成功后先关闭，再清空全部表单内容。
      close();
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
      okText={t("collection.generate")}
      cancelText={t("common.cancel")}
      confirmLoading={submitting}
      onOk={() => void generate()}
      onCancel={close}
      width={600}
    >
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
    </Modal>
  );
}
