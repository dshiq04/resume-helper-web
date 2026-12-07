import { useEffect, useRef, useState, type ReactNode } from "react";
import { App as AntdApp, Avatar, Button, Input, Space, Typography } from "antd";
import {
  DislikeFilled,
  DislikeOutlined,
  LikeFilled,
  LikeOutlined,
  UserOutlined,
} from "@ant-design/icons";
import Comment from "@ant-design/compatible/es/comment";
import dayjs from "dayjs";
import { useNavigate } from "react-router-dom";
import { jobFairPublicApi } from "../api/jobFairs";
import { visitorId as getVisitorId } from "../api/share";
import type { JobFairComment } from "../api/types";
import { useAuth } from "../context/AuthContext";
import { useI18n } from "../i18n";
import { errorMessage } from "../utils/errors";

/**
 * 招聘会公开页评论区。
 *
 * <p>沿用投递分享模块的评论区设计：Ant Design Comment、头像、点赞 / 点踩、
 * 回复线程、登录身份栏与匿名评论开关。未开放评论时由父组件直接不渲染。</p>
 */
export function JobFairCommentSection({
  shareUuid,
  password,
  allowAnonymous,
  comments,
  onChanged,
}: {
  shareUuid: string;
  password?: string;
  allowAnonymous: boolean;
  comments: JobFairComment[];
  onChanged: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const { user, loading: authLoading, logout } = useAuth();
  const navigate = useNavigate();
  const [replyTo, setReplyTo] = useState<JobFairComment | null>(null);
  const [replyText, setReplyText] = useState("");
  const [anonymous, setAnonymous] = useState(false);
  const [nickname, setNickname] = useState("");
  const [contact, setContact] = useState("");
  const [posting, setPosting] = useState(false);
  const [expandedThreads, setExpandedThreads] = useState<Set<string>>(new Set());

  const anonymousInitializedFor = useRef<string | null>(null);
  useEffect(() => {
    if (authLoading) return;
    const identity = user ? `user:${user.id}` : "guest";
    if (anonymousInitializedFor.current === identity) return;
    anonymousInitializedFor.current = identity;
    setAnonymous(allowAnonymous && !user);
  }, [allowAnonymous, authLoading, user]);

  const goLogin = () => {
    message.warning(t("share.loginRequired"));
    const next = encodeURIComponent(window.location.pathname + window.location.search);
    navigate(`/login?next=${next}`);
  };

  const handleLogout = async () => {
    try {
      await logout();
      message.success(t("share.loggedOut"));
    } catch {
      message.error(t("error.generic"));
    }
  };

  const toggleThread = (rootId: string) => {
    setExpandedThreads((previous) => {
      const next = new Set(previous);
      if (next.has(rootId)) {
        next.delete(rootId);
      } else {
        next.add(rootId);
      }
      return next;
    });
  };

  const submit = async () => {
    const content = replyText.trim();
    if (!content) return;
    if (!anonymous && !user && !authLoading) {
      goLogin();
      return;
    }
    setPosting(true);
    try {
      await jobFairPublicApi.addComment(shareUuid, {
        content,
        parentId: replyTo?.id ?? null,
        anonymous,
        nickname: anonymous ? nickname.trim() : undefined,
        contact: anonymous ? contact.trim() : undefined,
      }, password);
      message.success(t("jobFair.public.commentSuccess"));
      setReplyText("");
      setNickname("");
      setContact("");
      setReplyTo(null);
      onChanged();
    } catch (error) {
      const status = (error as { status?: number })?.status;
      if (status === 401) {
        goLogin();
        return;
      }
      message.error(errorMessage(error));
    } finally {
      setPosting(false);
    }
  };

  const react = async (comment: JobFairComment, reaction: "like" | "dislike") => {
    try {
      const active = reaction === "like" ? Boolean(comment.liked) : Boolean(comment.disliked);
      await jobFairPublicApi.react(
        shareUuid,
        comment.id,
        {
          reaction,
          action: active ? "remove" : "add",
          visitorId: getVisitorId(),
        },
        password,
      );
      onChanged();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  const renderComment = (comment: JobFairComment, replyToName?: string) => (
    <Comment
      key={comment.id}
      author={
        <span className="share-comment-author">
          {comment.nickname}
          {replyToName && (
            <span className="share-comment-reply-to">
              {t("share.replyingTo", { name: replyToName })}
            </span>
          )}
        </span>
      }
      avatar={<Avatar src={comment.avatarUrl || undefined} icon={<UserOutlined />} />}
      datetime={dayjs(comment.createdAt).format("YYYY-MM-DD HH:mm")}
      content={<p className="share-comment-content">{comment.content}</p>}
      actions={[
        <span
          key="like"
          className={comment.liked ? "comment-action-reacted" : undefined}
          onClick={() => void react(comment, "like")}
        >
          {comment.liked ? <LikeFilled /> : <LikeOutlined />}
          <span className="comment-action-count">{comment.likes}</span>
          <span className="comment-action-text">{t("share.like")}</span>
        </span>,
        <span
          key="dislike"
          className={comment.disliked ? "comment-action-reacted" : undefined}
          onClick={() => void react(comment, "dislike")}
        >
          {comment.disliked ? <DislikeFilled /> : <DislikeOutlined />}
          <span className="comment-action-count">{comment.dislikes}</span>
          <span className="comment-action-text">{t("share.dislike")}</span>
        </span>,
        <span key="reply" onClick={() => setReplyTo(comment)}>
          {t("share.reply")}
        </span>,
        comment.anonymous ? <span key="anon">{t("share.anonymousTag")}</span> : null,
      ].filter(Boolean) as ReactNode[]}
    />
  );

  const flattenReplies = (root: JobFairComment) => {
    const items: { comment: JobFairComment; replyToName: string }[] = [];
    const walk = (node: JobFairComment) => {
      for (const child of node.children ?? []) {
        items.push({ comment: child, replyToName: node.nickname });
        walk(child);
      }
    };
    walk(root);
    return items;
  };

  const renderThread = (root: JobFairComment) => {
    const replies = flattenReplies(root);
    const expanded = expandedThreads.has(root.id);
    return (
      <div key={root.id} className="share-comment-thread">
        {renderComment(root)}
        {replies.length > 0 && (
          <div className="share-comment-replies">
            {expanded && replies.map((item) => renderComment(item.comment, item.replyToName))}
            <Typography.Link
              className="share-replies-toggle"
              onClick={() => toggleThread(root.id)}
            >
              {expanded
                ? t("share.collapseReplies")
                : t("share.replyCount", { count: replies.length })}
            </Typography.Link>
          </div>
        )}
      </div>
    );
  };

  return (
    <section className="share-comments">
      <div className="panel-title-row">
        <h2>{t("jobFair.public.commentTitle")}</h2>
      </div>

      {comments.length === 0 && <p className="muted">{t("jobFair.public.noComments")}</p>}
      <div className="share-comment-list">{comments.map((root) => renderThread(root))}</div>

      <div className="share-comment-editor">
        <div className="share-comment-account">
          {user ? (
            <>
              <Avatar size={28} src={user.avatarUrl || undefined} icon={<UserOutlined />} />
              <strong className="share-comment-account-name">
                {user.displayName || user.username}
              </strong>
              <Typography.Link
                type="danger"
                className="share-account-link"
                onClick={() => void handleLogout()}
              >
                {t("share.logout")}
              </Typography.Link>
            </>
          ) : (
            <>
              <Avatar size={28} icon={<UserOutlined />} />
              <span className="share-comment-account-name">{t("share.accountGuest")}</span>
              <Typography.Link className="share-account-link" onClick={goLogin}>
                {t("share.goLogin")}
              </Typography.Link>
            </>
          )}
        </div>
        {replyTo && (
          <div className="share-reply-target">
            <span>{t("share.replyingTo", { name: replyTo.nickname })}</span>
            <Button type="text" size="small" onClick={() => setReplyTo(null)}>
              {t("common.cancel")}
            </Button>
          </div>
        )}
        <Input.TextArea
          rows={3}
          value={replyText}
          onChange={(event) => setReplyText(event.target.value)}
          placeholder={t("jobFair.public.commentPlaceholder")}
          maxLength={1000}
        />
        <div className="share-comment-meta">
          {allowAnonymous && (
            <>
              <label className="share-anonymous-toggle">
                <input
                  type="checkbox"
                  checked={anonymous}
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
                    placeholder={t("jobFair.public.nickname")}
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
            </>
          )}
          <Button type="primary" size="small" loading={posting} onClick={() => void submit()}>
            {replyTo ? t("share.reply") : t("jobFair.public.commentSubmit")}
          </Button>
        </div>
      </div>
    </section>
  );
}
