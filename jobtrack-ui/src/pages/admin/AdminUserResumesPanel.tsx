import { lazy, Suspense, useCallback, useEffect, useState } from "react";
import { App as AntdApp, Button, Input, Popconfirm, Tag, Tooltip } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import {
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  PlusOutlined,
} from "@ant-design/icons";
import dayjs from "dayjs";
import { adminApi } from "../../api/admin";
import { downloadBlob } from "../../utils/request";
import type { Resume } from "../../api/types";
import { ResumeUploadModal } from "../../components/ResumeUploadModal";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";

const ResumePreviewModal = lazy(() =>
  import("../../components/ResumePreviewModal").then((module) => ({
    default: module.ResumePreviewModal,
  })),
);

function fileSize(value: number) {
  if (!value) return "0 B";
  if (value < 1024) return `${value} B`;
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`;
  return `${(value / 1024 / 1024).toFixed(2)} MB`;
}

export function AdminUserResumesPanel({ userId }: { userId: string }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [rows, setRows] = useState<Resume[]>([]);
  const [loading, setLoading] = useState(true);
  // 搜索关键字同步到地址栏，刷新后保持当前查询。
  const [query, setQuery] = useTableQuery({ resumeSearch: "" });
  const [searchInput, setSearchInput] = useState(query.resumeSearch);
  const [downloading, setDownloading] = useState<string | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Resume | null>(null);
  const [preview, setPreview] = useState<Resume | null>(null);

  useEffect(() => {
    setSearchInput(query.resumeSearch);
  }, [query.resumeSearch]);

  const load = useCallback(() => {
    setLoading(true);
    void adminApi
      .resumes(userId, query.resumeSearch || undefined)
      .then((data) => setRows(data.items))
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [message, query.resumeSearch, userId]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    // 预加载预览组件，点击文件名时不再出现加载占位。
    void import("../../components/ResumePreviewModal");
  }, []);

  const download = async (record: Resume) => {
    setDownloading(record.id);
    try {
      const blob = await adminApi.resumeFile(userId, record.id);
      downloadBlob(blob, record.fileName || record.name);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setDownloading(null);
    }
  };

  const openUpload = () => {
    setEditing(null);
    setFormOpen(true);
  };

  const openEdit = (record: Resume) => {
    setEditing(record);
    setFormOpen(true);
  };

  const remove = async (record: Resume) => {
    try {
      await adminApi.deleteResume(userId, record.id);
      message.success(t("admin.resumeDeleted"));
      load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const columns: ColumnsType<Resume> = [
    {
      title: t("field.resume"),
      dataIndex: "name",
      render: (value: string, record) => (
        <button
          type="button"
          className="admin-resume-name is-link"
          onClick={() => setPreview(record)}
        >
          <strong>{value}</strong>
          <span>{record.fileName}</span>
        </button>
      ),
    },
    {
      title: t("field.tags"),
      dataIndex: "tags",
      width: 220,
      render: (tags: string[]) => (
        <span className="admin-permission-tags">
          {(tags ?? []).map((tag) => (
            <Tag key={tag} bordered={false}>{tag}</Tag>
          ))}
        </span>
      ),
    },
    {
      title: t("admin.fileType"),
      dataIndex: "fileType",
      width: 90,
      render: (value: string) => <Tag>{value?.toUpperCase()}</Tag>,
    },
    {
      title: t("admin.fileSize"),
      dataIndex: "fileSize",
      width: 100,
      render: (value: number) => <span className="admin-muted">{fileSize(value)}</span>,
    },
    {
      title: t("field.createdAt"),
      dataIndex: "createdAt",
      width: 150,
      render: (value: string) =>
        value ? dayjs(value).format("YYYY-MM-DD HH:mm") : "—",
    },
    {
      title: t("admin.actions"),
      key: "actions",
      width: 126,
      align: "center",
      fixed: "right",
      render: (_, record) => (
        <div className="row-actions">
          <Tooltip title={t("common.download")}>
            <button
              type="button"
              className="ghost-icon tiny"
              disabled={downloading === record.id}
              onClick={() => void download(record)}
            >
              <DownloadOutlined />
            </button>
          </Tooltip>
          <Tooltip title={t("common.edit")}>
            <button
              type="button"
              className="ghost-icon tiny"
              onClick={() => openEdit(record)}
            >
              <EditOutlined />
            </button>
          </Tooltip>
          <Tooltip title={t("common.delete")}>
            <Popconfirm
              title={t("admin.deleteResumeConfirm", { name: record.name })}
              onConfirm={() => void remove(record)}
              okText={t("common.confirm")}
              cancelText={t("common.cancel")}
            >
              <button type="button" className="ghost-icon tiny danger">
                <DeleteOutlined />
              </button>
            </Popconfirm>
          </Tooltip>
        </div>
      ),
    },
  ];

  return (
    <section className="admin-detail-card admin-card">
      <div className="admin-toolbar">
        <Input.Search
          allowClear
          placeholder={t("admin.searchResumes")}
          style={{ width: 240 }}
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          onSearch={(value) => {
            setQuery({ resumeSearch: value });
          }}
        />
        <div className="admin-toolbar-right">
          <Button type="primary" icon={<PlusOutlined />} onClick={openUpload}>
            {t("resume.upload")}
          </Button>
        </div>
      </div>
      <ResponsiveTable<Resume>
        rowKey="id"
        size="small"
        loading={loading}
        columns={columns}
        dataSource={rows}
        pagination={false}
        scroll={{ x: "max-content" }}
        locale={{ emptyText: t("admin.noResumes") }}
      />

      <ResumeUploadModal
        open={formOpen}
        editing={editing}
        userId={userId}
        onClose={() => setFormOpen(false)}
        onSaved={() => load()}
      />
      <Suspense fallback={null}>
        <ResumePreviewModal
          resume={preview}
          userId={userId}
          onClose={() => setPreview(null)}
        />
      </Suspense>
    </section>
  );
}
