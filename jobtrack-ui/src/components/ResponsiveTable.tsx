import { useEffect, useState, type Key, type ReactNode } from "react";
import {
  Checkbox,
  Empty,
  Pagination,
  Radio,
  Spin,
  Table,
  type TableProps,
} from "antd";
import type { ColumnType, ColumnsType } from "antd/es/table";
import { useMediaQuery } from "../hooks/useMediaQuery";
import { useI18n } from "../i18n";

/**
 * 统一响应式表格：
 * - 桌面端保持 Ant Design Table 原样；
 * - 手机 / 平板（<= 1180px）将每一行重新排布成投递条目样式的卡片：
 *   顶部主信息、中间字段信息、底部操作区，字段模块宽高由内容决定。
 */
export function ResponsiveTable<RecordType extends object = Record<string, unknown>>(
  props: TableProps<RecordType>,
) {
  const compact = useMediaQuery("(max-width: 1180px)");
  const { t } = useI18n();
  const [clientPage, setClientPage] = useState(1);
  const [clientPageSize, setClientPageSize] = useState(10);
  const allRows = (props.dataSource ?? []) as RecordType[];
  const disabled = props.pagination === false;
  const controlled = Boolean(props.pagination && typeof props.pagination === "object");
  const clientPaged = !disabled && !controlled;

  useEffect(() => {
    if (!clientPaged) return;
    const maxPage = Math.max(1, Math.ceil(allRows.length / clientPageSize));
    if (clientPage > maxPage) {
      setClientPage(maxPage);
    }
  }, [allRows.length, clientPage, clientPageSize, clientPaged]);

  // 所有分页表格统一展示总条数、每页条数切换、页码与快速跳页；
  // 未传分页配置的表格补充前端分页，只有一页时自动隐藏分页条。
  type PaginationConfig = NonNullable<
    Exclude<TableProps<RecordType>["pagination"], boolean>
  >;
  let pagination: PaginationConfig | false | undefined;
  let dataSource: TableProps<RecordType>["dataSource"] = props.dataSource;
  if (disabled) {
    pagination = false;
  } else if (controlled) {
    const config = props.pagination as PaginationConfig;
    const pageSize = config.pageSize ?? 10;
    const total = config.total ?? allRows.length;
    const clientPagedConfig = config.total === undefined;
    const maxPage = Math.max(1, Math.ceil(total / pageSize));
    const current = clientPagedConfig
      ? Math.min(Math.max(1, config.current ?? 1), maxPage)
      : Math.max(1, config.current ?? 1);
    if (clientPagedConfig) {
      dataSource = allRows.slice((current - 1) * pageSize, current * pageSize);
    }
    pagination = {
      ...config,
      current,
      pageSize,
      total,
      showSizeChanger: true,
      showQuickJumper: true,
      pageSizeOptions: [10, 20, 50, 100],
      showTotal: (total: number) => `${total} ${t("common.items")}`,
    };
  } else {
    const start = (clientPage - 1) * clientPageSize;
    dataSource = allRows.slice(start, start + clientPageSize);
    pagination = {
      current: clientPage,
      pageSize: clientPageSize,
      total: allRows.length,
      showSizeChanger: true,
      showQuickJumper: true,
      pageSizeOptions: [10, 20, 50, 100],
      showTotal: (total: number) => `${total} ${t("common.items")}`,
      hideOnSinglePage: true,
      onChange: (page, size) => {
        if (size !== clientPageSize) {
          setClientPageSize(size);
          setClientPage(1);
        } else {
          setClientPage(page);
        }
      },
    };
  }
  const tableProps = { ...props, dataSource, pagination } as TableProps<RecordType>;
  if (!compact) {
    return <Table<RecordType> {...tableProps} />;
  }
  return <CompactTable<RecordType> {...tableProps} />;
}

