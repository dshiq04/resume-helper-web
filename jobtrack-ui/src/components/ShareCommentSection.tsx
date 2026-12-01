import { useState, type ReactNode } from "react";
import { App as AntdApp, Avatar, Button, Input, Space } from "antd";
import {
  DislikeFilled,
  DislikeOutlined,
  LikeFilled,
  LikeOutlined,
  UserOutlined,
} from "@ant-design/icons";
import Comment from "@ant-design/compatible/es/comment";
import dayjs from "dayjs";
import { sharePublicApi } from "../api/share";
import type { SharedComment } from "../api/types";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

/**
 * 分享页评论区：基于 @ant-design/compatible 的 Comment 组件。
 *
 * <p>支持回复、点赞/踩（可切换）、匿名（需提供昵称）与实名
 * （未登录时重定向到登录页，登录后回到分享页继续）评论。</p>
 */
export function ShareCommentSection({
  shareUuid,
  allowComment,
  allowAnonymous,
  comments,
  onChanged,
}: {
  shareUuid: string;
  allowComment: boolean;
  allowAnonymous: boolean;
  comments: SharedComment[];
  onChanged: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const { user } = useAuth();
  const [replyTo, setReplyTo] = useState<SharedComment | null>(null);
  const [replyText, setReplyText] = useState("");
  const [anonymous, setAnonymous] = useState(!user);
  const [nickname, setNickname] = useState("");
  const [contact, setContact] = useState("");
  const [posting, setPosting] = useState(false);

  if (!allowComment) {
    return (
      <section className="share-comments">
        <h2>{t("share.comments")}</h2>
        <p className="muted">{t("share.commentsDisabled")}</p>
      </section>
    );
  }

  const submit = async () => {
    const content = replyText.trim();
    if (!content) return;
    setPosting(true);
    try {
      await sharePublicApi.addComment(shareUuid, {
        content,
        parentId: replyTo?.id ?? null,
        anonymous,
        nickname: anonymous ? nickname.trim() : undefined,
        contact: anonymous ? contact.trim() : undefined,
      });
      message.success(t("share.commentPosted"));
      setReplyText("");
      setNickname("");
      setContact("");
      setReplyTo(null);
      onChanged();
    } catch (error) {
      // 401：未登录发实名评论 → 去登录后回到当前分享页。
      const status = (error as { status?: number })?.status;
      if (status === 401) {
        message.warning(t("share.loginToComment"));
        const next = encodeURIComponent(window.location.pathname);
        window.location.href = `/login?next=${next}`;
        return;
      }
      message.error(errorMessage(error));
    } finally {
      setPosting(false);
    }
  };

  const react = async (comment: SharedComment, reaction: "like" | "dislike") => {
    try {
      await sharePublicApi.react(shareUuid, "comment", comment.id, reaction);
      onChanged();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const renderComment = (comment: SharedComment) => (
    <Comment
      key={comment.id}
      author={<span className="share-comment-author">{comment.nickname}</span>}
      avatar={<Avatar icon={<UserOutlined />} />}
      datetime={dayjs(comment.createdAt).format("YYYY-MM-DD HH:mm")}
      content={<p className="share-comment-content">{comment.content}</p>}
      actions={[
        <span key="like" onClick={() => void react(comment, "like")}>
          {comment.likes > 0 ? <LikeFilled /> : <LikeOutlined />}
          <span className="comment-action-count">{comment.likes}</span>
          <span className="comment-action-text">{t("share.like")}</span>
        </span>,
        <span key="dislike" onClick={() => void react(comment, "dislike")}>
          {comment.dislikes > 0 ? <DislikeFilled /> : <DislikeOutlined />}
          <span className="comment-action-count">{comment.dislikes}</span>
          <span className="comment-action-text">{t("share.dislike")}</span>
        </span>,
        <span key="reply" onClick={() => setReplyTo(comment)}>
          {t("share.reply")}
        </span>,
        comment.anonymous ? <span key="anon">{t("share.anonymousTag")}</span> : null,
      ].filter(Boolean) as ReactNode[]}
    >
      {comment.children.length > 0 && comment.children.map(renderComment)}
    </Comment>
  );

  return (
    <section className="share-comments">
      <div className="panel-title-row">
        <h2>{t("share.comments")}</h2>
      </div>

      {comments.length === 0 && <p className="muted">{t("share.noComments")}</p>}
      <div className="share-comment-list">{comments.map(renderComment)}</div>

      <div className="share-comment-editor">
        {replyTo && (
          <div className="share-reply-target">
            <span>
              {t("share.replyingTo", { name: replyTo.nickname })}
            </span>
            <Button type="text" size="small" onClick={() => setReplyTo(null)}>
              {t("common.cancel")}
            </Button>
          </div>
        )}
        <Input.TextArea
          rows={3}
          value={replyText}
          onChange={(event) => setReplyText(event.target.value)}
          placeholder={t("share.commentPlaceholder")}
          maxLength={1000}
        />
        <div className="share-comment-meta">
          <label className="share-anonymous-toggle">
            <input
              type="checkbox"
              checked={anonymous}
              disabled={!allowAnonymous}
              onChange={(event) => setAnonymous(event.target.checked)}
            />
            <span>{t("share.anonymousComment")}</span>
          </label>
          {anonymous && (
            <Space size={4}>
              <Input
                size="small"
                value={nickname}
                onChange={(event) => setNickname(event.target.value)}
                placeholder={t("share.nicknameRequired")}
                maxLength={64}
                style={{ width: 140 }}
              />
              <Input
                size="small"
                value={contact}
                onChange={(event) => setContact(event.target.value)}
                placeholder={t("share.contactOptional")}
                maxLength={128}
                style={{ width: 140 }}
              />
            </Space>
          )}
          <Button type="primary" size="small" loading={posting} onClick={() => void submit()}>
            {replyTo ? t("share.reply") : t("share.postComment")}
          </Button>
        </div>
      </div>
    </section>
  );
}
