import { useEffect, useState } from "react";
import {
  App as AntdApp,
  DatePicker,
  Form,
  Input,
  Modal,
  Radio,
  Select,
  Switch,
} from "antd";
import { MdEditor } from "md-editor-rt";
import "md-editor-rt/lib/style.css";
import dayjs, { type Dayjs } from "dayjs";
import {
  notificationAdminApi,
  type AdminNotification,
  type NotificationInput,
  type NotificationRecipient,
  type NotificationSender,
} from "../api/notifications";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n";
import { useAppSelector } from "../store/hooks";
import { errorMessage } from "../utils/errors";

interface EditorValues {
  title: string;
  enabled: boolean;
  mode: "IMMEDIATE" | "SCHEDULED";
  scheduledAt?: Dayjs;
  senderId?: string;
  recipientType?: "ALL" | "SPECIFIC";
  recipientIds?: string[];
}

interface NotificationEditorModalProps {
  open: boolean;
  editing: AdminNotification | null;
  onCancel: () => void;
  onSubmit: (input: NotificationInput) => Promise<void>;
}

/**
 * 通知发布 / 修改弹窗：使用 md-editor-rt 编辑 Markdown 正文，
 * 插入图片时自动加密上传到 S3 兼容存储并回填图片地址。
 */
export function NotificationEditorModal({
  open,
  editing,
  onCancel,
  onSubmit,
}: NotificationEditorModalProps) {
  const { t, lang } = useI18n();
  const { message } = AntdApp.useApp();
  const { user } = useAuth();
  const themeMode = useAppSelector((state) => state.ui.themeMode);
  const [form] = Form.useForm<EditorValues>();
  const [content, setContent] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [senders, setSenders] = useState<NotificationSender[]>([]);
  const [loadingSenders, setLoadingSenders] = useState(false);
  const [recipients, setRecipients] = useState<NotificationRecipient[]>([]);
  const [loadingRecipients, setLoadingRecipients] = useState(false);
  const mode = Form.useWatch("mode", open ? form : undefined) ?? "IMMEDIATE";
  const recipientType = Form.useWatch("recipientType", open ? form : undefined) ?? "ALL";

  useEffect(() => {
    if (!open) return;
    const initialMode = editing?.mode === "SCHEDULED" ? "SCHEDULED" : "IMMEDIATE";
    form.setFieldsValue({
      title: editing?.title ?? "",
      enabled: editing?.enabled ?? true,
      mode: initialMode,
      scheduledAt: editing?.scheduledAt ? dayjs(editing.scheduledAt) : undefined,
      senderId:
        editing?.senderId ?? editing?.createdBy ?? user?.id ?? undefined,
      recipientType: editing?.recipientType === "SPECIFIC" ? "SPECIFIC" : "ALL",
      recipientIds: editing?.recipientIds ?? [],
    });
    setContent(editing?.content ?? "");
  }, [editing, form, open, user?.id]);

  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    setLoadingSenders(true);
    void notificationAdminApi
      .senders()
      .then((list) => {
        if (!cancelled) setSenders(list);
      })
      .catch((error) => {
        if (!cancelled) message.error(errorMessage(error));
      })
      .finally(() => {
        if (!cancelled) setLoadingSenders(false);
      });
    return () => {
      cancelled = true;
    };
  }, [message, open]);

  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    setLoadingRecipients(true);
    void notificationAdminApi
      .recipients()
      .then((list) => {
        if (!cancelled) setRecipients(list);
      })
      .catch((error) => {
        if (!cancelled) message.error(errorMessage(error));
      })
      .finally(() => {
        if (!cancelled) setLoadingRecipients(false);
      });
    return () => {
      cancelled = true;
    };
  }, [message, open]);

  const searchSenders = async (keyword: string) => {
    try {
      const list = await notificationAdminApi.senders(keyword.trim() || undefined);
      setSenders(list);
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const searchRecipients = async (keyword: string) => {
    try {
      const list = await notificationAdminApi.recipients(keyword.trim() || undefined);
      setRecipients((previous) => {
        const merged = new Map(previous.map((item) => [item.id, item]));
        list.forEach((item) => merged.set(item.id, item));
        return Array.from(merged.values());
      });
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const recipientOptions = (() => {
    const options = recipients.map((recipient) => ({
      value: recipient.id,
      label: `${recipient.displayName || recipient.username}${
        recipient.displayName ? ` (@${recipient.username})` : ""
      }`,
    }));
    // 编辑历史通知时，原指定接收人可能已停用，仍保留可识别标签。
    if (editing?.recipientType === "SPECIFIC" && editing.recipientIds?.length) {
      const known = new Set(options.map((item) => item.value));
      editing.recipientIds.forEach((id) => {
        if (!known.has(id)) {
          options.push({ value: id, label: id });
        }
      });
    }
    return options;
  })();

  const senderOptions = (() => {
    const options = senders.map((sender) => ({
      value: sender.id,
      label: `${sender.displayName || sender.username}${
        sender.displayName ? ` (@${sender.username})` : ""
      }`,
    }));
    const fallbackId = editing?.senderId ?? editing?.createdBy ?? user?.id;
    if (fallbackId && !options.some((item) => item.value === fallbackId)) {
      const fallbackName =
        editing?.senderName ?? editing?.createdByName ?? user?.displayName ?? user?.username ?? fallbackId;
      options.unshift({ value: fallbackId, label: fallbackName });
    }
    return options;
  })();

  const handleUploadImg = async (files: File[], callback: (urls: string[]) => void) => {
    if (!files.length) {
      callback([]);
      return;
    }
    try {
      const uploaded = await Promise.all(
        files.map((file) => notificationAdminApi.uploadImage(file)),
      );
      callback(uploaded.map((item) => item.url));
    } catch (error) {
      message.error(errorMessage(error));
      callback([]);
    }
  };

  const handleOk = async () => {
    try {
      const values = await form.validateFields();
      if (!content.trim()) {
        message.warning(t("notification.contentRequired"));
        return;
      }
      setSubmitting(true);
      await onSubmit({
        title: values.title.trim(),
        content,
        enabled: values.enabled ?? true,
        mode: values.mode,
        senderId: values.senderId || null,
        recipientType: values.recipientType === "SPECIFIC" ? "SPECIFIC" : "ALL",
        recipientIds:
          values.recipientType === "SPECIFIC" ? values.recipientIds ?? [] : [],
        scheduledAt:
          values.mode === "SCHEDULED" && values.scheduledAt
            ? values.scheduledAt.second(0).millisecond(0).format("YYYY-MM-DDTHH:mm:ss")
            : null,
      });
    } catch (error) {
      // 表单校验失败由 Ant Design 展示字段提示，接口错误由父组件统一提示。
      if (error && typeof error === "object" && "errorFields" in error) {
        return;
      }
    } finally {
      setSubmitting(false);
    }
  };

  const publishedScheduledOriginal =
    editing?.mode === "SCHEDULED" &&
    editing?.status === "PUBLISHED" &&
    Boolean(editing?.scheduledAt);

  return (
    <Modal
      open={open}
      title={editing ? t("notification.editTitle") : t("notification.createTitle")}
      onCancel={onCancel}
      onOk={() => void handleOk()}
      okText={editing ? t("common.save") : t("notification.publish")}
      cancelText={t("common.cancel")}
      confirmLoading={submitting}
      width={980}
      style={{ top: 24 }}
      destroyOnHidden
      maskClosable={false}
      className="notification-editor-modal"
    >
      <Form
        form={form}
        layout="vertical"
        requiredMark={false}
        initialValues={{ enabled: true, mode: "IMMEDIATE" }}
      >
        <Form.Item
          name="title"
          label={t("notification.name")}
          rules={[
            { required: true, message: t("notification.nameRequired") },
            { max: 255, message: t("notification.nameTooLong") },
          ]}
        >
          <Input
            maxLength={255}
            showCount
            placeholder={t("notification.namePlaceholder")}
          />
        </Form.Item>
        <div className="notification-editor-row">
          <Form.Item
            name="senderId"
            label={t("notification.sender")}
            rules={[{ required: true, message: t("notification.senderRequired") }]}
          >
            <Select
              showSearch
              allowClear={false}
              loading={loadingSenders}
              placeholder={t("notification.senderPlaceholder")}
              optionFilterProp="label"
              filterOption={false}
              onSearch={(value) => void searchSenders(value)}
              options={senderOptions}
              style={{ width: 280 }}
            />
          </Form.Item>
          <Form.Item
            name="recipientType"
            label={t("notification.recipientType")}
            rules={[{ required: true, message: t("notification.recipientTypeRequired") }]}
          >
            <Radio.Group optionType="button" buttonStyle="solid">
              <Radio.Button value="ALL">{t("notification.recipientAll")}</Radio.Button>
              <Radio.Button value="SPECIFIC">{t("notification.recipientSpecific")}</Radio.Button>
            </Radio.Group>
          </Form.Item>
          {recipientType === "SPECIFIC" && (
            <Form.Item
              name="recipientIds"
              label={t("notification.recipients")}
              rules={[
                {
                  required: true,
                  validator: (_, value?: string[]) => {
                    if (value && value.length > 0) return Promise.resolve();
                    return Promise.reject(new Error(t("notification.recipientsRequired")));
                  },
                },
              ]}
            >
              <Select
                mode="multiple"
                showSearch
                allowClear
                loading={loadingRecipients}
                placeholder={t("notification.recipientsPlaceholder")}
                optionFilterProp="label"
                filterOption={false}
                onSearch={(value) => void searchRecipients(value)}
                options={recipientOptions}
                style={{ width: 340 }}
                maxTagCount="responsive"
              />
            </Form.Item>
          )}
          <Form.Item
            name="mode"
            label={t("notification.mode")}
            rules={[{ required: true, message: t("notification.modeRequired") }]}
          >
            <Radio.Group optionType="button" buttonStyle="solid">
              <Radio.Button value="IMMEDIATE">{t("notification.modeImmediate")}</Radio.Button>
              <Radio.Button value="SCHEDULED">{t("notification.modeScheduled")}</Radio.Button>
            </Radio.Group>
          </Form.Item>
          {mode === "SCHEDULED" && (
            <Form.Item
              name="scheduledAt"
              label={t("notification.scheduledAt")}
              dependencies={["mode"]}
              rules={[
                { required: true, message: t("notification.scheduledAtRequired") },
                {
                  validator: (_, value?: Dayjs) => {
                    if (!value) return Promise.resolve();
                    const unchangedPublished =
                      publishedScheduledOriginal &&
                      editing?.scheduledAt &&
                      value.isSame(dayjs(editing.scheduledAt), "second");
                    if (unchangedPublished || value.isAfter(dayjs())) {
                      return Promise.resolve();
                    }
                    return Promise.reject(new Error(t("notification.scheduledAtFuture")));
                  },
                },
              ]}
            >
              <DatePicker
                showTime
                style={{ width: "100%" }}
                format="YYYY-MM-DD HH:mm:ss"
                disabledDate={(current) => Boolean(current && current.endOf("day").isBefore(dayjs()))}
              />
            </Form.Item>
          )}
          <Form.Item
            name="enabled"
            label={t("notification.enabledColumn")}
            valuePropName="checked"
          >
            <Switch
              checkedChildren={t("notification.enabled")}
              unCheckedChildren={t("notification.disabled")}
            />
          </Form.Item>
        </div>
        <Form.Item
          label={t("notification.content")}
          required
          style={{ marginBottom: 0 }}
        >
          <MdEditor
            id="notification-editor"
            value={content}
            onChange={setContent}
            theme={themeMode === "dark" ? "dark" : "light"}
            language={lang}
            style={{ height: 460 }}
            preview
            onUploadImg={(files, callback) => void handleUploadImg(files, callback)}
            placeholder={t("notification.contentPlaceholder")}
          />
          <p className="setting-hint notification-upload-hint">
            {t("notification.imageHint")}
          </p>
        </Form.Item>
      </Form>
    </Modal>
  );
}
