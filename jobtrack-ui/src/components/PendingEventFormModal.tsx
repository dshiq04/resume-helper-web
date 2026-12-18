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
import { adminApi } from "../api/admin";
import { pendingEventApi } from "../api/dashboard";
import type { PendingEvent, PendingEventType } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { notifyDataChanged } from "../utils/format";
import { uuidv4 } from "../utils/uuid";
import {
  ApplicationSuggestAutoComplete,
  type SelectedApplication,
} from "./ApplicationSuggestAutoComplete";

interface Props {
  open: boolean;
  editing: PendingEvent | null;
  defaultType?: PendingEventType;
  onClose: () => void;
  onSaved: () => void;
  /** 管理员代指定用户操作时，新增/修改使用目标用户接口。 */
  adminUserId?: string;
}

interface FormValues {
  companyName: string;
  eventType: PendingEventType;
  /** 起止时间范围：RangePicker 的 [起始, 终止]。 */
  range: [Dayjs, Dayjs];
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
  adminUserId,
}: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<FormValues>();
  const [saving, setSaving] = useState(false);
  // 类型为面试时，链接字段作为面试地点（链接）展示。
  const eventType = Form.useWatch("eventType", open ? form : undefined);
  const isInterview = eventType === "interview";
  // 公司搜索选中的投递记录：提交时携带编号，纯手工输入时为 null。
  const [linkedApplication, setLinkedApplication] = useState<SelectedApplication | null>(null);
  // 新增窗口每次打开都生成新的 UUID，关闭作废（置回 null）。
  const [requestId, setRequestId] = useState<string | null>(null);
  const requestIdRef = useRef<string | null>(null);
  requestIdRef.current = requestId;

  useEffect(() => {
    if (!open) return;
    setLinkedApplication(null);
    if (editing) {
      form.setFieldsValue({
        companyName: editing.companyName,
        eventType: editing.eventType,
        range: [dayjs(editing.startAt), dayjs(editing.endAt)],
        link: editing.link,
        notes: editing.notes,
      });
      // 编辑已关联投递的事项：恢复关联，保存时继续携带编号。
      if (editing.applicationId) {
        setLinkedApplication({
          id: editing.applicationId,
          companyName: editing.companyName,
          link: editing.link,
        });
      }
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
    setLinkedApplication(null);
    form.resetFields();
    onClose();
  };

  /** 选中联想项：记录编号随表单提交；链接为空时用该投递的链接预填。 */
  const handleApplicationSelect = (selected: SelectedApplication | null) => {
    setLinkedApplication(selected);
    if (selected) {
      const current = form.getFieldValue("link");
      if (!current || !String(current).trim()) {
        form.setFieldsValue({ link: selected.link });
      }
    }
  };

  const submit = async (values: FormValues) => {
    setSaving(true);
    try {
      const [start, end] = values.range;
      const payload = {
        // 显式提交编号或 null：null 表示解除关联（例如手工修改了公司名），
        // 后端据此清空关联，避免名称与关联投递不一致。
        applicationId: linkedApplication?.id ?? null,
        companyName: values.companyName.trim(),
        eventType: values.eventType,
        startAt: start.format("YYYY-MM-DDTHH:mm:ss"),
        endAt: end.format("YYYY-MM-DDTHH:mm:ss"),
        link: values.link.trim(),
        notes: values.notes?.trim() || undefined,
      };
      let saved: PendingEvent | null = null;
      if (editing) {
        // 修改不使用 requestId。
        saved = adminUserId
          ? await adminApi.updateUserPendingEvent(adminUserId, editing.id, payload)
          : await pendingEventApi.update(editing.id, payload);
      } else {
        const current = requestIdRef.current;
        if (!current) {
          message.error(t("board.requestIdMissing"));
          return;
        }
        saved = adminUserId
          ? await adminApi.createUserPendingEvent(adminUserId, payload, current)
          : await pendingEventApi.create(payload, current);
        // 提交成功后 UUID 已消费，作废防止误用。
        setRequestId(null);
      }
      // 搜索选中的投递且类型为笔试/面试时，后端已同步修改投递状态，额外提示。
      if (saved?.applicationSynced) {
        message.success(t("board.savedAndSynced"));
      } else {
        message.success(t("board.saved"));
      }
      if (!adminUserId) {
        notifyDataChanged();
      }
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
        <Form.Item
          name="companyName"
          label={t("field.company")}
          rules={[{ required: true, whitespace: true, message: t("form.companyRequired") }]}
        >
          <ApplicationSuggestAutoComplete
            placeholder={t("form.companyPlaceholder")}
            onApplicationSelect={handleApplicationSelect}
            selectedCompanyName={linkedApplication?.companyName ?? null}
            adminUserId={adminUserId}
          />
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
            label={isInterview ? t("board.interviewLocationLink") : t("board.link")}
            rules={[{
              required: true,
              whitespace: true,
              message: isInterview ? t("board.interviewLinkRequired") : t("board.linkRequired"),
            }]}
          >
            <Input
              placeholder={isInterview
                ? t("board.interviewLocationPlaceholder")
                : t("form.linkPlaceholder")}
            />
          </Form.Item>
        </div>
        <Form.Item
          name="range"
          label={t("board.range")}
          rules={[
            { required: true, message: t("board.rangeRequired") },
            {
              validator(_, value) {
                if (!value || !value[0] || !value[1]) {
                  return Promise.reject(new Error(t("board.rangeRequired")));
                }
                if (value[1].isAfter(value[0])) {
                  return Promise.resolve();
                }
                return Promise.reject(new Error(t("board.endAfterStart")));
              },
            },
          ]}
        >
          <DatePicker.RangePicker showTime style={{ width: "100%" }} format="YYYY-MM-DD HH:mm" />
        </Form.Item>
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