function flattenColumns<RecordType>(
  columns: ColumnsType<RecordType> | undefined,
): ColumnType<RecordType>[] {
  const result: ColumnType<RecordType>[] = [];
  const visit = (items: ColumnsType<RecordType> | undefined) => {
    (items ?? []).forEach((column) => {
      if ("children" in column && Array.isArray(column.children)) {
        visit(column.children as ColumnsType<RecordType>);
        return;
      }
      result.push(column as ColumnType<RecordType>);
    });
  };
  visit(columns);
  return result;
}

function columnKey<RecordType>(column: ColumnType<RecordType>, index: number) {
  if (column.key !== undefined && column.key !== null) {
    return String(column.key);
  }
  if (typeof column.dataIndex === "string" || typeof column.dataIndex === "number") {
    return String(column.dataIndex);
  }
  return `col-${index}`;
}

function readValue(record: unknown, dataIndex: ColumnType<unknown>["dataIndex"]) {
  if (dataIndex === undefined || dataIndex === null) {
    return undefined;
  }
  if (Array.isArray(dataIndex)) {
    return dataIndex.reduce<unknown>((value, key) => {
      if (value === null || value === undefined) {
        return undefined;
      }
      if (typeof value === "object") {
        return (value as Record<string, unknown>)[String(key)];
      }
      return undefined;
    }, record);
  }
  if (typeof record === "object" && record !== null) {
    return (record as Record<string, unknown>)[String(dataIndex)];
  }
  return undefined;
}

function columnTitle<RecordType>(column: ColumnType<RecordType>): ReactNode {
  if (typeof column.title === "function") {
    return column.title({} as never);
  }
  return column.title;
}

function isActionColumn<RecordType>(column: ColumnType<RecordType>) {
  const key = String(column.key ?? "").toLowerCase();
  const dataIndex = Array.isArray(column.dataIndex)
    ? column.dataIndex.join(".").toLowerCase()
    : String(column.dataIndex ?? "").toLowerCase();
  const title = typeof column.title === "string" ? column.title : "";
  return key === "actions"
    || key === "action"
    || key === "operation"
    || dataIndex === "actions"
    || dataIndex === "operation"
    || /操作|actions?|operation|작업|действ/i.test(title);
}

