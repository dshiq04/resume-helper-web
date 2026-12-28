import { useCallback, useEffect, useState } from "react";
import { App as AntdApp, Button, Input, Popconfirm, Select, Tag, Tooltip } from "antd";
import { ResponsiveTable } from "../../components/ResponsiveTable";
import type { ColumnsType } from "antd/es/table";
import { DeleteOutlined, EditOutlined, EyeOutlined, PlusOutlined } from "@ant-design/icons";
import { adminApi } from "../../api/admin";
import type { PendingEvent, PendingEventState, PendingEventType } from "../../api/types";
import { PendingEventDetailModal } from "../../components/PendingEventDetailModal";
import { PendingEventFormModal } from "../../components/PendingEventFormModal";
import { useTableQuery } from "../../hooks/useTableQuery";
import { useI18n } from "../../i18n";
import { errorMessage } from "../../utils/errors";
import { formatDate } from "../../utils/format";

const EVENT_TYPES: PendingEventType[] = ["pending", "written", "interview"];

/** 管理员查看指定用户的待处理事项：新增、修改、删除均走目标用户接口。 */
export function AdminUserPendingEventsPanel({ userId }: { userId: string }) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [rows, setRows] = useState<PendingEvent[]>([]);
  const [loading, setLoading] = useState(true);
  // 搜索、类型与分页同步到地址栏，刷新后保持当前查询。
  const [query, setQuery] = useTableQuery<{
    eventSearch: string;
    eventType: PendingEventType | "all";
    eventPage: number;
    eventPageSize: number;
  }>({
    eventSearch: "",
    eventType: "all",
    eventPage: 1,
    eventPageSize: 10,
  });
  const [total, setTotal] = useState(0);
  const [searchInput, setSearchInput] = useState(query.eventSearch);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<PendingEvent | null>(null);
  const [detail, setDetail] = useState<PendingEvent | null>(null);

  useEffect(() => {
    setSearchInput(query.eventSearch);
  }, [query.eventSearch]);

  const load = useCallback(() => {
    setLoading(true);
    void adminApi
      .pendingEvents(userId, {
        search: query.eventSearch || undefined,
        eventType: query.eventType === "all" ? undefined : query.eventType,
        page: query.eventPage,
        pageSize: query.eventPageSize,
      })
      .then((data) => {
        setRows(data.items);
        setTotal(data.total);
      })
      .catch((error) => message.error(errorMessage(error)))
      .finally(() => setLoading(false));
  }, [
    message,
    query.eventPage,
    query.eventPageSize,
    query.eventSearch,
    query.eventType,
    userId,
  ]);

  useEffect(() => {
    load();
  }, [load]);

  const openCreate = () => {
    setEditing(null);
    setFormOpen(true);
  };

  const openEdit = (event: PendingEvent) => {
    setDetail(null);
    setEditing(event);
    setFormOpen(true);
  };

  const remove = async (event: PendingEvent) => {
    try {
      await adminApi.deleteUserPendingEvent(userId, event.id);
      setDetail(null);
      message.success(t("board.deleted"));
      load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const columns: ColumnsType<PendingEvent> = [
    {
      title: t("field.company"),
      dataIndex: "companyName",
      width: 200,
      render: (value: string) => <strong>{value}</strong>,
    },
    {
      title: t("board.eventType"),
      dataIndex: "eventType",
      width: 100,
      render: (value: PendingEventType) => (
        <Tag className={`board-tag type-${value}`}>{t(`board.type.${value}`)}</Tag>
      ),
    },
    {
      title: t("board.state"),
      dataIndex: "state",
      width: 110,
      render: (value?: PendingEventState) =>
        value ? (
          <Tag className={`board-tag state-${value}`}>{t(`board.state.${value}`)}</Tag>
        ) : (
          "—"
        ),
    },
    {
      title: t("board.startAt"),
      dataIndex: "startAt",
      width: 160,
      render: (value: string) => formatDate(value, true),
    },
    {
      title: t("board.endAt"),
      dataIndex: "endAt",
      width: 160,
      render: (value: string) => formatDate(value, true),
    },
    {
      title: t("board.link"),
      dataIndex: "link",
      render: (value: string) => (
        <a href={value} target="_blank" rel="noreferrer" className="admin-app-link">
          {value}
        </a>
      ),
    },
    {
      title: t("admin.actions"),
      key: "actions",
      width: 126,
      align: "center",
      fixed: "right",
      render: (_, record) => (
        <div className="row-actions">
          <Tooltip title={t("common.view")}>
            <button type="button" className="ghost-icon tiny" onClick={() => setDetail(record)}>
              <EyeOutlined />
            </button>
          </Tooltip>
          <Tooltip title={t("common.edit")}>
            <button type="button" className="ghost-icon tiny" onClick={() => openEdit(record)}>
              <EditOutlined />
            </button>
          </Tooltip>
          <Tooltip title={t("common.delete")}>
            <Popconfirm
              title={t("board.deleteConfirm", { name: record.companyName })}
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
        <div className="admin-toolbar-left">
          <Input.Search
            allowClear
            placeholder={t("board.searchPlaceholder")}
            style={{ width: 220 }}
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
            onSearch={(value) => setQuery({ eventSearch: value, eventPage: 1 })}
          />
          <Select
            value={query.eventType}
            style={{ width: 140 }}
            onChange={(value) => setQuery({ eventType: value, eventPage: 1 })}
            options={[
              { value: "all", label: t("common.all") },
              ...EVENT_TYPES.map((value) => ({
                value,
                label: t(`board.type.${value}`),
              })),
            ]}
          />
        </div>
        <div className="admin-toolbar-right">
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {t("board.addEvent")}
          </Button>
        </div>
      </div>
      <ResponsiveTable<PendingEvent>
        rowKey="id"
        size="small"
        loading={loading}
        columns={columns}
        dataSource={rows}
        scroll={{ x: "max-content" }}
        pagination={{
          current: query.eventPage,
          pageSize: query.eventPageSize,
          total,
          showSizeChanger: true,
          showQuickJumper: true,
          pageSizeOptions: [10, 20, 50],
          showTotal: (value) => `${value} ${t("common.items")}`,
          onChange: (nextPage, nextSize) => {
            if (nextSize !== query.eventPageSize) {
              setQuery({ eventPage: 1, eventPageSize: nextSize });
            } else {
              setQuery({ eventPage: nextPage });
            }
          },
        }}
        locale={{ emptyText: t("board.empty") }}
      />

      <PendingEventFormModal
        open={formOpen}
        editing={editing}
        adminUserId={userId}
        onClose={() => setFormOpen(false)}
        onSaved={() => load()}
      />
      <PendingEventDetailModal
        open={detail !== null}
        event={detail}
        onClose={() => setDetail(null)}
        onDelete={(event) => void remove(event)}
        onEdit={openEdit}
      />
    </section>
  );
}
