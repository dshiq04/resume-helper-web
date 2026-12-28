import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  App as AntdApp, Button, Checkbox, DatePicker, Empty, Form, Input, Modal, Popconfirm, Segmented, Select, Space, Tag, Tooltip, Typography } from "antd";
import { ResponsiveTable } from "./ResponsiveTable";
import { DeleteOutlined } from "@ant-design/icons";
import type { ColumnsType } from "antd/es/table";
import dayjs, { type Dayjs } from "dayjs";
import { adminApi } from "../api/admin";
import { applicationApi } from "../api/applications";
import { collectionApiFor } from "../api/collections";
import type {
  Application,
  ApplicationCollection,
  ApplicationCollectionItem,
  Category,
  Status,
} from "../api/types";
import { StatusChip } from "./StatusChip";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate } from "../utils/format";
import { uuidv4 } from "../utils/uuid";

interface BasicValues {
  name: string;
  range: [Dayjs, Dayjs];
  isPublic: boolean;
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

const CATEGORY_OPTIONS: Category[] = ["spring", "autumn", "internship", "social"];

/**
 * 投递集编辑弹窗：父子表结构。
 *
 * <p>上方为父表基本信息（名称、有效期、公开方式、密码、评论设置）；
 * 下方为子表投递列表，支持搜索、类型筛选、分页，行尾可删除；
 * 表头上方提供「新增投递」，打开投递选择表格后批量加入。</p>
 */
export function CollectionEditModal({
  open,
  collection,
  adminUserId,
  onClose,
  onSaved,
}: {
  open: boolean;
  collection: { id: string; name: string } | null;
  /** 管理员代管指定用户时传入用户 ID，接口切换到目标用户工作区。 */
  adminUserId?: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const collectionClient = useMemo(() => collectionApiFor(adminUserId), [adminUserId]);
  const [form] = Form.useForm<BasicValues>();
  // 记录弹窗是否曾经打开过：首次挂载时表单尚未挂载，不能调用 form 方法。
  const hasOpenedRef = useRef(false);
  const [detail, setDetail] = useState<ApplicationCollection | null>(null);
  const [saving, setSaving] = useState(false);
  const [requestId, setRequestId] = useState(() => uuidv4());

  const [items, setItems] = useState<ApplicationCollectionItem[]>([]);
  const [itemTotal, setItemTotal] = useState(0);
  const [itemPage, setItemPage] = useState(1);
  const [itemPageSize, setItemPageSize] = useState(10);
  const [itemSearch, setItemSearch] = useState("");
  const [itemCategory, setItemCategory] = useState<Category | "all">("all");
  const [itemsLoading, setItemsLoading] = useState(false);

  const [addOpen, setAddOpen] = useState(false);
  const [candidates, setCandidates] = useState<Application[]>([]);
  const [candidateTotal, setCandidateTotal] = useState(0);
  const [candidatePage, setCandidatePage] = useState(1);
  const [candidatePageSize, setCandidatePageSize] = useState(10);
  const [candidateSearch, setCandidateSearch] = useState("");
  const [candidateCategory, setCandidateCategory] = useState<Category | "all">("all");
  const [candidateLoading, setCandidateLoading] = useState(false);
  const [selectedCandidateKeys, setSelectedCandidateKeys] = useState<string[]>([]);
  const [adding, setAdding] = useState(false);

  // 弹窗未打开时表单尚未挂载，传入 undefined 避免触发 useForm 未连接警告。
  const isPublic = Form.useWatch("isPublic", open ? form : undefined) ?? true;
  const allowComment = Form.useWatch("allowComment", open ? form : undefined) ?? true;
  const enabledLocked = Boolean(detail?.enabled) && !adminUserId;

  useEffect(() => {
    if (!open || !collection) return;
    let active = true;
    void collectionClient
      .get(collection.id)
      .then((data) => {
        if (!active) return;
        setDetail(data);
        form.setFieldsValue({
          name: data.name,
          range: [dayjs(data.startAt), dayjs(data.endAt)],
          isPublic: data.isPublic,
          password: data.password ?? "",
          allowComment: data.allowComment,
          allowAnonymousComment: data.allowAnonymousComment,
        });
      })
      .catch((error) => message.error(errorMessage(error)));
    return () => {
      active = false;
    };
  }, [collection, collectionClient, form, message, open]);

  // 关闭动画结束后再清空父子表数据，避免关闭过程中内容立即消失。
  useEffect(() => {
    if (open) {
      hasOpenedRef.current = true;
      return;
    }
    // 弹窗从未打开过时表单还没挂载，跳过清理，避免触发 useForm 未连接警告。
    if (!hasOpenedRef.current) return;
    const timer = window.setTimeout(() => {
      form.resetFields();
      setDetail(null);
      setItems([]);
      setItemTotal(0);
      setItemPage(1);
      setItemSearch("");
      setItemCategory("all");
      setAddOpen(false);
      setCandidates([]);
      setCandidateTotal(0);
      setCandidatePage(1);
      setCandidateSearch("");
      setCandidateCategory("all");
      setSelectedCandidateKeys([]);
      setRequestId(uuidv4());
    }, 250);
    return () => window.clearTimeout(timer);
  }, [form, open]);

  const loadItems = useCallback(async () => {
    if (!open || !collection) return;
    setItemsLoading(true);
    try {
      const result = await collectionClient.items(collection.id, {
        search: itemSearch || undefined,
        category: itemCategory === "all" ? undefined : itemCategory,
        page: itemPage,
        pageSize: itemPageSize,
      });
      setItems(result.items);
      setItemTotal(result.total);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setItemsLoading(false);
    }
  }, [collection, collectionClient, itemCategory, itemPage, itemPageSize, itemSearch, message, open]);

  useEffect(() => {
    void loadItems();
  }, [loadItems]);

  const loadCandidates = useCallback(async () => {
    if (!open || !addOpen || !collection) return;
    setCandidateLoading(true);
    try {
      const params = {
        search: candidateSearch || undefined,
        category: candidateCategory,
        page: candidatePage,
        pageSize: candidatePageSize,
      };
      const result = adminUserId
        ? await adminApi.applications(adminUserId, params)
        : await applicationApi.list(params);
      setCandidates(result.items);
      setCandidateTotal(result.total);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setCandidateLoading(false);
    }
  }, [addOpen, adminUserId, candidateCategory, candidatePage, candidatePageSize, candidateSearch,
    collection, message, open]);

  useEffect(() => {
    void loadCandidates();
  }, [loadCandidates]);

  const saveBasic = async () => {
    if (!collection) return;
    try {
      const values = await form.validateFields();
      setSaving(true);
      const updated = await collectionClient.update(collection.id, {
        name: values.name.trim(),
        // 本地墙上时间，避免后端 LocalDateTime 丢弃 Z 后有效期整体偏移。
        startAt: values.range[0].format("YYYY-MM-DDTHH:mm:ss"),
        endAt: values.range[1].format("YYYY-MM-DDTHH:mm:ss"),
        isPublic: values.isPublic,
        password: values.isPublic ? undefined : values.password,
        allowComment: values.allowComment,
        allowAnonymousComment: values.allowComment && values.allowAnonymousComment,
      }, requestId);
      setDetail(updated);
      // 成功后为下一次修改准备新的请求 ID；失败重试仍沿用当前 ID。
      setRequestId(uuidv4());
      message.success(t("collection.saved"));
      onSaved();
      // 保存成功后先关闭窗口，弹窗卸载时会清除全部表单与列表状态。
      onClose();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  const removeItem = async (item: ApplicationCollectionItem) => {
    if (!collection || enabledLocked) return;
    try {
      await collectionClient.removeItem(collection.id, item.id);
      message.success(t("collection.itemRemoved"));
      // 当前页删空后回退一页，避免停留在空页。
      if (items.length === 1 && itemPage > 1) {
        setItemPage((page) => page - 1);
      } else {
        await loadItems();
      }
      onSaved();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const openAdd = () => {
    setSelectedCandidateKeys([]);
    setCandidateSearch("");
    setCandidateCategory("all");
    setCandidatePage(1);
    setAddOpen(true);
  };

  /** 关闭新增投递弹窗：先关闭，再清除搜索、筛选与选中数据。 */
  const closeAdd = () => {
    setAddOpen(false);
    setSelectedCandidateKeys([]);
    setCandidateSearch("");
    setCandidateCategory("all");
    setCandidatePage(1);
    setCandidates([]);
    setCandidateTotal(0);
  };

  const addSelected = async () => {
    // 前端先校验是否选中；后端仍会逐条校验投递存在与是否重复。
    if (!collection) return;
    if (selectedCandidateKeys.length === 0) {
      message.warning(t("collection.selectAtLeastOne"));
      return;
    }
    setAdding(true);
    try {
      await collectionClient.addItems(collection.id, selectedCandidateKeys);
      message.success(t("collection.itemsAdded", { count: selectedCandidateKeys.length }));
      closeAdd();
      await loadItems();
      onSaved();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setAdding(false);
    }
  };

  const itemColumns: ColumnsType<ApplicationCollectionItem> = [
    {
      title: t("field.company"),
      key: "company",
      render: (_, item) => (
        <div className="share-app-cell">
          <strong>{item.application.companyName}</strong>
          <span className="muted">{item.application.position || "—"}</span>
        </div>
      ),
    },
    {
      title: t("field.category"),
      key: "category",
      width: 90,
      render: (_, item) => (
        <span className="text-chip">{t(`category.${item.application.category}`)}</span>
      ),
    },
    {
      title: t("field.status"),
      key: "status",
      width: 120,
      render: (_, item) => <StatusChip status={item.application.status} compact />,
    },
    {
      title: t("field.appliedAt"),
      key: "appliedAt",
      width: 120,
      render: (_, item) => formatDate(item.application.appliedAt),
    },
    {
      title: t("common.actions"),
      key: "actions",
      width: 80,
      align: "center",
      fixed: "right",
      render: (_, item) => (
        <Tooltip
          title={enabledLocked ? t("share.manage.enabledLocked") : t("common.delete")}
        >
          <span className="table-action-wrap">
            <Popconfirm
              title={t("collection.removeItemConfirm")}
              okText={t("common.delete")}
              cancelText={t("common.cancel")}
              onConfirm={() => void removeItem(item)}
              disabled={enabledLocked}
            >
              <Button
                size="small"
                type="text"
                danger
                icon={<DeleteOutlined />}
                disabled={enabledLocked}
              />
            </Popconfirm>
          </span>
        </Tooltip>
      ),
    },
  ];

  const candidateColumns: ColumnsType<Application> = [
    {
      title: t("field.company"),
      key: "company",
      render: (_, record) => (
        <div className="share-app-cell">
          <strong>{record.companyName}</strong>
          <span className="muted">{record.position || "—"}</span>
        </div>
      ),
    },
    {
      title: t("field.category"),
      key: "category",
      width: 90,
      render: (_, record) => (
        <span className="text-chip">{t(`category.${record.category}`)}</span>
      ),
    },
    {
      title: t("field.status"),
      key: "status",
      width: 120,
      render: (_, record) => <StatusChip status={record.status as Status} compact />,
    },
    {
      title: t("field.appliedAt"),
      key: "appliedAt",
      width: 120,
      render: (_, record) => formatDate(record.appliedAt),
    },
  ];

  return (
    <Modal
      open={open}
      title={t("collection.editTitle", { name: detail?.name || collection?.name || "" })}
      width={996}
      onCancel={onClose}
      footer={[
        <Button key="close" onClick={onClose}>
          {t("common.close")}
        </Button>,
        <Button key="save" type="primary" loading={saving} onClick={() => void saveBasic()}>
          {t("common.save")}
        </Button>,
      ]}
    >
      <Form form={form} layout="vertical" className="collection-basic-form">
        <div className="collection-basic-grid">
          <Form.Item
            name="name"
            label={t("collection.name")}
            rules={[{ required: true, whitespace: true, message: t("collection.nameRequired") }]}
          >
            <Input maxLength={128} />
          </Form.Item>
          <Form.Item
            name="range"
            label={t("collection.range")}
            rules={[{ required: true, message: t("collection.rangeRequired") }]}
          >
            <DatePicker.RangePicker
              showTime
              style={{ width: "100%" }}
              placeholder={[t("share.startAt"), t("share.endAt")]}
            />
          </Form.Item>
          <Form.Item
            name="isPublic"
            label={t("collection.visibility")}
            required
            getValueProps={(value) => ({ value: value ? "public" : "private" })}
            normalize={(value) => value === "public"}
          >
            <Segmented
              block
              options={[
                { label: t("collection.public"), value: "public" },
                { label: t("collection.private"), value: "private" },
              ]}
            />
          </Form.Item>
          {!isPublic && (
            <Form.Item
              name="password"
              label={t("share.password")}
              rules={[
                { required: true, whitespace: true, message: t("share.passwordRequired") },
                { max: 6, message: t("share.passwordMax") },
              ]}
            >
              <Input maxLength={6} autoComplete="off" />
            </Form.Item>
          )}
          <Form.Item label={t("share.manage.comments")}>
            <Space direction="vertical" size={8}>
              <Form.Item name="allowComment" valuePropName="checked" noStyle>
                <Checkbox>{t("share.allowComment")}</Checkbox>
              </Form.Item>
              <Form.Item name="allowAnonymousComment" valuePropName="checked" noStyle>
                <Checkbox disabled={!allowComment}>
                  {t("share.allowAnonymousComment")}
                </Checkbox>
              </Form.Item>
            </Space>
          </Form.Item>
        </div>
      </Form>

      <div className="collection-items-panel">
        <div className="collection-items-toolbar">
          <Input.Search
            allowClear
            value={itemSearch}
            placeholder={t("dash.searchPlaceholder")}
            style={{ width: 260 }}
            onChange={(event) => setItemSearch(event.target.value)}
            onSearch={(value) => {
              setItemSearch(value.trim());
              setItemPage(1);
            }}
          />
          <Select
            value={itemCategory}
            style={{ width: 140 }}
            onChange={(value) => {
              setItemCategory(value);
              setItemPage(1);
            }}
            options={[
              { value: "all", label: t("common.all") },
              ...CATEGORY_OPTIONS.map((value) => ({
                value,
                label: t(`category.${value}`),
              })),
            ]}
          />
          <Typography.Text type="secondary">
            {t("collection.itemCount", { count: itemTotal })}
          </Typography.Text>
          <Button type="primary" onClick={openAdd}>
            {t("collection.addItems")}
          </Button>
        </div>

        <ResponsiveTable
          rowKey="id"
          size="small"
          className="ledger-table"
          loading={itemsLoading}
          columns={itemColumns}
          dataSource={items}
          scroll={{ x: "max-content" }}
          locale={{ emptyText: <Empty description={t("collection.emptyItems")} /> }}
          pagination={{
            current: itemPage,
            pageSize: itemPageSize,
            total: itemTotal,
            showSizeChanger: true,
            showQuickJumper: true,
            pageSizeOptions: [10, 20, 50],
            onChange: (page, size) => {
              if (size !== itemPageSize) {
                setItemPageSize(size);
                setItemPage(1);
              } else {
                setItemPage(page);
              }
            },
          }}
        />
      </div>

      <Modal
        open={addOpen}
        title={t("collection.addTitle")}
        width={860}
        onCancel={closeAdd}
        footer={[
          <Button key="cancel" onClick={closeAdd}>
            {t("common.cancel")}
          </Button>,
          <Button
            key="add"
            type="primary"
            loading={adding}
            disabled={selectedCandidateKeys.length === 0}
            onClick={() => void addSelected()}
          >
            {t("collection.add")}
          </Button>,
        ]}
      >
        <div className="collection-items-toolbar">
          <Input.Search
            allowClear
            value={candidateSearch}
            placeholder={t("dash.searchPlaceholder")}
            style={{ width: 260 }}
            onChange={(event) => setCandidateSearch(event.target.value)}
            onSearch={(value) => {
              setCandidateSearch(value.trim());
              setCandidatePage(1);
            }}
          />
          <Select
            value={candidateCategory}
            style={{ width: 140 }}
            onChange={(value) => {
              setCandidateCategory(value);
              setCandidatePage(1);
            }}
            options={[
              { value: "all", label: t("common.all") },
              ...CATEGORY_OPTIONS.map((value) => ({
                value,
                label: t(`category.${value}`),
              })),
            ]}
          />
          <Tag color="blue">
            {t("collection.selectedCount", { count: selectedCandidateKeys.length })}
          </Tag>
        </div>
        <ResponsiveTable
          rowKey="id"
          size="small"
          className="ledger-table"
          loading={candidateLoading}
          columns={candidateColumns}
          dataSource={candidates}
          rowSelection={{
            selectedRowKeys: selectedCandidateKeys,
            onChange: (keys) => setSelectedCandidateKeys(keys as string[]),
          }}
          pagination={{
            current: candidatePage,
            pageSize: candidatePageSize,
            total: candidateTotal,
            showSizeChanger: true,
            showQuickJumper: true,
            pageSizeOptions: [10, 20, 50],
            onChange: (page, size) => {
              if (size !== candidatePageSize) {
                setCandidatePageSize(size);
                setCandidatePage(1);
              } else {
                setCandidatePage(page);
              }
            },
          }}
        />
      </Modal>
    </Modal>
  );
}
