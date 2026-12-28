import { useCallback, useEffect, useMemo, useState } from "react";
import { App as AntdApp, Button, Empty, Popconfirm, Spin, Tooltip, type TableColumnsType } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import { DeleteOutlined, FileTextOutlined, UndoOutlined } from "@ant-design/icons";
import { useSearchParams } from "react-router-dom";
import { trashApiFor } from "../api/trash";
import type { TrashItem } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusChip } from "../components/StatusChip";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate, notifyDataChanged } from "../utils/format";

export function TrashPage({ adminUserId }: { adminUserId?: string } = {}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const api = useMemo(() => trashApiFor(adminUserId), [adminUserId]);
  const [searchParams, setSearchParams] = useSearchParams();
  const rawPage = Number(searchParams.get("page"));
  const page = Number.isInteger(rawPage) && rawPage > 0 ? rawPage : 1;
  const rawPageSize = Number(searchParams.get("pageSize"));
  const pageSize = [10, 20, 50].includes(rawPageSize) ? rawPageSize : 10;
  const [items, setItems] = useState<TrashItem[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);

  const updateQuery = useCallback(
    (next: { page?: number; pageSize?: number }, replace = false) => {
      setSearchParams(
        (previous) => {
          const params = new URLSearchParams(previous);
          params.set("page", String(next.page ?? page));
          params.set("pageSize", String(next.pageSize ?? pageSize));
          return params;
        },
        { replace },
      );
    },
    [page, pageSize, setSearchParams],
  );

  useEffect(() => {
    if (!searchParams.get("page") || !searchParams.get("pageSize")) {
      updateQuery({ page, pageSize }, true);
    }
  }, [page, pageSize, searchParams, updateQuery]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const result = await api.list({ page, pageSize });
      if (result.items.length === 0 && result.total > 0 && page > 1) {
        updateQuery({ page: Math.max(1, Math.ceil(result.total / pageSize)), pageSize }, true);
        return;
      }
      setItems(result.items);
      setTotal(result.total);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [api, message, page, pageSize, updateQuery]);

  useEffect(() => {
    void load();
  }, [load]);

  const restore = async (item: TrashItem) => {
    try {
      await api.restore(item.id);
      message.success(t("trash.restored"));
      notifyDataChanged();
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const remove = async (item: TrashItem) => {
    try {
      await api.remove(item.id);
      message.success(t("trash.deleted"));
      notifyDataChanged();
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const empty = async () => {
    try {
      await api.empty();
      message.success(t("trash.cleared"));
      notifyDataChanged();
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const columns: TableColumnsType<TrashItem> = [
    {
      title: t("field.company"),
      dataIndex: "companyName",
      render: (value: string, record) => (
        <div className="company-sub-wrap">
          <strong>{value}</strong>
          <span className="muted">{t(`category.${record.category}`)}</span>
        </div>
      ),
    },
    {
      title: t("field.status"),
      dataIndex: "status",
      width: 120,
      render: (value) => <StatusChip status={value} compact />,
    },
    {
      title: t("field.appliedAt"),
      dataIndex: "appliedAt",
      width: 130,
      render: (value: string) => formatDate(value),
    },
    {
      title: t("field.deletedAt"),
      dataIndex: "deletedAt",
      width: 150,
      render: (value: string) => formatDate(value, true),
    },
    {
      title: t("common.actions"),
      width: 100,
      align: "center",
      fixed: "right",
      render: (_, record) => (
        <div className="row-actions">
          <Tooltip title={t("trash.restore")}>
            <Button
              type="text"
              size="small"
              icon={<UndoOutlined />}
              onClick={() => void restore(record)}
            />
          </Tooltip>
          <Tooltip title={t("common.delete")}>
            <span className="table-action-wrap">
              <Popconfirm
                title={t("trash.deleteConfirm", { name: record.companyName })}
                onConfirm={() => void remove(record)}
                okText={t("common.confirm")}
                cancelText={t("common.cancel")}
              >
                <Button type="text" size="small" danger icon={<DeleteOutlined />} />
              </Popconfirm>
            </span>
          </Tooltip>
        </div>
      ),
    },
  ];

  const clearAction = items.length > 0 ? (
    <Popconfirm
      title={t("trash.clearConfirm")}
      onConfirm={() => void empty()}
      okText={t("common.confirm")}
      cancelText={t("common.cancel")}
    >
      <Button danger icon={<DeleteOutlined />}>
        {t("trash.clear")}
      </Button>
    </Popconfirm>
  ) : undefined;

  return (
    <>
      {adminUserId ? (
        <div className="admin-embedded-actions">{clearAction}</div>
      ) : (
        <PageHeader
          eyebrow={t("nav.trash")}
          title={t("trash.title")}
          subtitle={t("trash.subtitle")}
          actions={clearAction}
        />
      )}

      {loading ? (
        <div className="page-loading">
          <Spin />
        </div>
      ) : items.length === 0 ? (
        <Empty
          image={<div className="empty-mark"><FileTextOutlined /></div>}
          description={
            <div className="empty-copy">
              <strong>{t("trash.empty")}</strong>
              <span>{t("trash.emptyHint")}</span>
            </div>
          }
        />
      ) : (
        <section className="ledger-panel">
          <ResponsiveTable
            rowKey="id"
            size="middle"
            className="ledger-table"
            columns={columns}
            dataSource={items}
            pagination={{
              current: page,
              pageSize,
              total,
              showSizeChanger: true,
              showQuickJumper: true,
              pageSizeOptions: ["10", "20", "50"],
              onChange: (nextPage, nextPageSize) => {
                if (nextPageSize !== pageSize) {
                  updateQuery({ page: 1, pageSize: nextPageSize });
                } else {
                  updateQuery({ page: nextPage, pageSize: nextPageSize });
                }
              },
            }}
            scroll={{ x: "max-content" }}
          />
        </section>
      )}
    </>
  );
}
