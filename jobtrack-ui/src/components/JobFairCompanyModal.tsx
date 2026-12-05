import { useEffect, useRef, useState } from "react";
import {
  App as AntdApp,
  Button,
  Form,
  Input,
  Modal,
} from "antd";
import { jobFairApiFor } from "../api/jobFairs";
import type { JobFairCompany, JobFairCompanyInput } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { uuidv4 } from "../utils/uuid";

interface Props {
  open: boolean;
  jobFairId: string;
  editing: JobFairCompany | null;
  /** 管理员代管目标用户时的用户 ID；为空表示本人端。 */
  adminUserId?: string;
  onClose: () => void;
  onSaved: () => void;
}

interface FormValues {
  companyName: string;
  booth: string;
  industry?: string;
  position?: string;
  contact?: string;
  contactPhone?: string;
  remark?: string;
}

/**
 * 招聘会意向企业新增 / 修改弹窗。
 *
 * <p>企业名称与展位必填。每次打开弹窗生成新的 requestId，
 * 通过 X-Request-Id 请求头提交，服务端据此拦截重复提交。</p>
 */
export function JobFairCompanyModal({
  open,
  jobFairId,
  editing,
  adminUserId,
  onClose,
  onSaved,
}: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const api = jobFairApiFor(adminUserId);
  const [form] = Form.useForm<FormValues>();
  const [saving, setSaving] = useState(false);
  const [requestId, setRequestId] = useState<string | null>(null);
  const requestIdRef = useRef<string | null>(null);
  requestIdRef.current = requestId;

  useEffect(() => {
    if (!open) {
      return;
    }
    form.resetFields();
    if (editing) {
      form.setFieldsValue({
        companyName: editing.companyName,
        booth: editing.booth,
        industry: editing.industry,
        position: editing.position,
        contact: editing.contact,
        contactPhone: editing.contactPhone,
        remark: editing.remark,
      });
    }
    // 每次打开窗口生成新的请求标识；关闭后作废。
    setRequestId(uuidv4());
  }, [editing, form, open]);

  const close = () => {
    setRequestId(null);
    form.resetFields();
    onClose();
  };

  const submit = async (values: FormValues) => {
    const current = requestIdRef.current;
    if (!current) {
      message.error(t("jobFair.requestIdMissing"));
      return;
    }
    const input: JobFairCompanyInput = {
      companyName: values.companyName.trim(),
      booth: values.booth.trim(),
      industry: values.industry?.trim() || undefined,
      position: values.position?.trim() || undefined,
      contact: values.contact?.trim() || undefined,
      contactPhone: values.contactPhone?.trim() || undefined,
      remark: values.remark?.trim() || undefined,
    };
    setSaving(true);
    try {
      if (editing) {
        await api.updateCompany(jobFairId, editing.id, input, current);
      } else {
        await api.addCompany(jobFairId, input, current);
      }
      message.success(t("jobFair.detail.companySaved"));
      setRequestId(null);
      onSaved();
      close();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onCancel={close}
      title={editing ? t("jobFair.detail.editCompany") : t("jobFair.detail.addCompany")}
      footer={null}
      width={520}
      destroyOnHidden
    >
      <Form form={form} layout="vertical" onFinish={submit}>
        <div className="form-grid two">
          <Form.Item
            name="companyName"
            label={t("jobFair.detail.companyName")}
            rules={[{
              required: true,
              whitespace: true,
              message: t("jobFair.detail.companyNameRequired"),
            }]}
          >
            <Input maxLength={128} />
          </Form.Item>
          <Form.Item
            name="booth"
            label={t("jobFair.detail.booth")}
            rules={[{
              required: true,
              whitespace: true,
              message: t("jobFair.detail.boothRequired"),
            }]}
          >
            <Input maxLength={64} placeholder="A-031" />
          </Form.Item>
        </div>
        <div className="form-grid two">
          <Form.Item name="industry" label={t("jobFair.detail.industry")}>
            <Input maxLength={64} />
          </Form.Item>
          <Form.Item name="position" label={t("jobFair.detail.position")}>
            <Input maxLength={128} />
          </Form.Item>
        </div>
        <div className="form-grid two">
          <Form.Item name="contact" label={t("jobFair.detail.contact")}>
            <Input maxLength={64} />
          </Form.Item>
          <Form.Item name="contactPhone" label={t("jobFair.detail.contactPhone")}>
            <Input maxLength={64} />
          </Form.Item>
        </div>
        <Form.Item name="remark" label={t("jobFair.detail.remark")}>
          <Input.TextArea rows={3} maxLength={500} showCount />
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
