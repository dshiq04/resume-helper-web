import { useCallback, useEffect, useMemo, useState } from "react";
import {
  App as AntdApp, Avatar, Button, Checkbox, DatePicker, Dropdown, Empty, Input, Modal, Popconfirm, Select, Space, Tag, Tooltip, Typography } from "antd";
import { ResponsiveTable } from "../components/ResponsiveTable";
import type { MenuProps } from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  CheckCircleOutlined,
  CopyOutlined,
  DeleteOutlined,
  DownOutlined,
  EditOutlined,
  EyeOutlined,
  MessageOutlined,
  QrcodeOutlined,
  ReloadOutlined,
  StopOutlined,
  UserOutlined,
} from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import { adminApi } from "../api/admin";
import { shareApi, sharePageUrl, type ShareLinkListParams } from "../api/share";
import type { ShareInfo, ShareLinkDetail, ShareLinkManage } from "../api/types";
import { CollectionEditModal } from "../components/CollectionEditModal";
import { PageHeader } from "../components/PageHeader";
import { ShareInfoModal } from "../components/ShareInfoModal";
import { StatusChip } from "../components/StatusChip";
import { useTableQuery } from "../hooks/useTableQuery";
import { useI18n } from "../i18n";
import { copyText } from "../utils/clientInfo";
import { errorMessage } from "../utils/errors";
import { uuidv4 } from "../utils/uuid";

type ShareStatusFilter = "all" | "enabled" | "disabled";
type ShareTypeFilter = "all" | "application" | "collection";

/**
 * 投递分享管理页（主菜单）：集中查看与本人创建、管理的所有分享链接。
 *
 * <p>提供关键字搜索、状态与类型筛选、查看评论（含赞/踩人数与人员信息）、
 * 修改限时范围与公开方式、关闭 / 重新启用，以及在新标签页预览访客视角的分享页。
 * 已开启的链接禁止修改与删除，需先关闭。</p>
 */
