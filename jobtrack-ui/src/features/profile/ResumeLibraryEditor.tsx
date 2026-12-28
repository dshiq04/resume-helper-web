import { useCallback, useEffect, useRef, useState } from "react";
import {
  App as AntdApp,
  Button,
  Form,
  Input,
  Modal,
  Select,
  Spin,
  Switch,
  Tooltip,
} from "antd";
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  EditOutlined,
  FileTextOutlined,
  PlusOutlined,
  SaveOutlined,
} from "@ant-design/icons";
import type { UserResumeResponse, UserResumeSummary } from "../../api/profile";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";
import { formatDate } from "../../utils/format";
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

function toSummary(resume: UserResumeResponse): UserResumeSummary {
  return {
    id: resume.id,
    name: resume.name,
    visible: Boolean(resume.visible),
    createdAt: resume.createdAt,
    updatedAt: resume.updatedAt,
  };
}

/** 简历集编辑器依赖的接口集合：本人账户页与管理员代管页共用同一套交互。 */
export interface ResumeLibraryApi {
  resumes(): Promise<UserResumeSummary[]>;
  resumeDetail(id: string): Promise<UserResumeResponse>;
  createResume(input: { name: string; content?: ResumeContent }): Promise<UserResumeResponse>;
  updateResume(
    id: string,
    input: { name?: string; visible?: boolean; content?: ResumeContent },
  ): Promise<UserResumeResponse>;
  deleteResume(id: string): Promise<{ deleted: boolean }>;
}

/**
 * 结构化个人简历 / 简历集编辑器。
 *
 * 顶部为简历库：可新建、重命名、删除多份简历，并通过「展示」开关决定哪些简历出现在公开个人主页；
 * 下方编辑区展示当前选中简历的详情，左侧为章节锚点，右侧按分组渲染表单。
 */