function CompactTable<RecordType extends object>(props: TableProps<RecordType>) {
  const rows = (props.dataSource ?? []) as RecordType[];
  const columns = flattenColumns<RecordType>(props.columns);
  const actionColumns = columns.filter((column) => isActionColumn(column));
  const contentColumns = columns.filter((column) => !isActionColumn(column));
  const primaryColumn = contentColumns[0] ?? columns[0];
  const metaColumns = contentColumns.filter((column) => column !== primaryColumn);

  const rowSelection = props.rowSelection;
  const [internalSelected, setInternalSelected] = useState<Key[]>(
    () => (rowSelection?.defaultSelectedRowKeys as Key[] | undefined) ?? [],
  );
  const selectedKeys =
    (rowSelection?.selectedRowKeys as Key[] | undefined) ?? internalSelected;

  const rowKeyOf = (record: RecordType, index: number): Key => {
    const rawKey = props.rowKey ?? "key";
    if (typeof rawKey === "function") {
      return rawKey(record) as Key;
    }
    const value = (record as Record<string, unknown>)[String(rawKey)];
    return (value as Key | undefined) ?? index;
  };

  const selectRows = (keys: Key[]) => {
    if (rowSelection?.selectedRowKeys === undefined) {
      setInternalSelected(keys);
    }
    rowSelection?.onChange?.(
      keys,
      rows.filter((record, index) => keys.includes(rowKeyOf(record, index))),
      { type: "single" },
    );
  };

  const toggleRow = (record: RecordType, index: number, checked: boolean) => {
    const key = rowKeyOf(record, index);
    if (rowSelection?.type === "radio") {
      selectRows(checked ? [key] : []);
      return;
    }
    const next = checked
      ? Array.from(new Set([...selectedKeys, key]))
      : selectedKeys.filter((item) => item !== key);
    selectRows(next);
  };

  const renderCell = (column: ColumnType<RecordType>, record: RecordType, index: number) => {
    const value = readValue(record, column.dataIndex);
    if (typeof column.render === "function") {
      const rendered = column.render(value, record, index);
      if (rendered === null || rendered === undefined || rendered === "") {
        return "—";
      }
      return rendered as ReactNode;
    }
    if (value === null || value === undefined || value === "") {
      return "—";
    }
    return String(value);
  };

  const isEmpty = rows.length === 0;
  const emptyNode = (props.locale?.emptyText ?? (
    <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} />
  )) as ReactNode;

  const pagination = props.pagination;
  let paginationNode: ReactNode = null;
  if (pagination && (pagination.total ?? rows.length) > 0) {
    const config = pagination;
    const total = config.total ?? rows.length;
    const shouldHide =
      Boolean(config.hideOnSinglePage)
      && total <= (config.pageSize ?? rows.length ?? 10);
    if (!shouldHide) {
      paginationNode = (
      <div className="responsive-table-pagination">
        <Pagination
          current={config.current}
          pageSize={config.pageSize}
          total={total}
          showSizeChanger={config.showSizeChanger}
          showQuickJumper={config.showQuickJumper}
          pageSizeOptions={config.pageSizeOptions as (string | number)[] | undefined}
          showTotal={config.showTotal}
          onChange={(page, pageSize) => config.onChange?.(page, pageSize)}
        />
      </div>
      );
    }
  }

  return (
    <div className={`responsive-table ${props.className ?? ""}`}>
      <Spin spinning={Boolean(props.loading)}>
        {isEmpty ? (
          <div className="responsive-table-empty">{emptyNode}</div>
        ) : (
          <div className="responsive-table-cards">
            {rows.map((record, index) => {
              const key = rowKeyOf(record, index);
              const rowClass =
                typeof props.rowClassName === "function"
                  ? props.rowClassName(record, index, 0)
                  : props.rowClassName;
              const selectionProps = rowSelection?.getCheckboxProps?.(record);
              const selected = selectedKeys.includes(key);
              return (
                <article key={key} className={`responsive-card ${rowClass ?? ""}`}>
                  <div className="responsive-card-top">
                    {rowSelection && columns.length > 0 && (
                      <div className="responsive-card-select">
                        {rowSelection.type === "radio" ? (
                          <Radio
                            checked={selected}
                            disabled={selectionProps?.disabled}
                            onChange={(event) => toggleRow(record, index, event.target.checked)}
                          />
                        ) : (
                          <Checkbox
                            checked={selected}
                            disabled={selectionProps?.disabled}
                            onChange={(event) => toggleRow(record, index, event.target.checked)}
                          />
                        )}
                      </div>
                    )}
                    {primaryColumn && (
                      <div className="responsive-card-primary">
                        {renderCell(primaryColumn, record, index)}
                      </div>
                    )}
                  </div>

                  {metaColumns.length > 0 && (
                    <div className="responsive-card-meta">
                      {metaColumns.map((column, columnIndex) => (
                        <span
                          key={columnKey(column, columnIndex)}
                          className="responsive-card-meta-item"
                        >
                          <span className="responsive-card-meta-label">
                            {columnTitle(column)}
                          </span>
                          <span className="responsive-card-meta-value">
                            {renderCell(column, record, index)}
                          </span>
                        </span>
                      ))}
                    </div>
                  )}

                  {actionColumns.length > 0 && (
                    <div className="responsive-card-actions">
                      {actionColumns.map((column, columnIndex) => (
                        <div
                          key={columnKey(column, columnIndex)}
                          className="responsive-card-action"
                        >
                          {renderCell(column, record, index)}
                        </div>
                      ))}
                    </div>
                  )}
                </article>
              );
            })}
          </div>
        )}
      </Spin>
      {paginationNode}
    </div>
  );
}
