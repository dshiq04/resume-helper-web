import { useEffect, useState } from "react";
import {
  App as AntdApp,
  Button,
  Form,
  Input,
  Select,
  Spin,
  Switch,
  Tooltip,
} from "antd";
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  SaveOutlined,
} from "@ant-design/icons";
import { profileApi } from "../../api/profile";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";
import { useProfileText } from "./useProfileText";
import {
  ALL_RESUME_SECTIONS,
  BASIC_FIELDS,
  INTENTION_FIELDS,
  LIST_SECTIONS,
  SUMMARY_FIELDS,
  defaultResumeContent,
  emptyItem,
  normalizeResumeContent,
  type ResumeContent,
  type ResumeFieldDef,
} from "./resumeTypes";

/** 根据字段定义渲染输入控件；必须直接返回控件，Form.Item 才能注入 value / onChange。 */
function renderControl(field: ResumeFieldDef, pt: (text: string) => string) {
  if (field.type === "textarea") {
    return <Input.TextArea rows={4} maxLength={4000} placeholder={pt(field.placeholder || "请输入内容")} />;
  }
  if (field.type === "select") {
    return (
      <Select
        allowClear
        options={field.options?.map((option) => ({ value: option.value, label: pt(option.label) }))}
        placeholder={pt(field.placeholder || "请选择")}
      />
    );
  }
  if (field.type === "date") {
    return <Input type="date" />;
  }
  if (field.type === "number") {
    return <Input inputMode="numeric" placeholder={pt(field.placeholder || "请输入")} />;
  }
  return <Input maxLength={255} placeholder={pt(field.placeholder || "请输入")} />;
}

/**
 * 结构化个人简历编辑页（账户中心 → 个人简历）。
 *
 * 左侧为章节锚点，右侧按图片结构分组展示基础信息与多条目经历；
 * 右上角开关控制是否展示在公开个人主页上。
 */
