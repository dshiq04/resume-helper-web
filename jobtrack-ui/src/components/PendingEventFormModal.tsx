import { useEffect, useRef, useState } from "react";
import {
  App as AntdApp,
  Button,
  DatePicker,
  Form,
  Input,
  Modal,
  Select,
} from "antd";
import dayjs, { type Dayjs } from "dayjs";
import { pendingEventApi } from "../api/dashboard";
import type { PendingEvent, PendingEventType } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { notifyDataChanged } from "../utils/format";
import { uuidv4 } from "../utils/uuid";

interface Props {
  open: boolean;
  editing: PendingEvent | null;
  defaultType?: PendingEventType;
  onClose: () => void;
  onSaved: () => void;
}

interface FormValues {
  companyName: string;
  eventType: PendingEventType;
  startAt: Dayjs;
  endAt: Dayjs;
  link: string;
  notes?: string;
}

/**
 * 待处理事项新增 / 修改表单。
 *
 * <p>新增时在打开窗口的瞬间生成一个 UUID（requestId）：
 * 提交成功后随表单一并写入数据库唯一索引，用于拦截连续提交；
 * 直接关闭窗口不提交时，该 UUID 随即作废，下次打开重新生成。</p>
 */
export function PendingEventFormModal({
  open,
  editing,
  defaultType,
  onClose,
  onSaved,
}: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<FormValues>();
  const [saving, setSaving] = useState(false);
  // 新增窗口每次打开都生成新的 UUID，关闭作废（置回 null）。
  const [requestId, setRequestId] = useState<string | null>(null);
  const requestIdRef = useRef<string | null>(null);
  requestIdRef.current = requestId;

  useEffect(() => {
    if (!open) return;
    if (editing) {
      form.setFieldsValue({
        companyName: editing.companyName,
        eventType: editing.eventType,
        startAt: dayjs(editing.startAt),
        endAt: dayjs(editing.endAt),
        link: editing.link,
        notes: editing.notes,
      });
    } else {
      form.resetFields();
      form.setFieldsValue({
        eventType: defaultType ?? "pending",
      });
      // 新增：生成唯一 UUID，作为数据库唯一索引防止连续插入。
      setRequestId(uuidv4());
    }
  }, [defaultType, editing, form, open]);

  const close = () => {
    // 关闭添加窗口：UUID 自动作废，避免遗留半提交状态。
    setRequestId(null);
    form.resetFields();
    onClose();
  };

  const submit = async (values: FormValues) => {
    setSaving(true);
    try {
      const payload = {
        companyName: values.companyName.trim(),
        eventType: values.eventType,
        startAt: values.startAt.format("YYYY-MM-DDTHH:mm:ss"),
        endAt: values.endAt.format("YYYY-MM-DDTHH:mm:ss"),
        link: values.link.trim(),
        notes: values.notes?.trim() || undefined,
      };
      if (editing) {
        // 修改不使用 requestId。
        await pendingEventApi.update(editing.id, payload);
      } else {
        const current = requestIdRef.current;
        if (!current) {
          message.error(t("board.requestIdMissing"));
          return;
        }
        await pendingEventApi.create({ ...payload, requestId: current });
        // 提交成功后 UUID 已消费，作废防止误用。
        setRequestId(null);
      }
      message.success(t("board.saved"));
      notifyDataChanged();
      onSaved();
      close();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  const typeOptions = (["pending", "written", "interview"] as PendingEventType[]).map(
    (value) => ({ value, label: t(`board.type.${value}`) }),
  );

  return (
    <Modal
      open={open}
      onCancel={close}
      title={editing ? t("board.editEvent") : t("board.addEvent")}
      footer={null}
      width={480}
      className="pending-event-modal"
      destroyOnHidden
    >
      <Form form={form} layout="vertical" onFinish={submit}>
        <Form.Item name="requestId" hidden>
          <Input />
        </Form.Item>
        <Form.Item
          name="companyName"
          label={t("field.company")}
          rules={[{ required: true, whitespace: true, message: t("form.companyRequired") }]}
        >
          <Input placeholder={t("form.companyPlaceholder")} />
        </Form.Item>
        <div className="form-grid two">
          <Form.Item
            name="eventType"
            label={t("board.eventType")}
            rules={[{ required: true, message: t("board.typeRequired") }]}
          >
            <Select options={typeOptions} />
          </Form.Item>
          <Form.Item
            name="link"
            label={t("field.link")}
            rules={[{ required: true, whitespace: true, message: t("form.linkRequired") }]}
          >
            <Input placeholder={t("form.linkPlaceholder")} />
          </Form.Item>
        </div>
        <div className="form-grid two">
          <Form.Item
            name="startAt"
            label={t("board.startAt")}
            rules={[{ required: true, message: t("board.startRequired") }]}
          >
            <DatePicker showTime style={{ width: "100%" }} format="YYYY-MM-DD HH:mm" />
          </Form.Item>
          <Form.Item
            name="endAt"
            label={t("board.endAt")}
            dependencies={["startAt"]}
            rules={[
              { required: true, message: t("board.endRequired") },
              ({ getFieldValue }) => ({
                validator(_, value) {
                  const start = getFieldValue("startAt");
                  if (!value || !start || value.isAfter(start)) {
                    return Promise.resolve();
                  }
                  return Promise.reject(new Error(t("board.endAfterStart")));
                },
              }),
            ]}
          >
            <DatePicker showTime style={{ width: "100%" }} format="YYYY-MM-DD HH:mm" />
          </Form.Item>
        </div>
        <Form.Item name="notes" label={t("field.notes")}>
          <Input.TextArea rows={3} maxLength={2000} showCount placeholder={t("common.optional")} />
        </Form.Item>
        <div className="modal-actions">
          <Button onClick={close}>{t("common.cancel")}</Button>
          <Button type="primary" htmlType="submit" loading={saving}>
            {t("common.save")}
          </Button>
        </div>
      </Form>
    </Modal>
  );
}
