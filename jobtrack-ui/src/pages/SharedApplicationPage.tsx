import { useCallback, useEffect, useState } from "react";
import { App as AntdApp, Button, Empty, Spin } from "antd";
import {
  DislikeFilled,
  DislikeOutlined,
  LikeFilled,
  LikeOutlined,
} from "@ant-design/icons";
import { sharePublicApi, visitorId } from "../api/share";
import type { SharedApplicationView, SharedComment } from "../api/types";
import { ShareCommentSection } from "../components/ShareCommentSection";
import { PriorityChip, StatusChip } from "../components/StatusChip";
import { StatusTimeline } from "../components/StatusTimeline";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";
import { formatDate, openExternalLink } from "../utils/format";

/**
 * 分享页（只读）：/resume-detail/{uuid}。
 *
 * <p>访客通过分享链接查看投递完整内容（与本人端详情一致），
 * 但不提供编辑、删除按钮；链接开放评论时下方展示评论区。</p>
 */
export function SharedApplicationPage() {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const uuid = window.location.pathname.split("/").pop() ?? "";
  const [view, setView] = useState<SharedApplicationView | null>(null);
  const [comments, setComments] = useState<SharedComment[]>([]);
  const [loading, setLoading] = useState(true);
  const [reacting, setReacting] = useState(false);

  const load = useCallback(async () => {
    try {
      const [data, commentList] = await Promise.all([
        sharePublicApi.view(uuid, visitorId()),
        sharePublicApi.comments(uuid, visitorId()),
      ]);
      setView(data);
      setComments(commentList);
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setLoading(false);
    }
  }, [message, uuid]);

  useEffect(() => {
    void load();
  }, [load]);

  const reactLink = async (reaction: "like" | "dislike") => {
    if (!view || reacting) return;
    setReacting(true);
    try {
      // 增加/减少模式：已赞/踩时再次点击为取消；反应目标为链接序号 linkId。
      const active = reaction === "like" ? view.liked : view.disliked;
      await sharePublicApi.react(uuid, "link", view.linkId, reaction, active ? "remove" : "add");
      await load();
    } catch (error) {
      message.error(errorMessage(error));
    } finally {
      setReacting(false);
    }
  };

  if (loading) {
    return (
      <div className="page-loading">
        <Spin size="large" />
      </div>
    );
  }

  if (!view) {
    return (
      <div className="share-page">
        <Empty description={t("share.notFound")}>
          <Button href="/" type="primary">
            {t("share.goHome")}
          </Button>
        </Empty>
      </div>
    );
  }

  const record = view.application;
  const facts = [
    { label: t("field.company"), value: record.companyName },
    { label: t("field.position"), value: record.position || "—" },
    { label: t("field.year"), value: String(record.year) },
    { label: t("field.category"), value: t(`category.${record.category}`) },
    { label: t("field.channel"), value: record.channel || "—" },
    { label: t("field.city"), value: record.city || "—" },
    { label: t("field.salary"), value: record.salary || "—" },
    { label: t("field.priority"), value: <PriorityChip priority={record.priority} /> },
    { label: t("field.workMode"), value: record.workMode ? t(`workMode.${record.workMode}`) : "—" },
    { label: t("field.interviewRound"), value: record.interviewRound ? String(record.interviewRound) : "—" },
    { label: t("field.contact"), value: record.contact || "—" },
    { label: t("field.appliedAt"), value: formatDate(record.appliedAt, true) },
  ];

  return (
    <div className="share-page">
      <header className="share-head">
        <span className="share-eyebrow">{t("share.eyebrow")}</span>
        <h1>{record.companyName}</h1>
        <p className="muted">
          {record.position || "—"} · {record.year}
        </p>
        <div className="share-reaction">
          <button
            type="button"
            className={`share-react-btn${view.liked ? " active" : ""}`}
            onClick={() => void reactLink("like")}
            disabled={reacting}
          >
            {view.liked ? <LikeFilled /> : <LikeOutlined />}
            <span>{view.totalLikes}</span> {t("share.like")}
          </button>
          <button
            type="button"
            className={`share-react-btn${view.disliked ? " active" : ""}`}
            onClick={() => void reactLink("dislike")}
            disabled={reacting}
          >
            {view.disliked ? <DislikeFilled /> : <DislikeOutlined />}
            <span>{view.totalDislikes}</span> {t("share.dislike")}
          </button>
          <StatusChip status={record.status} />
        </div>
      </header>

      <div className="detail-grid">
        <section className="fact-panel">
          <div className="panel-title-row">
            <h2>{t("form.basic")}</h2>
          </div>
          <dl className="fact-list">
            {facts.map((fact) => (
              <div key={fact.label} className="fact-row">
                <dt>{fact.label}</dt>
                <dd>{fact.value}</dd>
              </div>
            ))}
          </dl>
          <div className="fact-link">
            <span>{t("field.link")}</span>
            <button type="button" className="inline-text" onClick={() => openExternalLink(record.link)}>
              {record.link}
            </button>
          </div>
          {record.notes && (
            <div className="fact-notes">
              <span>{t("field.notes")}</span>
              <p>{record.notes}</p>
            </div>
          )}
        </section>

        <StatusTimeline items={view.history?.items ?? []} current={record.status} />
      </div>

      {/* 未开放评论时整块评论区不渲染（标题、列表、编辑框全部不出现）。 */}
      {view.allowComment && (
        <ShareCommentSection
          shareUuid={uuid}
          allowAnonymous={Boolean(view.allowAnonymousComment)}
          comments={comments}
          onChanged={() => void load()}
        />
      )}
    </div>
  );
}
