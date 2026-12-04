import { useEffect, useState } from "react";
import { App as AntdApp, Button, Form, Input, InputNumber, Modal, Select } from "antd";
import { applicationApi } from "../api/applications";
import { configApi } from "../api/config";
import { quickEntryApi } from "../api/quickEntry";
import type { Category, PublicConfig } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { notifyDataChanged } from "../utils/format";
import { CompanyAutoComplete } from "./CompanyAutoComplete";

interface Props {
  open: boolean;
  defaultCategory: Category;
  onClose: () => void;
  onSaved: () => void;
}

interface Values {
  companyName: string;
  link: string;
  category: Category;
  year: number;
  position?: string;
}

function currentYear() {
  return new Date().getFullYear();
}

export function QuickEntryModal({ open, defaultCategory, onClose, onSaved }: Props) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<Values>();
  const [saving, setSaving] = useState(false);
  const [config, setConfig] = useState<PublicConfig | null>(null);

  useEffect(() => {
    if (!open) {
      // 关闭后清除全部表单与配置数据，避免下次打开看到旧内容。
      form.resetFields();
      setConfig(null);
      return;
    }
    form.setFieldValue("category", defaultCategory);
    form.setFieldValue("year", currentYear());
    void configApi.get().then(setConfig).catch(() => setConfig(null));
    // 年度以服务端时间为准，避免本机时钟偏差把跨年度补录归错年度。
    void quickEntryApi
      .defaults()
      .then((defaults) => {
        const year = Number(defaults.serverTime?.slice(0, 4));
        if (Number.isInteger(year) && year > 0) {
          form.setFieldValue("year", year);
        }
      })
      .catch(() => undefined);
  }, [defaultCategory, form, open]);

  /** 先关闭，再清除表单数据。 */
  const close = () => {
    onClose();
    form.resetFields();
    setConfig(null);
  };

  const submit = async (values: Values) => {
    setSaving(true);
    try {
      await applicationApi.create({
        ...values,
        status: "screening",
      });
      message.success(t("quick.success"));
      notifyDataChanged();
      onSaved();
      // 添加成功后先关闭，再清空全部数据。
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
      title={t("quick.title")}
      footer={null}
      width={460}
      className="quick-modal"
    >
      <p className="modal-lead">{t("quick.hint")}</p>
      <Form form={form} layout="vertical" onFinish={submit}>
        <Form.Item
          name="companyName"
          label={t("field.company")}
          rules={[{ required: true, message: t("form.companyRequired") }]}
        >
          <CompanyAutoComplete placeholder={t("form.companyPlaceholder")} />
        </Form.Item>
        <Form.Item
          name="link"
          label={t("field.link")}
          rules={[{ required: true, message: t("form.linkRequired") }]}
        >
          <Input placeholder={t("form.linkPlaceholder")} />
        </Form.Item>
        <div className="form-grid two">
          <Form.Item name="category" label={t("field.category")}>
            <Select
              options={(config?.categories ?? ["spring", "autumn", "internship", "social"]).map(
                (value) => ({ value, label: t(`category.${value}`) }),
              )}
            />
          </Form.Item>
          <Form.Item
            name="year"
            label={t("field.year")}
            rules={[{ required: true, message: t("form.yearRequired") }]}
          >
            <InputNumber min={2000} max={2100} precision={0} style={{ width: "100%" }} />
          </Form.Item>
        </div>
        <Form.Item name="position" label={t("field.position")}>
          <Input placeholder={t("common.optional")} />
        </Form.Item>
        <div className="modal-actions">
          <Button onClick={close}>{t("common.close")}</Button>
          <Button type="primary" htmlType="submit" loading={saving}>
            {t("common.add")}
          </Button>
        </div>
      </Form>
    </Modal>
  );
}
