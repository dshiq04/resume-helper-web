import { useEffect, useRef, useState } from "react";
import { App as AntdApp, Button, Form, Input, Modal, Table } from "antd";
import { DeleteOutlined, PlusOutlined } from "@ant-design/icons";
import { jobFairApiFor } from "../api/jobFairs";
import type { JobFairCompany, JobFairCompanyInput, JobFairPositionInput } from "../api/types";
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
  positions?: JobFairPositionInput[];
  contact?: string;
  contactPhone?: string;
  remark?: string;
}

/** Form.List 提供的行描述，Table 直接以它为数据源。 */
interface PositionField {
  key: number;
  name: number;
}

/**
 * 招聘会意向企业新增 / 修改弹窗。
 *
 * <p>企业名称与展位必填；意向岗位以 antd Table 维护，一个企业可以添加多行
 * 「岗位-工作地点-薪资」。每次打开弹窗生成新的 requestId，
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
      const positions = editing.positions?.length
        ? editing.positions.map((item) => ({
            position: item.position,
            location: item.location,
            salary: item.salary,
            requirement: item.requirement,
          }))
        : editing.position
          ? [{ position: editing.position }]
          : [];
      form.setFieldsValue({
        companyName: editing.companyName,
        booth: editing.booth,
        industry: editing.industry,
        positions,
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
    const positions = (values.positions ?? [])
      .map((item) => ({
        position: item.position?.trim() ?? "",
        location: item.location?.trim() || undefined,
        salary: item.salary?.trim() || undefined,
        requirement: item.requirement?.trim() || undefined,
      }))
      .filter((item) => item.position);
    const input: JobFairCompanyInput = {
      companyName: values.companyName.trim(),
      booth: values.booth.trim(),
      industry: values.industry?.trim() || undefined,
      contact: values.contact?.trim() || undefined,
      contactPhone: values.contactPhone?.trim() || undefined,
      remark: values.remark?.trim() || undefined,
      positions,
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

  const positionColumns = (remove: (index: number | number[]) => void) => [
    {
      title: t("jobFair.detail.position"),
      width: 220,
      render: (_: unknown, field: PositionField) => (
        <Form.Item
          name={[field.name, "position"]}
          className="job-fair-position-field"
          rules={[
            {
              required: true,
              whitespace: true,
              message: t("jobFair.detail.positionRequired"),
            },
          ]}
        >
          <Input maxLength={128} placeholder={t("jobFair.detail.positionPlaceholder")} />
        </Form.Item>
      ),
    },
    {
      title: t("jobFair.detail.workLocation"),
      width: 170,
      render: (_: unknown, field: PositionField) => (
        <Form.Item name={[field.name, "location"]} className="job-fair-position-field">
          <Input maxLength={128} placeholder={t("jobFair.detail.workLocationPlaceholder")} />
        </Form.Item>
      ),
    },
    {
      title: t("jobFair.detail.salary"),
      width: 150,
      render: (_: unknown, field: PositionField) => (
        <Form.Item name={[field.name, "salary"]} className="job-fair-position-field">
          <Input maxLength={64} placeholder={t("jobFair.detail.salaryPlaceholder")} />
        </Form.Item>
      ),
    },
    {
      title: t("jobFair.detail.positionRequirement"),
      width: 260,
      render: (_: unknown, field: PositionField) => (
        <Form.Item name={[field.name, "requirement"]} className="job-fair-position-field">
          <Input.TextArea
            maxLength={1000}
            autoSize={{ minRows: 2, maxRows: 6 }}
            placeholder={t("jobFair.detail.positionRequirementPlaceholder")}
          />
        </Form.Item>
      ),
    },
    {
      title: t("jobFair.column.operations"),
      width: 80,
      align: "center" as const,
      render: (_: unknown, field: PositionField) => (
        <Button
          type="text"
          danger
          size="small"
          icon={<DeleteOutlined />}
          aria-label={t("jobFair.detail.removePosition")}
          onClick={() => remove(field.name)}
        />
      ),
    },
  ];

  return (
    <Modal
      open={open}
      onCancel={close}
      title={editing ? t("jobFair.detail.editCompany") : t("jobFair.detail.addCompany")}
      footer={null}
      width={940}
      className="job-fair-company-modal"
      destroyOnHidden
    >
      <Form form={form} layout="vertical" onFinish={submit}>
        <div className="form-grid two">
          <Form.Item
            name="companyName"
            label={t("jobFair.detail.companyName")}
            rules={[
              {
                required: true,
                whitespace: true,
                message: t("jobFair.detail.companyNameRequired"),
              },
            ]}
          >
            <Input maxLength={128} />
          </Form.Item>
          <Form.Item
            name="booth"
            label={t("jobFair.detail.booth")}
            rules={[
              {
                required: true,
                whitespace: true,
                message: t("jobFair.detail.boothRequired"),
              },
            ]}
          >
            <Input maxLength={64} placeholder="A-031" />
          </Form.Item>
        </div>
        <Form.Item name="industry" label={t("jobFair.detail.industry")}>
          <Input maxLength={64} />
        </Form.Item>

        <div className="job-fair-positions-editor">
          <div className="job-fair-positions-head">
            <strong>{t("jobFair.detail.positions")}</strong>
            <span>{t("jobFair.detail.positionsHint")}</span>
          </div>
          <Form.List name="positions">
            {(fields, { add, remove }) => (
              <>
                {fields.length > 0 && (
                  <Table<PositionField>
                    className="job-fair-positions-table"
                    size="small"
                    bordered
                    pagination={false}
                    rowKey="key"
                    dataSource={fields}
                    columns={positionColumns(remove)}
                  />
                )}
                <Button
                  type="dashed"
                  block
                  icon={<PlusOutlined />}
                  className="job-fair-add-position"
                  onClick={() => add({ position: "" })}
                >
                  {t("jobFair.detail.addPosition")}
                </Button>
              </>
            )}
          </Form.List>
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
