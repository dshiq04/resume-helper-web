import { useCallback, useEffect, useState } from "react";
import {
  App as AntdApp,
  Button,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Select,
  Space,
  Switch,
  Tag,
  Tooltip,
  Upload,
} from "antd";
import type { UploadFile } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import {
  AppstoreOutlined,
  DeleteOutlined,
  EditOutlined,
  PlusOutlined,
  ReloadOutlined,
  UploadOutlined,
} from "@ant-design/icons";
import { oauthAppAdminApi, type OAuthClientApp, type OAuthClientAppInput } from "../../api/oauthApps";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

const LOCALES = [
  { value: "zh-CN", label: "简体中文" },
  { value: "zh-TW", label: "繁體中文" },
  { value: "en", label: "English" },
  { value: "ja", label: "日本語" },
  { value: "ko", label: "한국어" },
  { value: "ru", label: "Русский" },
];

const SCOPES = [
  "dashboard",
  "applications",
  "resumes",
  "job_fairs",
  "shares",
  "statistics",
  "trash",
];

const SCOPE_OPTIONS = SCOPES.map((scope) => ({ value: scope, label: scope }));

interface FormValues {
  businessId: string;
  enabled: boolean;
  names: Record<string, string>;
  scopes: string[];
  redirectUris: string;
  sortOrder: number;
}