export function ShareManagePage({ adminUserId }: { adminUserId?: string } = {}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  // 管理员查看指定用户的分享时，复用同一套界面，仅切换数据接口。
  const shareClient = useMemo(
    () =>
      adminUserId
        ? {
            listAll: (params: ShareLinkListParams) =>
              adminApi.userShareLinks(adminUserId, params),
            update: (
              uuid: string,
              input: Parameters<typeof shareApi.update>[1],
              requestId?: string,
            ) => adminApi.updateUserShareLink(adminUserId, uuid, input, requestId),
            remove: (uuid: string, requestId?: string) =>
              adminApi.deleteUserShareLink(adminUserId, uuid, requestId),
            batchClose: (uuids: string[], requestId?: string) =>
              adminApi.batchCloseUserShareLinks(adminUserId, uuids, requestId),
            batchReopen: (uuids: string[], requestId?: string) =>
              adminApi.batchReopenUserShareLinks(adminUserId, uuids, requestId),
            batchDelete: (uuids: string[], requestId?: string) =>
              adminApi.batchDeleteUserShareLinks(adminUserId, uuids, requestId),
            detail: (uuid: string) => adminApi.userShareLinkDetail(adminUserId, uuid),
            info: (id: string) => adminApi.userShareLinkInfo(adminUserId, id),
          }
        : shareApi,
    [adminUserId],
  );
  // 搜索、状态、类型与分页同步到地址栏，刷新/分享链接可还原当前查询。
  const [query, setQuery] = useTableQuery<{
    search: string;
    status: ShareStatusFilter;
    type: ShareTypeFilter;
    page: number;
    pageSize: number;
  }>({
    search: "",
    status: "all",
    type: "all",
    page: 1,
    pageSize: 10,
  });
  const page = Number.isInteger(query.page) && query.page > 0 ? query.page : 1;
  const pageSize = [10, 20, 50].includes(query.pageSize) ? query.pageSize : 10;
  const search = query.search;
  const statusFilter: ShareStatusFilter =
    query.status === "enabled" || query.status === "disabled" ? query.status : "all";
  const typeFilter: ShareTypeFilter =
    query.type === "application" || query.type === "collection" ? query.type : "all";
  const [searchInput, setSearchInput] = useState(search);

  useEffect(() => {
    setSearchInput(search);
  }, [search]);

  const [links, setLinks] = useState<ShareLinkManage[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState<ShareLinkManage | null>(null);
  const [editingCollection, setEditingCollection] = useState<ShareLinkManage | null>(null);
  const [detail, setDetail] = useState<ShareLinkDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [shareInfo, setShareInfo] = useState<ShareInfo | null>(null);
  const [sharingId, setSharingId] = useState<string | null>(null);
  const [selectedRowKeys, setSelectedRowKeys] = useState<string[]>([]);
  const [batchLoading, setBatchLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const data = await shareClient.listAll({
        page,
        pageSize,
        search: search || undefined,
        status: statusFilter === "all" ? undefined : statusFilter,
        type: typeFilter === "all" ? undefined : typeFilter,
      });
      // 当前页被删空或筛选后页码越界时自动回退到最后一页。
      if (data.items.length === 0 && data.total > 0 && page > 1) {
        setQuery({ page: Math.max(1, Math.ceil(data.total / pageSize)) });
        return;
      }
      setLinks(data.items);
      setTotal(data.total);
      setSelectedRowKeys((current) =>
        current.filter((key) => data.items.some((link) => link.id === key)),
      );
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [message, page, pageSize, search, setQuery, shareClient, statusFilter, typeFilter]);

  useEffect(() => {
    void load();
  }, [load]);

  const openComments = async (link: ShareLinkManage) => {
    setDetailLoading(true);
    try {
      setDetail(await shareClient.detail(link.shareUuid));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setDetailLoading(false);
    }
  };

  /**
   * 分享操作：按分享记录 ID 请求后端校验（分享记录 → 投递记录 → 未公开密码），
   * 全部通过后弹窗展示二维码、分享链接与访问密码。
   */
  const openShare = async (link: ShareLinkManage) => {
    setSharingId(link.id);
    try {
      setShareInfo(await shareClient.info(link.id));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSharingId(null);
    }
  };

  const toggleEnabled = async (link: ShareLinkManage, enabled: boolean) => {
    try {
      await shareClient.update(link.shareUuid, { enabled }, uuidv4());
      message.success(enabled ? t("share.manage.reopened") : t("share.manage.closed"));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  /**
   * 打开编辑窗口：普通用户修改已开启链接前需先关闭；管理员代管不受限制。
   */
  const startEdit = (link: ShareLinkManage) => {
    if (link.enabled && !adminUserId) {
      message.warning(t("share.manage.enabledLocked"));
      return;
    }
    if (link.shareType === "collection") {
      setEditingCollection(link);
    } else {
      setEditing(link);
    }
  };

  const remove = async (link: ShareLinkManage) => {
    try {
      await shareClient.remove(link.shareUuid);
      message.success(t("share.manage.deleted"));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  /**
   * 删除确认弹窗：已开启的链接直接提示先关闭；已关闭的链接再由后端依次校验
   * 链接存在 → 投递存在 → 链接已关闭，全部通过才真删除（连带评论与赞踩记录，
   * 并清理 Redis）；点击「取消」不做任何操作。
   */
  const confirmDelete = (link: ShareLinkManage) => {
    if (link.enabled && !adminUserId) {
      message.warning(t("share.manage.enabledLocked"));
      return;
    }
    Modal.confirm({
      title: t("share.manage.deleteTitle"),
      content: t("share.manage.deleteConfirm"),
      okText: t("common.delete"),
      okButtonProps: { danger: true },
      cancelText: t("common.cancel"),
      onOk: () => remove(link),
    });
  };

  const copyLink = (link: ShareLinkManage) => {
    void copyText(sharePageUrl(link.shareUuid));
    message.success(t("common.copied"));
  };

  const selectedIdSet = useMemo(() => new Set(selectedRowKeys.map(String)), [selectedRowKeys]);
  const selectedLinks = useMemo(
    () => links.filter((link) => selectedIdSet.has(link.id)),
    [links, selectedIdSet],
  );
  const selectedEnabledLinks = selectedLinks.filter((link) => link.enabled);
  const selectedClosedLinks = selectedLinks.filter((link) => !link.enabled);

  /** 统一执行批量操作：单事务提交 + 单个 requestId，结束后刷新列表与选中状态。 */
  const runBatch = async (
    action: "close" | "reopen" | "delete",
    uuids: string[],
    successText: string,
  ) => {
    setBatchLoading(true);
    try {
      const requestId = uuidv4();
      if (action === "close") {
        await shareClient.batchClose(uuids, requestId);
      } else if (action === "reopen") {
        await shareClient.batchReopen(uuids, requestId);
      } else {
        await shareClient.batchDelete(uuids, requestId);
      }
      message.success(successText);
      setSelectedRowKeys([]);
      await load();
    } catch (error) {
      message.error(errorMessage(error));
      await load();
    } finally {
      setBatchLoading(false);
    }
  };

  const batchClose = () => {
    if (selectedEnabledLinks.length === 0) return;
    const uuids = selectedEnabledLinks.map((link) => link.shareUuid);
    Modal.confirm({
      title: t("share.manage.batchCloseTitle"),
      content: t("share.manage.batchCloseConfirm", { count: uuids.length }),
      okText: t("common.confirm"),
      cancelText: t("common.cancel"),
      onOk: () =>
        runBatch(
          "close",
          uuids,
          t("share.manage.batchClosed", { count: uuids.length }),
        ),
    });
  };

  const batchReopen = () => {
    if (selectedClosedLinks.length === 0) return;
    const uuids = selectedClosedLinks.map((link) => link.shareUuid);
    Modal.confirm({
      title: t("share.manage.batchReopenTitle"),
      content: t("share.manage.batchReopenConfirm", { count: uuids.length }),
      okText: t("common.confirm"),
      cancelText: t("common.cancel"),
      onOk: () =>
        runBatch(
          "reopen",
          uuids,
          t("share.manage.batchReopened", { count: uuids.length }),
        ),
    });
  };

  const batchDelete = () => {
    if (selectedLinks.length === 0) return;
    if (selectedEnabledLinks.length > 0 && !adminUserId) {
      message.warning(t("share.manage.enabledLocked"));
      return;
    }
    const uuids = selectedLinks.map((link) => link.shareUuid);
    Modal.confirm({
      title: t("share.manage.batchDeleteTitle"),
      content: t("share.manage.batchDeleteConfirm", { count: uuids.length }),
      okText: t("common.delete"),
      okButtonProps: { danger: true },
      cancelText: t("common.cancel"),
      onOk: () =>
        runBatch(
          "delete",
          uuids,
          t("share.manage.batchDeleted", { count: uuids.length }),
        ),
    });
  };

  const batchMenuItems: MenuProps["items"] = [
    {
      key: "close",
      icon: <StopOutlined />,
      label: t("share.manage.batchClose"),
      disabled: selectedEnabledLinks.length === 0,
    },
    {
      key: "reopen",
      icon: <CheckCircleOutlined />,
      label: t("share.manage.batchReopen"),
      disabled: selectedClosedLinks.length === 0,
    },
    { type: "divider" },
    {
      key: "delete",
      icon: <DeleteOutlined />,
      label: t("share.manage.batchDelete"),
      danger: true,
      disabled:
        selectedLinks.length === 0
        || (!adminUserId && selectedEnabledLinks.length > 0),
    },
  ];

  const handleBatchMenu: MenuProps["onClick"] = ({ key }) => {
    if (key === "close") {
      batchClose();
    } else if (key === "reopen") {
      batchReopen();
    } else if (key === "delete") {
      batchDelete();
    }
  };

  const columns: ColumnsType<ShareLinkManage> = [
    {
      title: t("field.company"),
      key: "application",
      render: (_, link) =>
        link.shareType === "collection" ? (
          <div className="share-app-cell">
            <strong>{link.collectionName || link.companyName || t("common.unknown")}</strong>
            <span className="muted">
              <Tag color="blue" style={{ marginInlineEnd: 6 }}>{t("collection.tag")}</Tag>
              {t("collection.itemCount", { count: link.collectionItemCount ?? 0 })}
            </span>
          </div>
        ) : (
          <div className="share-app-cell">
            <strong>{link.companyName || t("common.unknown")}</strong>
            <span className="muted">
              {link.position || "—"} · {link.year ?? "—"} ·{" "}
              {link.category ? t(`category.${link.category}`) : "—"}
            </span>
          </div>
        ),
    },
    {
      title: t("field.status"),
      key: "state",
      width: 150,
      render: (_, link) => (
        <Space size={4} wrap>
          {link.enabled ? (
            <Tag color="green" icon={<CheckCircleOutlined />}>{t("share.manage.open")}</Tag>
          ) : (
            <Tag color="default" icon={<StopOutlined />}>{t("share.manage.closedTag")}</Tag>
          )}
          {!link.isPublic && <Tag color="orange">{t("share.manage.private")}</Tag>}
          {link.shareType === "collection" ? (
            <Tag color="blue">{t("collection.tag")}</Tag>
          ) : (
            link.status && <StatusChip status={link.status} compact />
          )}
        </Space>
      ),
    },
    {
      title: t("share.manage.range"),
      key: "range",
      width: 220,
      render: (_, link) => (
        <span className="muted">
          {link.startAt ? dayjs(link.startAt).format("YYYY-MM-DD HH:mm") : "∞"}
          {" → "}
          {link.endAt ? dayjs(link.endAt).format("YYYY-MM-DD HH:mm") : "∞"}
        </span>
      ),
    },
    {
      title: t("share.manage.stats"),
      key: "stats",
      width: 150,
      render: (_, link) => (
        <Space size={12}>
          <Tooltip title={t("share.like")}>
            <span>👍 {link.totalLikes}</span>
          </Tooltip>
          <Tooltip title={t("share.dislike")}>
            <span>👎 {link.totalDislikes}</span>
          </Tooltip>
          <Tooltip title={t("share.comments")}>
            <span>💬 {link.commentCount}</span>
          </Tooltip>
        </Space>
      ),
    },
    {
      title: t("common.actions"),
      key: "actions",
      width: 210,
      align: "center",
      fixed: "right",
      render: (_, link) => (
        <Space size={2} wrap>
          <Tooltip title={t("share.manage.viewComments")}>
            <Button
              size="small"
              type="text"
              icon={<MessageOutlined />}
              loading={detailLoading && detail?.shareUuid === link.shareUuid}
              onClick={() => void openComments(link)}
            />
          </Tooltip>
          <Tooltip title={t("share.manage.share")}>
            <Button
              size="small"
              type="text"
              icon={<QrcodeOutlined />}
              loading={sharingId === link.id}
              onClick={() => void openShare(link)}
            />
          </Tooltip>
          <Tooltip title={t("common.edit")}>
            <Button
              size="small"
              type="text"
              icon={<EditOutlined />}
              onClick={() => startEdit(link)}
            />
          </Tooltip>
          <Tooltip
            title={
              link.shareType === "collection"
                ? t("collection.preview")
                : t("share.manage.preview")
            }
          >
            <Button
              size="small"
              type="text"
              icon={<EyeOutlined />}
              onClick={() => window.open(sharePageUrl(link.shareUuid), "_blank")}
            />
          </Tooltip>
          <Tooltip title={t("common.copy")}>
            <Button
              size="small"
              type="text"
              icon={<CopyOutlined />}
              onClick={() => copyLink(link)}
            />
          </Tooltip>
          {link.enabled ? (
            <Tooltip title={t("share.manage.close")}>
              <span className="table-action-wrap">
                <Popconfirm
                  title={t("share.manage.closeConfirm")}
                  onConfirm={() => void toggleEnabled(link, false)}
                  okText={t("common.confirm")}
                  cancelText={t("common.cancel")}
                >
                  <Button size="small" type="text" danger icon={<StopOutlined />} />
                </Popconfirm>
              </span>
            </Tooltip>
          ) : (
            <Tooltip title={t("share.manage.reopen")}>
              <Button
                size="small"
                type="text"
                icon={<CheckCircleOutlined />}
                onClick={() => void toggleEnabled(link, true)}
              />
            </Tooltip>
          )}
          {/* 已开启的链接禁止删除，点击时由 confirmDelete 提示先关闭。 */}
          <Tooltip title={t("common.delete")}>
            <span className="table-action-wrap">
              <Button
                size="small"
                type="text"
                danger
                icon={<DeleteOutlined />}
                onClick={() => confirmDelete(link)}
              />
            </span>
          </Tooltip>
        </Space>
      ),
    },
  ];

  const shareActions = (
    <Space>
      <Dropdown
        trigger={["click"]}
        disabled={selectedRowKeys.length === 0 || batchLoading}
        menu={{ items: batchMenuItems, onClick: handleBatchMenu }}
      >
        <Button icon={<DownOutlined />} loading={batchLoading}>
          {t("share.manage.batchAction")}
          {selectedRowKeys.length > 0 ? ` (${selectedRowKeys.length})` : ""}
        </Button>
      </Dropdown>
      <Button icon={<ReloadOutlined />} onClick={() => void load()}>
        {t("common.refresh")}
      </Button>
    </Space>
  );

  return (
    <>
      {adminUserId ? (
        <div className="admin-embedded-actions">{shareActions}</div>
      ) : (
        <PageHeader
          eyebrow={t("nav.shares")}
          title={t("share.manage.title")}
          subtitle={t("share.manage.subtitle")}
          actions={shareActions}
        />
      )}

      <div className="ledger-toolbar compact-toolbar">
        <Input.Search
          className="toolbar-search"
          allowClear
          placeholder={t("share.manage.searchPlaceholder")}
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          onSearch={(value) => setQuery({ search: value.trim(), page: 1 })}
        />
        <Select
          className="toolbar-select"
          value={statusFilter}
          onChange={(value) => setQuery({ status: value as ShareStatusFilter, page: 1 })}
          options={[
            { value: "all", label: t("share.manage.statusAll") },
            { value: "enabled", label: t("share.manage.open") },
            { value: "disabled", label: t("share.manage.closedTag") },
          ]}
        />
        <Select
          className="toolbar-select"
          value={typeFilter}
          onChange={(value) => setQuery({ type: value as ShareTypeFilter, page: 1 })}
          options={[
            { value: "all", label: t("share.manage.typeAll") },
            { value: "application", label: t("share.manage.typeApplication") },
            { value: "collection", label: t("share.manage.typeCollection") },
          ]}
        />
        <span className="toolbar-count">
          {t("share.manage.totalCount", { count: total })}
        </span>
      </div>

      <section className="ledger-panel">
        <ResponsiveTable
          rowKey="id"
          rowSelection={{
            selectedRowKeys,
            onChange: (keys) => setSelectedRowKeys(keys.map(String)),
          }}
          columns={columns}
          dataSource={links}
          loading={loading}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: true,
            showQuickJumper: true,
            pageSizeOptions: ["10", "20", "50"],
            showTotal: (count) => t("share.manage.totalCount", { count }),
            onChange: (nextPage, nextPageSize) => {
              if (nextPageSize !== pageSize) {
                setQuery({ page: 1, pageSize: nextPageSize });
              } else {
                setQuery({ page: nextPage, pageSize: nextPageSize });
              }
            },
          }}
          scroll={{ x: "max-content" }}
          locale={{
            emptyText: <Empty description={t("share.manage.empty")} />,
          }}
        />
      </section>

      <ShareEditModal
        open={editing !== null}
        link={editing}
        adminUserId={adminUserId}
        onClose={() => setEditing(null)}
        onSaved={() => {
          setEditing(null);
          void load();
        }}
      />

      <CollectionEditModal
        open={editingCollection !== null && Boolean(editingCollection.collectionId)}
        collection={
          editingCollection?.collectionId
            ? {
                id: editingCollection.collectionId,
                name: editingCollection.collectionName || editingCollection.companyName,
              }
            : null
        }
        adminUserId={adminUserId}
        onClose={() => setEditingCollection(null)}
        onSaved={() => void load()}
      />

      <ShareInfoModal info={shareInfo} onClose={() => setShareInfo(null)} />

      <Modal
        open={detail !== null}
        title={t("share.manage.commentsTitle")}
        footer={null}
        onCancel={() => setDetail(null)}
        width={680}
      >
        {detail && <ShareCommentsPanel detail={detail} />}
      </Modal>
    </>
  );
}

/** 修改链接弹窗：限时范围（时间范围组件）、公开方式、评论与匿名评论开关。 */
function ShareEditModal({
  open,
  link,
  adminUserId,
  onClose,
  onSaved,
}: {
  open: boolean;
  link: ShareLinkManage | null;
  adminUserId?: string;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [range, setRange] = useState<[Dayjs, Dayjs] | null>(null);
  const [isPublic, setIsPublic] = useState(true);
  const [password, setPassword] = useState("");
  const [allowComment, setAllowComment] = useState(true);
  const [allowAnonymous, setAllowAnonymous] = useState(false);
  const [saving, setSaving] = useState(false);
  const [requestId, setRequestId] = useState(() => uuidv4());

  useEffect(() => {
    if (!open || !link) return;
    setRange(link.startAt && link.endAt ? [dayjs(link.startAt), dayjs(link.endAt)] : null);
    setIsPublic(link.isPublic);
    setPassword(link.password ?? "");
    setAllowComment(link.allowComment);
    setAllowAnonymous(link.allowAnonymousComment);
    setRequestId(uuidv4());
  }, [link, open]);

  // 关闭动画结束后再清空编辑数据，保证窗口仍有完整的退场过渡。
  useEffect(() => {
    if (open) return;
    const timer = window.setTimeout(() => {
      setRange(null);
      setIsPublic(true);
      setPassword("");
      setAllowComment(true);
      setAllowAnonymous(false);
      setRequestId(uuidv4());
    }, 250);
    return () => window.clearTimeout(timer);
  }, [open]);

  const save = async () => {
    if (!link) return;
    if (range && range[1].isBefore(range[0])) {
      message.error(t("board.endAfterStart"));
      return;
    }
    if (!isPublic && !password.trim()) {
      message.error(t("share.passwordRequired"));
      return;
    }
    setSaving(true);
    try {
      const input = {
        // 本地墙上时间，避免后端 LocalDateTime 丢弃 Z 后有效期偏移 8 小时。
        startAt: range ? range[0].startOf("day").format("YYYY-MM-DDTHH:mm:ss") : null,
        endAt: range ? range[1].endOf("day").format("YYYY-MM-DDTHH:mm:ss") : null,
        isPublic,
        // 公开链接可清除密码；未公开链接必须保留非空密码。
        password: isPublic ? "" : password,
        allowComment,
        allowAnonymousComment: allowAnonymous && allowComment,
      };
      if (adminUserId) {
        await adminApi.updateUserShareLink(adminUserId, link.shareUuid, input, requestId);
      } else {
        await shareApi.update(link.shareUuid, input, requestId);
      }
      setRequestId(uuidv4());
      message.success(t("share.manage.saved"));
      onSaved();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      title={t("share.manage.editTitle", { company: link?.companyName ?? "" })}
      okText={t("common.save")}
      cancelText={t("common.cancel")}
      confirmLoading={saving}
      onOk={() => void save()}
      onCancel={onClose}
    >
      <div className="share-edit-form">
        <div className="share-edit-row">
          <span className="share-edit-label">{t("share.range")}</span>
          <DatePicker.RangePicker
            showTime
            style={{ width: "100%" }}
            value={range}
            onChange={(value) => setRange(value && value[0] && value[1] ? [value[0], value[1]] : null)}
            placeholder={[t("share.startAt"), t("share.endAt")]}
          />
          <Typography.Text type="secondary" className="share-edit-hint">
            {t("share.manage.rangeHint")}
          </Typography.Text>
        </div>
        <div className="share-edit-row">
          <span className="share-edit-label">{t("share.manage.visibility")}</span>
          <Space direction="vertical" size={6} style={{ width: "100%" }}>
            <Checkbox checked={isPublic} onChange={(event) => setIsPublic(event.target.checked)}>
              {t("share.isPublic")}
            </Checkbox>
            {!isPublic && (
              <div>
                <Input.Password
                  value={password}
                  maxLength={6}
                  placeholder={t("share.passwordPlaceholder")}
                  autoComplete="new-password"
                  onChange={(event) => setPassword(event.target.value)}
                />
                <Typography.Text type="secondary" className="share-edit-hint">
                  {t("share.passwordHint")}
                </Typography.Text>
              </div>
            )}
          </Space>
        </div>
        <div className="share-edit-row">
          <span className="share-edit-label">{t("share.manage.comments")}</span>
          <Space direction="vertical" size={2}>
            <Checkbox checked={allowComment} onChange={(event) => setAllowComment(event.target.checked)}>
              {t("share.allowComment")}
            </Checkbox>
            <Checkbox
              checked={allowAnonymous && allowComment}
              disabled={!allowComment}
              onChange={(event) => setAllowAnonymous(event.target.checked)}
            >
              {t("share.allowAnonymousComment")}
            </Checkbox>
          </Space>
        </div>
      </div>
    </Modal>
  );
}

/** 评论查看面板：回复拍平同级展示（注明谁回复谁），二级默认收起。 */
function ShareCommentsPanel({ detail }: { detail: ShareLinkDetail }) {
  const { t } = useI18n();
  const [expanded, setExpanded] = useState<Set<string>>(new Set());

  if (detail.comments.length === 0) {
    return <Empty description={t("share.noComments")} />;
  }

  const toggle = (rootId: string) => {
    setExpanded((previous) => {
      const next = new Set(previous);
      if (next.has(rootId)) {
        next.delete(rootId);
      } else {
        next.add(rootId);
      }
      return next;
    });
  };

  /** 拍平某条顶级评论下的全部回复：二级及更深同级展示，并记录上级昵称。 */
  const flattenReplies = (root: SharedCommentNode) => {
    const items: { comment: SharedCommentNode; replyToName: string }[] = [];
    const walk = (node: SharedCommentNode) => {
      for (const child of node.children ?? []) {
        items.push({ comment: child, replyToName: node.nickname });
        walk(child);
      }
    };
    walk(root);
    return items;
  };

  const renderComment = (comment: SharedCommentNode, replyToName?: string) => (
    <div key={comment.id} className="share-manage-comment">
      <div className="share-manage-comment-head">
        <Avatar size={24} src={comment.avatarUrl || undefined} icon={<UserOutlined />} />
        <strong>{comment.nickname}</strong>
        {replyToName && (
          <span className="share-comment-reply-to">
            {t("share.replyingTo", { name: replyToName })}
          </span>
        )}
        {comment.anonymous && <Tag>{t("share.anonymousTag")}</Tag>}
        {comment.anonymous && comment.contact && (
          <span className="muted"> · {comment.contact}</span>
        )}
        <span className="muted">{dayjs(comment.createdAt).format("YYYY-MM-DD HH:mm")}</span>
      </div>
      <p className="share-manage-content">{comment.content}</p>
      <div className="share-manage-reactions">
        <span>
          {t("share.like")} {comment.likes}
        </span>
        <span>
          {t("share.dislike")} {comment.dislikes}
        </span>
      </div>
    </div>
  );

  const renderThread = (root: SharedCommentNode) => {
    const replies = flattenReplies(root);
    const open = expanded.has(root.id);
    return (
      <div key={root.id} className="share-manage-thread">
        {renderComment(root)}
        {replies.length > 0 && (
          <div className="share-manage-replies">
            {open && replies.map((item) => renderComment(item.comment, item.replyToName))}
            <Typography.Link
              className="share-replies-toggle"
              onClick={() => toggle(root.id)}
            >
              {open
                ? t("share.collapseReplies")
                : t("share.replyCount", { count: replies.length })}
            </Typography.Link>
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="share-manage-comments">
      {detail.comments.map((item) => renderThread(item))}
    </div>
  );
}

type SharedCommentNode = ShareLinkDetail["comments"][number];