export function ResumeLibraryEditor({ api }: { api: ResumeLibraryApi }) {
  const { t } = useI18n();
  const pt = useProfileText();
  const { message, modal } = AntdApp.useApp();
  const [form] = Form.useForm<ResumeContent>();
  const [initialContent] = useState<ResumeContent>(() => defaultResumeContent());
  const suppressDirtyRef = useRef(false);

  const [loading, setLoading] = useState(true);
  const [detailLoading, setDetailLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [items, setItems] = useState<UserResumeSummary[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [activeContent, setActiveContent] = useState<ResumeContent>(initialContent);
  const [visible, setVisible] = useState(false);
  const [dirty, setDirty] = useState(false);
  const [togglingId, setTogglingId] = useState<string | null>(null);
  const [nameDialog, setNameDialog] = useState<{ mode: "create" | "rename"; id?: string } | null>(null);
  const [nameInput, setNameInput] = useState("");
  const [nameSaving, setNameSaving] = useState(false);

  const applyResume = useCallback((resume: UserResumeResponse) => {
    setActiveId(resume.id);
    setVisible(Boolean(resume.visible));
    setActiveContent(normalizeResumeContent(resume.content));
    setDirty(false);
  }, []);

  const clearActive = useCallback(() => {
    setActiveId(null);
    setVisible(false);
    setActiveContent(initialContent);
    setDirty(false);
    form.resetFields();
  }, [form, initialContent]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setItems([]);
    setActiveId(null);
    setVisible(false);
    setActiveContent(initialContent);
    setDirty(false);
    setNameDialog(null);
    const loadInitial = async () => {
      try {
        const list = await api.resumes();
        if (cancelled) return;
        setItems(list);
        if (list.length === 0) {
          return;
        }
        const target = list.find((item) => item.visible) ?? list[0];
        const detail = await api.resumeDetail(target.id);
        if (cancelled) return;
        applyResume(detail);
      } catch (error) {
        if (!cancelled) {
          message.error(errorMessage(error));
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };
    void loadInitial();
    return () => {
      cancelled = true;
    };
  }, [api, applyResume, initialContent, message]);

  // 选中简历变化后，等对应表单挂载完成再把内容写入控件。
  useEffect(() => {
    if (!activeId) return;
    suppressDirtyRef.current = true;
    form.resetFields();
    form.setFieldsValue(activeContent);
    suppressDirtyRef.current = false;
    setDirty(false);
  }, [activeContent, activeId, form]);

  const loadResume = async (id: string) => {
    setDetailLoading(true);
    try {
      const detail = await api.resumeDetail(id);
      applyResume(detail);
      return true;
    } catch (error) {
      message.error(errorMessage(error));
      return false;
    } finally {
      setDetailLoading(false);
    }
  };

  const runWithGuard = (action: () => void) => {
    if (!dirty) {
      action();
      return;
    }
    modal.confirm({
      title: pt("切换简历"),
      content: pt("当前简历有未保存修改，切换后将丢失，是否继续？"),
      okText: t("common.confirm"),
      cancelText: t("common.cancel"),
      onOk: action,
    });
  };

  const selectResume = (item: UserResumeSummary) => {
    if (item.id === activeId) return;
    runWithGuard(() => {
      void loadResume(item.id);
    });
  };

  const toggleVisible = async (item: UserResumeSummary, next: boolean) => {
    if (togglingId) return;
    setTogglingId(item.id);
    try {
      const updated = await api.updateResume(item.id, { visible: next });
      setItems((current) =>
        current.map((row) =>
          row.id === item.id ? { ...row, visible: next, updatedAt: updated.updatedAt } : row,
        ),
      );
      if (activeId === item.id) {
        setVisible(next);
      }
      message.success(next ? pt("已展示在个人主页") : pt("已取消展示"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setTogglingId(null);
    }
  };

  const toggleActiveVisible = () => {
    if (!activeId || togglingId) return;
    const current = items.find((item) => item.id === activeId);
    if (!current) return;
    void toggleVisible(current, !current.visible);
  };

  const openCreate = () => {
    runWithGuard(() => {
      setNameInput("");
      setNameDialog({ mode: "create" });
    });
  };

  const openRename = (item: UserResumeSummary) => {
    setNameInput(item.name);
    setNameDialog({ mode: "rename", id: item.id });
  };

  const submitName = async () => {
    if (!nameDialog || nameSaving) return;
    const name = nameInput.trim();
    if (!name) {
      message.warning(pt("请输入简历名称"));
      return;
    }
    setNameSaving(true);
    try {
      if (nameDialog.mode === "create") {
        const created = await api.createResume({ name, content: defaultResumeContent() });
        setItems((current) => [...current, toSummary(created)]);
        applyResume(created);
        setNameDialog(null);
        message.success(t("settings.saved"));
      } else if (nameDialog.id) {
        const updated = await api.updateResume(nameDialog.id, { name });
        setItems((current) =>
          current.map((row) =>
            row.id === updated.id
              ? { ...row, name: updated.name, updatedAt: updated.updatedAt }
              : row,
          ),
        );
        setNameDialog(null);
        message.success(pt("已重命名"));
      }
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setNameSaving(false);
    }
  };

  const handleDelete = async (item: UserResumeSummary) => {
    try {
      await api.deleteResume(item.id);
      const remaining = items.filter((row) => row.id !== item.id);
      setItems(remaining);
      message.success(pt("已删除简历"));
      if (item.id === activeId) {
        if (remaining.length > 0) {
          const next = remaining.find((row) => row.visible) ?? remaining[0];
          const loaded = await loadResume(next.id);
          if (!loaded) {
            clearActive();
          }
        } else {
          clearActive();
        }
      }
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const confirmDelete = (item: UserResumeSummary) => {
    modal.confirm({
      title: pt("删除简历"),
      content: pt("确定删除「{name}」吗？删除后不可恢复，若正在展示也会从个人主页撤下。", {
        name: item.name,
      }),
      okText: t("common.delete"),
      cancelText: t("common.cancel"),
      okButtonProps: { danger: true },
      onOk: () => handleDelete(item),
    });
  };

  const save = async (values: ResumeContent) => {
    if (!activeId) return;
    setSaving(true);
    try {
      const updated = await api.updateResume(activeId, {
        content: normalizeResumeContent(values),
      });
      setItems((current) =>
        current.map((row) =>
          row.id === activeId
            ? { ...row, name: updated.name, updatedAt: updated.updatedAt }
            : row,
        ),
      );
      setDirty(false);
      message.success(t("settings.saved"));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  const scrollTo = (id: string) => {
    const node = document.getElementById(id);
    node?.scrollIntoView({ behavior: "smooth", block: "start" });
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
          <div
            className="resume-visible-toggle"
            aria-disabled={!activeId || togglingId === activeId}
            onClick={() => {
              if (activeId && togglingId !== activeId) {
                toggleActiveVisible();
              }
            }}
          >
            <Switch
              size="small"
              checked={visible}
              disabled={!activeId}
              loading={Boolean(activeId) && togglingId === activeId}
              onChange={() => {
                if (activeId && togglingId !== activeId) {
                  toggleActiveVisible();
                }
              }}
              onClick={(_, event) => event.stopPropagation()}
            />
            <span>{pt("展示在个人主页上")}</span>
          </div>
          <Button
            type="primary"
            icon={<SaveOutlined />}
            loading={saving}
            disabled={!activeId}
            onClick={() => form.submit()}
          >
            {pt("保存简历")}
          </Button>
        </div>
      </div>

      <section className="resume-library" aria-label={pt("简历库")}>
        <div className="resume-library-head">
          <div>
            <h3>
              <FileTextOutlined />
              {pt("简历库")}
              <em>{items.length}</em>
            </h3>
            <p className="setting-hint">
              {pt("可创建多份简历，分别用于不同投递场景；打开「展示」开关的简历都会显示在公开个人主页上。")}
            </p>
          </div>
          <Button type="primary" ghost icon={<PlusOutlined />} onClick={openCreate}>
            {pt("新建简历")}
          </Button>
        </div>
        {items.length === 0 ? (
          <div className="resume-library-empty">{pt("暂无简历")}</div>
        ) : (
          <div className="resume-library-grid">
            {items.map((item) => {
              const isActive = item.id === activeId;
              return (
                <div
                  key={item.id}
                  role="button"
                  tabIndex={0}
                  className={`resume-library-item${isActive ? " is-active" : ""}`}
                  onClick={() => selectResume(item)}
                  onKeyDown={(event) => {
                    if (event.key === "Enter" || event.key === " ") {
                      event.preventDefault();
                      selectResume(item);
                    }
                  }}
                >
                  <span className="resume-library-icon">
                    <FileTextOutlined />
                  </span>
                  <div className="resume-library-info">
                    <strong title={item.name}>{item.name}</strong>
                    {item.updatedAt && (
                      <span>
                        {pt("更新于 {date}", { date: formatDate(item.updatedAt) })}
                      </span>
                    )}
                  </div>
                  <div
                    className="resume-library-actions"
                    onClick={(event) => event.stopPropagation()}
                    onKeyDown={(event) => event.stopPropagation()}
                  >
                    <span className="resume-library-show" title={pt("展示在个人主页上")}>
                      <Switch
                        size="small"
                        checked={item.visible}
                        loading={togglingId === item.id}
                        disabled={togglingId !== null && togglingId !== item.id}
                        onChange={(checked) => void toggleVisible(item, checked)}
                      />
                      <span>{pt("展示")}</span>
                    </span>
                    <Tooltip title={pt("重命名")}>
                      <Button
                        type="text"
                        size="small"
                        icon={<EditOutlined />}
                        onClick={() => openRename(item)}
                      />
                    </Tooltip>
                    <Tooltip title={pt("删除")}>
                      <Button
                        type="text"
                        size="small"
                        danger
                        icon={<DeleteOutlined />}
                        onClick={() => confirmDelete(item)}
                      />
                    </Tooltip>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>

      {!activeId ? (
        <div className="resume-empty-state">
          <FileTextOutlined />
          <p>{pt("还没有简历，点击「新建简历」开始编写。")}</p>
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {pt("新建简历")}
          </Button>
        </div>
      ) : (
        <Spin spinning={detailLoading}>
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
              initialValues={initialContent}
              onValuesChange={() => {
                if (!suppressDirtyRef.current) {
                  setDirty(true);
                }
              }}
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
        </Spin>
      )}

      <Modal
        open={nameDialog !== null}
        title={nameDialog?.mode === "rename" ? pt("重命名简历") : pt("新建简历")}
        onCancel={() => {
          if (!nameSaving) {
            setNameDialog(null);
          }
        }}
        onOk={() => void submitName()}
        okText={nameDialog?.mode === "rename" ? t("common.save") : pt("新建简历")}
        cancelText={t("common.cancel")}
        confirmLoading={nameSaving}
        maskClosable={!nameSaving}
        destroyOnHidden
      >
        <label className="resume-name-label" htmlFor="resume-name-input">
          {pt("简历名称")}
        </label>
        <Input
          id="resume-name-input"
          autoFocus
          maxLength={100}
          showCount
          value={nameInput}
          placeholder={pt("请输入简历名称")}
          onChange={(event) => setNameInput(event.target.value)}
          onPressEnter={() => {
            if (!nameSaving) {
              void submitName();
            }
          }}
        />
      </Modal>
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
