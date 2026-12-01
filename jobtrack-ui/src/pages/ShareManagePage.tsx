import { useCallback, useEffect, useState, type ReactNode } from "react";
import {
  App as AntdApp,
  Button,
  Checkbox,
  DatePicker,
  Empty,
  Modal,
  Popconfirm,
  Space,
  Table,
  Tag,
  Tooltip,
  Typography,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  CheckCircleOutlined,
  CopyOutlined,
  EditOutlined,
  EyeOutlined,
  MessageOutlined,
  StopOutlined,
} from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import { shareApi } from "../api/share";
import type { ShareLinkDetail, ShareLinkManage } from "../api/types";
import { PageHeader } from "../components/PageHeader";
import { StatusChip } from "../components/StatusChip";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

/**
 * 投递分享管理页（主菜单）：集中查看与本人创建、管理的所有分享链接。
 *
 * <p>提供查看评论（含赞/踩人数与人员信息）、修改限时范围与公开方式、
 * 关闭 / 重新启用，以及在新标签页预览访客视角的分享页。</p>
 */
export function ShareManagePage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [links, setLinks] = useState<ShareLinkManage[]>([]);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState<ShareLinkManage | null>(null);
  const [detail, setDetail] = useState<ShareLinkDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setLinks(await shareApi.listAll());
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [message]);

  useEffect(() => {
    void load();
  }, [load]);

  const openComments = async (link: ShareLinkManage) => {
    setDetailLoading(true);
    try {
      setDetail(await shareApi.detail(link.shareUuid));
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setDetailLoading(false);
    }
  };

  const toggleEnabled = async (link: ShareLinkManage, enabled: boolean) => {
    try {
      await shareApi.update(link.shareUuid, { enabled });
      message.success(enabled ? t("share.manage.reopened") : t("share.manage.closed"));
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const copyLink = (link: ShareLinkManage) => {
    const url = `${window.location.origin}/resume-detail/${link.shareUuid}`;
    void navigator.clipboard.writeText(url);
    message.success(t("common.copied"));
  };

  const columns: ColumnsType<ShareLinkManage> = [
    {
      title: t("field.company"),
      key: "application",
      render: (_, link) => (
        <div className="share-app-cell">
          <strong>{link.companyName || t("common.unknown")}</strong>
          <span className="muted">
            {link.position || "—"} · {link.year} · {t(`category.${link.category}`)}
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
          <StatusChip status={link.status} compact />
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
      width: 300,
      render: (_, link) => (
        <Space size={4} wrap>
          <Button
            size="small"
            type="text"
            icon={<MessageOutlined />}
            loading={detailLoading && detail?.shareUuid === link.shareUuid}
            onClick={() => void openComments(link)}
          >
            {t("share.manage.viewComments")}
          </Button>
          <Button size="small" type="text" icon={<EditOutlined />} onClick={() => setEditing(link)}>
            {t("common.edit")}
          </Button>
          <Button
            size="small"
            type="text"
            icon={<EyeOutlined />}
            onClick={() => window.open(`/resume-detail/${link.shareUuid}`, "_blank")}
          >
            {t("share.manage.preview")}
          </Button>
          <Tooltip title={t("common.copy")}>
            <Button size="small" type="text" icon={<CopyOutlined />} onClick={() => copyLink(link)} />
          </Tooltip>
          {link.enabled ? (
            <Popconfirm
              title={t("share.manage.closeConfirm")}
              onConfirm={() => void toggleEnabled(link, false)}
              okText={t("common.confirm")}
              cancelText={t("common.cancel")}
            >
              <Button size="small" type="text" danger icon={<StopOutlined />}>
                {t("share.manage.close")}
              </Button>
            </Popconfirm>
          ) : (
            <Button
              size="small"
              type="text"
              icon={<CheckCircleOutlined />}
              onClick={() => void toggleEnabled(link, true)}
            >
              {t("share.manage.reopen")}
            </Button>
          )}
        </Space>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        eyebrow={t("nav.shares")}
        title={t("share.manage.title")}
        subtitle={t("share.manage.subtitle")}
        actions={
          <Button icon={<CopyOutlined />} onClick={() => void load()}>
            {t("common.retry")}
          </Button>
        }
      />

      <section className="ledger-panel">
        <Table
          rowKey="id"
          columns={columns}
          dataSource={links}
          loading={loading}
          pagination={false}
          locale={{
            emptyText: <Empty description={t("share.manage.empty")} />,
          }}
        />
      </section>

      {editing && (
        <ShareEditModal
          link={editing}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null);
            void load();
          }}
        />
      )}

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
  link,
  onClose,
  onSaved,
}: {
  link: ShareLinkManage;
  onClose: () => void;
  onSaved: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const [range, setRange] = useState<[Dayjs, Dayjs] | null>(
    link.startAt && link.endAt ? [dayjs(link.startAt), dayjs(link.endAt)] : null,
  );
  const [isPublic, setIsPublic] = useState(link.isPublic);
  const [allowComment, setAllowComment] = useState(link.allowComment);
  const [allowAnonymous, setAllowAnonymous] = useState(link.allowAnonymousComment);
  const [saving, setSaving] = useState(false);

  const save = async () => {
    if (range && range[1].isBefore(range[0])) {
      message.error(t("board.endAfterStart"));
      return;
    }
    setSaving(true);
    try {
      await shareApi.update(link.shareUuid, {
        startAt: range ? range[0].startOf("day").toISOString() : null,
        endAt: range ? range[1].endOf("day").toISOString() : null,
        isPublic,
        allowComment,
        allowAnonymousComment: allowAnonymous && allowComment,
      });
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
      open
      title={t("share.manage.editTitle", { company: link.companyName })}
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
          <Checkbox checked={isPublic} onChange={(event) => setIsPublic(event.target.checked)}>
            {t("share.isPublic")}
          </Checkbox>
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

/** 评论查看面板：回复树 + 赞/踩人数与登录用户 ID、匿名联系方式。 */
function ShareCommentsPanel({ detail }: { detail: ShareLinkDetail }) {
  const { t } = useI18n();

  if (detail.comments.length === 0) {
    return <Empty description={t("share.noComments")} />;
  }

  const render = (comment: SharedCommentNode, depth = 0): ReactNode => (
    <div key={comment.id} className="share-manage-comment" style={{ marginLeft: depth * 20 }}>
      <div className="share-manage-comment-head">
        <strong>{comment.nickname}</strong>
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
          {comment.likedUserIds && comment.likedUserIds.length > 0 && (
            <span className="muted">
              {" "}
              ({t("share.manage.people", { people: comment.likedUserIds.length })}：ID{" "}
              {comment.likedUserIds.join(", ")})
            </span>
          )}
        </span>
        <span>
          {t("share.dislike")} {comment.dislikes}
          {comment.dislikedUserIds && comment.dislikedUserIds.length > 0 && (
            <span className="muted">
              {" "}
              ({t("share.manage.people", { people: comment.dislikedUserIds.length })}：ID{" "}
              {comment.dislikedUserIds.join(", ")})
            </span>
          )}
        </span>
      </div>
      {comment.children.map((child) => render(child, depth + 1))}
    </div>
  );

  return <div className="share-manage-comments">{detail.comments.map((item) => render(item))}</div>;
}

type SharedCommentNode = ShareLinkDetail["comments"][number];