export function AccountResumePage() {
  const { t } = useI18n();
  const pt = useProfileText();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<ResumeContent>();
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [visible, setVisible] = useState(true);
  const [initialValues, setInitialValues] = useState<ResumeContent>(() => defaultResumeContent());

  useEffect(() => {
    void profileApi
      .resume()
      .then((resume) => {
        setInitialValues(normalizeResumeContent(resume.content));
        setVisible(resume.visible !== false);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message]);

  const scrollTo = (id: string) => {
    const node = document.getElementById(id);
    node?.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  const save = async (values: ResumeContent) => {
    setSaving(true);
    try {
      await profileApi.saveResume({ visible, content: normalizeResumeContent(values) });
      message.success(t("settings.saved"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <div className="page-loading">
        <Spin />
      </div>
    );
  }

  return (
    <div className="setting-card resume-editor-card">
      <div className="resume-editor-head">
        <div>
          <h2>{pt("个人简历")}</h2>
          <p className="setting-hint">
            {pt("结构化简历会保存在账号下，可用于生成公开个人主页；左侧锚点可快速定位章节。")}
          </p>
        </div>
        <div className="resume-editor-actions">
          <div className="resume-visible-toggle">
            <span onClick={() => setVisible((current) => !current)} style={{ display: "inline-flex" }}>
              <Switch
                size="small"
                checked={visible}
                onChange={setVisible}
                onClick={(_, event) => event.stopPropagation()}
              />
            </span>
            <span>{pt("展示在个人主页上")}</span>
          </div>
          <Button type="primary" icon={<SaveOutlined />} loading={saving} onClick={() => form.submit()}>
            {pt("保存简历")}
          </Button>
        </div>
      </div>

      <div className="resume-editor-layout">
        <aside className="resume-anchor" aria-label={pt("简历章节")}>
          <div className="resume-anchor-inner">
            <div className="resume-anchor-title">{pt("简历目录")}</div>
            {ALL_RESUME_SECTIONS.map((section, index) => (
              <button
                key={section.id}
                type="button"
                className="resume-anchor-item"
                onClick={() => scrollTo(section.id)}
              >
                <span>{String(index + 1).padStart(2, "0")}</span>
                {pt(section.title)}
              </button>
            ))}
          </div>
        </aside>

        <Form
          form={form}
          layout="vertical"
          requiredMark={false}
          onFinish={save}
          initialValues={initialValues}
          className="resume-editor-form"
        >
          <section id="resume-basic" className="resume-section">
            <SectionTitle title={pt("基本信息")} />
            <div className="resume-form-grid">
              {BASIC_FIELDS.map((field) => (
                <Form.Item
                  key={field.key}
                  name={["basic", field.key]}
                  label={pt(field.label)}
                  className={field.span === 2 ? "resume-span-2" : undefined}
                >
                  {renderControl(field, pt)}
                </Form.Item>
              ))}
            </div>
          </section>

          <section id="resume-intention" className="resume-section">
            <SectionTitle title={pt("求职意向")} />
            <div className="resume-form-grid">
              {INTENTION_FIELDS.map((field) => (
                <Form.Item
                  key={field.key}
                  name={["intention", field.key]}
                  label={pt(field.label)}
                  className={field.span === 2 ? "resume-span-2" : undefined}
                >
                  {renderControl(field, pt)}
                </Form.Item>
              ))}
            </div>
          </section>

          {LIST_SECTIONS.map((section) => (
            <section key={String(section.key)} id={`resume-${String(section.key)}`} className="resume-section">
              <SectionTitle title={pt(section.title)} hint={pt("支持调整顺序")} />
              <Form.List name={String(section.key)}>
                {(fields, { add, remove, move }) => (
                  <>
                    {fields.map((field, index) => (
                      <div className="resume-entry" key={field.key}>
                        <div className="resume-entry-head">
                          <span className="resume-entry-index">{String(index + 1).padStart(2, "0")}</span>
                          <span className="resume-entry-name">{pt(section.title)}</span>
                          <div className="resume-entry-actions">
                            <Tooltip title={pt("上移")}>
                              <Button
                                type="text"
                                size="small"
                                icon={<ArrowUpOutlined />}
                                disabled={index === 0}
                                onClick={() => move(index, index - 1)}
                              />
                            </Tooltip>
                            <Tooltip title={pt("下移")}>
                              <Button
                                type="text"
                                size="small"
                                icon={<ArrowDownOutlined />}
                                disabled={index === fields.length - 1}
                                onClick={() => move(index, index + 1)}
                              />
                            </Tooltip>
                            <Button
                              type="text"
                              danger
                              size="small"
                              icon={<DeleteOutlined />}
                              onClick={() => remove(field.name)}
                            >
                              {pt("删除")}
                            </Button>
                          </div>
                        </div>
                        <div className="resume-form-grid">
                          {section.fields.map((fieldDef) => (
                            <Form.Item
                              key={fieldDef.key}
                              name={[field.name, fieldDef.key]}
                              label={pt(fieldDef.label)}
                              className={fieldDef.span === 2 ? "resume-span-2" : undefined}
                            >
                              {renderControl(fieldDef, pt)}
                            </Form.Item>
                          ))}
                        </div>
                      </div>
                    ))}
                    <button
                      type="button"
                      className="resume-add-button"
                      onClick={() => add(emptyItem(section.fields))}
                    >
                      + {pt(section.addLabel)}
                    </button>
                  </>
                )}
              </Form.List>
            </section>
          ))}

          <section id="resume-summary" className="resume-section">
            <SectionTitle title={pt("自我评价与兴趣爱好")} />
            <div className="resume-form-grid">
              {SUMMARY_FIELDS.map((field) => (
                <Form.Item
                  key={field.key}
                  name={["summary", field.key]}
                  label={pt(field.label)}
                  className="resume-span-2"
                >
                  {renderControl(field, pt)}
                </Form.Item>
              ))}
            </div>
          </section>

          <div className="resume-save-bar">
            <Button type="primary" htmlType="submit" size="large" loading={saving} icon={<SaveOutlined />}>
              {pt("保存简历")}
            </Button>
          </div>
        </Form>
      </div>
    </div>
  );
}

function SectionTitle({ title, hint }: { title: string; hint?: string }) {
  return (
    <div className="resume-section-head">
      <h3>
        <span className="resume-section-bar" />
        {title}
      </h3>
      {hint && <span className="resume-section-hint">{hint}</span>}
    </div>
  );
}