export function AdminOAuthAppsPage() {
  const { t, lang } = useI18n();
  const { message } = AntdApp.useApp();
  const [form] = Form.useForm<FormValues>();
  const [rows, setRows] = useState<OAuthClientApp[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [searchInput, setSearchInput] = useState("");
  const [query, setQuery] = useTableQuery({
    oauthAppPage: 1,
    oauthAppPageSize: 10,
    oauthAppSearch: "",
  });
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<OAuthClientApp | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [imageFile, setImageFile] = useState<File | null>(null);
  const [imagePreview, setImagePreview] = useState<string>("");
  const [removeExistingImage, setRemoveExistingImage] = useState(false);
  const [fileList, setFileList] = useState<UploadFile[]>([]);

  useEffect(() => {
    setSearchInput(query.oauthAppSearch);
  }, [query.oauthAppSearch]);

  const load = useCallback(() => {
    setLoading(true);
    void oauthAppAdminApi
      .list({
        page: query.oauthAppPage,
        pageSize: query.oauthAppPageSize,
        search: query.oauthAppSearch || undefined,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message, query.oauthAppPage, query.oauthAppPageSize, query.oauthAppSearch]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => () => {
    if (imagePreview.startsWith("blob:")) {
      URL.revokeObjectURL(imagePreview);
    }
  }, [imagePreview]);

  const displayName = useCallback((record: OAuthClientApp) => {
    const names = record.names ?? [];
    return names.find((item) => item.locale === lang)?.name
      || names.find((item) => item.locale === "zh-CN")?.name
      || names[0]?.name
      || record.businessId;
  }, [lang]);

  const openCreate = () => {
    setEditing(null);
    setImageFile(null);
    setFileList([]);
    setImagePreview("");
    setRemoveExistingImage(false);
    form.resetFields();
    form.setFieldsValue({
      businessId: "",
      enabled: true,
      names: Object.fromEntries(LOCALES.map((item) => [item.value, ""])),
      scopes: [...SCOPES],
      redirectUris: "",
      sortOrder: rows.length,
    });
    setModalOpen(true);
  };

  const openEdit = (record: OAuthClientApp) => {
    setEditing(record);
    setImageFile(null);
    setFileList([]);
    setImagePreview(record.imageUrl || "");
    setRemoveExistingImage(false);
    form.setFieldsValue({
      businessId: record.businessId,
      enabled: Boolean(record.enabled),
      names: Object.fromEntries(
        LOCALES.map((item) => [
          item.value,
          record.names?.find((n) => n.locale === item.value)?.name ?? "",
        ]),
      ),
      scopes: [...(record.scopes ?? [])],
      redirectUris: (record.redirectUris ?? []).join("\n"),
      sortOrder: record.sortOrder ?? 0,
    });
    setModalOpen(true);
  };

  const replaceRow = (updated: OAuthClientApp) => {
    setRows((list) => list.map((item) => (item.id === updated.id ? updated : item)));
  };

  const toggleEnabled = async (record: OAuthClientApp, enabled: boolean) => {
    try {
      const updated = await oauthAppAdminApi.setEnabled(record.id, enabled);
      replaceRow(updated);
      message.success(enabled
        ? t("admin.oauthAppEnabledToast")
        : t("admin.oauthAppDisabledToast"));
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const remove = async (record: OAuthClientApp) => {
    try {
      await oauthAppAdminApi.remove(record.id);
      message.success(t("admin.oauthAppDeleted"));
      if (rows.length === 1 && query.oauthAppPage > 1) {
        setQuery({ oauthAppPage: query.oauthAppPage - 1 });
      } else {
        load();
      }
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const handleSubmit = async () => {
    const values = await form.validateFields();
    const names = LOCALES
      .map((item) => ({
        locale: item.value,
        name: (values.names?.[item.value] ?? "").trim(),
      }))
      .filter((item) => item.name.length > 0);
    if (names.length === 0) {
      message.warning(t("admin.oauthAppNameRequired"));
      return;
    }
    const input: OAuthClientAppInput = {
      businessId: values.businessId.trim(),
      enabled: Boolean(values.enabled),
      names,
      scopes: Array.from(new Set(
        (values.scopes ?? []).map((item) => item.trim()).filter(Boolean),
      )),
      redirectUris: values.redirectUris
        .split(/\r?\n/)
        .map((item) => item.trim())
        .filter(Boolean),
      sortOrder: values.sortOrder ?? 0,
    };
    setSubmitting(true);
    try {
      let saved = editing
        ? await oauthAppAdminApi.update(editing.id, input)
        : await oauthAppAdminApi.create(input);
      if (imageFile) {
        saved = await oauthAppAdminApi.uploadImage(saved.id, imageFile);
      } else if (editing && removeExistingImage && editing.imageUrl) {
        saved = await oauthAppAdminApi.deleteImage(saved.id);
      }
      message.success(editing ? t("admin.oauthAppUpdated") : t("admin.oauthAppCreated"));
      setModalOpen(false);
      setEditing(null);
      if (editing) {
        replaceRow(saved);
      } else if (query.oauthAppPage === 1) {
        load();
      } else {
        setQuery({ oauthAppPage: 1 });
      }
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSubmitting(false);
    }
  };

  const columns: ColumnsType<OAuthClientApp> = [
    {
      title: t("admin.oauthAppImage"),
      key: "image",
      className: "admin-oauth-app-image-cell",
      width: 1,
      render: (_, record) => (
        record.imageUrl ? (
          <img
            className="admin-oauth-app-image"
            src={record.imageUrl}
            alt={displayName(record)}
          />
        ) : (
          <span className="admin-oauth-app-image-placeholder">
            <AppstoreOutlined />
          </span>
        )
      ),
    },
    {
      title: t("admin.oauthAppName"),
      key: "name",
      render: (_, record) => (
        <div className="admin-user-link is-static admin-oauth-app-name">
          <strong title={displayName(record)}>{displayName(record)}</strong>
        </div>
      ),
    },
    {
      title: t("admin.oauthAppBusinessId"),
      dataIndex: "businessId",
      width: 190,
      render: (value: string) => <Tag color="blue">{value}</Tag>,
    },
    {
      title: t("admin.oauthAppScopes"),
      dataIndex: "scopes",
      render: (scopes: string[]) => (
        <Space wrap size={4}>
          {(scopes ?? []).length === 0
            ? <span className="admin-muted">—</span>
            : (scopes ?? []).map((scope) => (
              <Tag key={scope} bordered={false}>{scope}</Tag>
            ))}
        </Space>
      ),
    },
    {
      title: t("admin.oauthAppEnabled"),
      dataIndex: "enabled",
      width: 110,
      render: (value: boolean, record) => (
        <Switch
          checked={Boolean(value)}
          onChange={(checked) => void toggleEnabled(record, checked)}
        />
      ),
    },
    {
      title: t("admin.actions"),
      key: "actions",
      width: 120,
      align: "center",
      fixed: "right",
      render: (_, record) => (
        <Space size={2}>
          <Tooltip title={t("admin.oauthAppEditTitle")}>
            <Button
              type="text"
              size="small"
              icon={<EditOutlined />}
              onClick={() => openEdit(record)}
            />
          </Tooltip>
          <Popconfirm
            title={t("admin.oauthAppDeleteConfirm")}
            okText={t("common.confirm")}
            cancelText={t("common.cancel")}
            okButtonProps={{ danger: true }}
            onConfirm={() => void remove(record)}
          >
            <Button type="text" size="small" danger icon={<DeleteOutlined />} />
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <section className="setting-card admin-card">
      <div className="admin-toolbar">
        <div className="admin-toolbar-left">
          <Input.Search
            allowClear
            value={searchInput}
            placeholder={t("admin.oauthAppSearchPlaceholder")}
            onChange={(event) => setSearchInput(event.target.value)}
            onSearch={(value) => setQuery({ oauthAppSearch: value.trim(), oauthAppPage: 1 })}
            style={{ width: 220 }}
          />
        </div>
        <div className="admin-toolbar-right">
          <Button icon={<ReloadOutlined />} onClick={load}>{t("admin.refresh")}</Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {t("admin.oauthAppCreateTitle")}
          </Button>
        </div>
      </div>

      <ResponsiveTable<OAuthClientApp>
        rowKey="id"
        loading={loading}
        columns={columns}
        dataSource={rows}
        pagination={{
          current: query.oauthAppPage,
          pageSize: query.oauthAppPageSize,
          total,
          showSizeChanger: true,
          showQuickJumper: true,
          pageSizeOptions: [10, 20, 50, 100],
          showTotal: (count) => `${count} ${t("common.items")}`,
          onChange: (page, pageSize) => {
            if (pageSize !== query.oauthAppPageSize) {
              setQuery({ oauthAppPage: 1, oauthAppPageSize: pageSize });
            } else {
              setQuery({ oauthAppPage: page });
            }
          },
        }}
      />

      <Modal
        open={modalOpen}
        title={editing ? t("admin.oauthAppEditTitle") : t("admin.oauthAppCreateTitle")}
        width={720}
        confirmLoading={submitting}
        onCancel={() => setModalOpen(false)}
        onOk={() => void handleSubmit()}
        okText={t("common.confirm")}
        cancelText={t("common.cancel")}
        destroyOnHidden
      >
        <Form form={form} layout="vertical" requiredMark={false}>
          <Form.Item
            name="businessId"
            label={t("admin.oauthAppBusinessId")}
            rules={[{ required: true, message: t("admin.oauthAppBusinessIdRequired") }]}
            extra={t("admin.oauthAppBusinessIdHint")}
          >
            <Input disabled={Boolean(editing)} maxLength={64} />
          </Form.Item>
          <Form.Item name="enabled" label={t("admin.oauthAppEnabled")} valuePropName="checked">
            <Switch />
          </Form.Item>
          <div className="admin-oauth-app-names">
            {LOCALES.map((item) => (
              <Form.Item
                key={item.value}
                name={["names", item.value]}
                label={`${t("admin.oauthAppName")} · ${item.label}`}
              >
                <Input maxLength={128} />
              </Form.Item>
            ))}
          </div>
          <Form.Item name="scopes" label={t("admin.oauthAppScopes")} extra={t("admin.oauthAppScopesHint")}>
            <Select
              mode="tags"
              allowClear
              tokenSeparators={[" ", "，", ","]}
              placeholder={t("admin.oauthAppScopes")}
              options={SCOPE_OPTIONS}
              style={{ width: "100%" }}
            />
          </Form.Item>
          <Form.Item
            name="redirectUris"
            label={t("admin.oauthAppRedirectUris")}
            extra={t("admin.oauthAppRedirectHint")}
          >
            <Input.TextArea rows={3} />
          </Form.Item>
          <Form.Item name="sortOrder" label={t("admin.oauthAppSortOrder")}>
            <InputNumber min={0} max={9999} style={{ width: 160 }} />
          </Form.Item>
          <Form.Item label={t("admin.oauthAppImage")} extra={t("admin.oauthAppImageHint")}>
            <Space align="start">
              {imagePreview ? (
                <img
                  className="admin-oauth-app-image is-large"
                  src={imagePreview}
                  alt={t("admin.oauthAppImage")}
                />
              ) : (
                <span className="admin-oauth-app-image-placeholder is-large">
                  <AppstoreOutlined />
                </span>
              )}
              <Space direction="vertical">
                <Upload
                  accept="image/png,image/jpeg,image/webp,image/gif"
                  maxCount={1}
                  fileList={fileList}
                  beforeUpload={(file) => {
                    if (file.size > 5 * 1024 * 1024) {
                      message.error(t("admin.oauthAppImageTooLarge"));
                      return Upload.LIST_IGNORE;
                    }
                    setImageFile(file);
                    setRemoveExistingImage(false);
                    setFileList([file]);
                    setImagePreview(URL.createObjectURL(file));
                    return false;
                  }}
                  onRemove={() => {
                    setImageFile(null);
                    setFileList([]);
                    setImagePreview(editing && !removeExistingImage ? editing.imageUrl || "" : "");
                    return false;
                  }}
                >
                  <Button icon={<UploadOutlined />}>{t("admin.oauthAppUploadImage")}</Button>
                </Upload>
                {(imagePreview || imageFile) && (
                  <Button
                    danger
                    size="small"
                    icon={<DeleteOutlined />}
                    onClick={() => {
                      setImageFile(null);
                      setFileList([]);
                      setImagePreview("");
                      setRemoveExistingImage(true);
                    }}
                  >
                    {t("admin.oauthAppRemoveImage")}
                  </Button>
                )}
              </Space>
            </Space>
          </Form.Item>
        </Form>
      </Modal>
    </section>
  );
}
