import { useEffect, useRef, useState } from "react";
import {
  App as AntdApp,
  Button,
  Cascader,
  DatePicker,
  Drawer,
  Form,
  Input,
  InputNumber,
} from "antd";
import dayjs, { type Dayjs } from "dayjs";
import { jobFairApiFor } from "../api/jobFairs";
import type { JobFair } from "../api/types";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { regionCodes, regionNames, regionOptions } from "../utils/jobFairRegions";
import { uuidv4 } from "../utils/uuid";

interface Props {
  open: boolean;
  /** 传入招聘会时进入修改模式；为空表示新增。 */
  editing?: JobFair | null;
  /** 管理员代管目标用户时的用户 ID；为空表示本人端。 */
  adminUserId?: string;
  onClose: () => void;
  onSaved: () => void;
}

interface FormValues {
  name: string;
  location: string[];
  address: string;
  expectedCompanyCount?: number;
  range: [Dayjs, Dayjs];
  remarks?: string;
}

/**
 * 新增 / 修改招聘会抽屉。
 *
 * <p>从右侧滑出；名称、省市区、详细地点与起止时间为必填。
 * 打开抽屉时生成一个 requestId，通过 X-Request-Id 请求头随表单提交，
 * 关闭后作废，下一次打开重新生成。修改模式会回填已有数据，后端仅允许
 * 「未开始」状态修改。</p>
 */
export function JobFairFormDrawer({
  open,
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
        name: editing.name,
        location: regionCodes(editing.province, editing.city, editing.district) ?? [],
        address: editing.address,
        expectedCompanyCount: editing.expectedCompanyCount ?? undefined,
        range: [dayjs(editing.startAt), dayjs(editing.endAt)],
        remarks: editing.remarks,
      });
    }
    // 每次打开窗口生成新的请求标识；提交成功后由 close 作废。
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
    setSaving(true);
    try {
      const location = regionNames(values.location);
      const [start, end] = values.range;
      const input = {
        name: values.name.trim(),
        province: location.province,
        city: location.city,
        district: location.district,
        address: values.address.trim(),
        expectedCompanyCount: values.expectedCompanyCount ?? null,
        startAt: start.format("YYYY-MM-DDTHH:mm:ss"),
        endAt: end.format("YYYY-MM-DDTHH:mm:ss"),
        remarks: values.remarks?.trim() || undefined,
      };
      if (editing) {
        await api.update(editing.id, input, current);
      } else {
        await api.create(input, current);
      }
      message.success(t("jobFair.saved"));
      // 提交成功后 UUID 已消费，作废防止误用。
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
    <Drawer
      open={open}
      onClose={close}
      width={540}
      title={editing ? t("jobFair.form.editTitle") : t("jobFair.form.createTitle")}
      className="record-drawer"
      footer={
        <div className="drawer-footer">
          <Button onClick={close}>{t("common.cancel")}</Button>
          <Button type="primary" loading={saving} onClick={() => form.submit()}>
            {t("common.save")}
          </Button>
        </div>
      }
    >
      <Form form={form} layout="vertical" autoComplete="off" onFinish={submit}>
        <div className="form-section-label">{t("jobFair.form.basic")}</div>
        <Form.Item
          name="name"
          label={t("jobFair.form.name")}
          rules={[{ required: true, whitespace: true, message: t("jobFair.form.nameRequired") }]}
        >
          <Input maxLength={128} placeholder={t("jobFair.form.namePlaceholder")} />
        </Form.Item>
        <Form.Item
          name="location"
          label={t("jobFair.form.location")}
          rules={[{ required: true, message: t("jobFair.form.locationRequired") }]}
        >
          <Cascader
            options={regionOptions}
            placeholder={t("jobFair.form.locationPlaceholder")}
            showSearch
            changeOnSelect={false}
          />
        </Form.Item>
        <Form.Item
          name="address"
          label={t("jobFair.form.address")}
          rules={[{ required: true, whitespace: true, message: t("jobFair.form.addressRequired") }]}
        >
          <Input
            maxLength={255}
            placeholder={t("jobFair.form.addressPlaceholder")}
            // 关闭浏览器的地址自动填充：name 不暴露 address 语义，并用 new-password
            // 绕过 Chrome 对 autocomplete="off" 的忽略（纯文本字段不会触发密码生成）。
            name="jobFairVenue"
            autoComplete="new-password"
            data-form-type="other"
            data-lpignore="true"
          />
        </Form.Item>
        <Form.Item
          name="range"
          label={t("jobFair.form.timeRange")}
          rules={[
            { required: true, message: t("jobFair.form.timeRequired") },
            {
              validator(_, value) {
                if (!value || !value[0] || !value[1]) {
                  return Promise.reject(new Error(t("jobFair.form.timeRequired")));
                }
                if (value[1].isAfter(value[0])) {
                  return Promise.resolve();
                }
                return Promise.reject(new Error(t("jobFair.form.endAfterStart")));
              },
            },
          ]}
        >
          <DatePicker.RangePicker
            showTime
            style={{ width: "100%" }}
            format="YYYY-MM-DD HH:mm"
          />
        </Form.Item>

        <div className="form-section-label">{t("jobFair.form.extra")}</div>
        <Form.Item name="expectedCompanyCount" label={t("jobFair.form.expected")}>
          <InputNumber
            min={0}
            max={1_000_000}
            precision={0}
            style={{ width: "100%" }}
            placeholder={t("jobFair.form.expectedPlaceholder")}
          />
        </Form.Item>
        <Form.Item name="remarks" label={t("jobFair.form.remarks")}>
          <Input.TextArea
            rows={3}
            maxLength={1000}
            showCount
            placeholder={t("jobFair.form.remarksPlaceholder")}
          />
        </Form.Item>
      </Form>
    </Drawer>
  );
}
