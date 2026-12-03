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
  password,
  allowAnonymous,
  comments,
  onChanged,
}: {
  shareUuid: string;
  /** 未公开链接的访问密码；公开链接为空。 */
  password?: string;
  allowAnonymous: boolean;
  comments: SharedComment[];
  onChanged: () => void;
}) {
  const { t } = useI18n();
  const { message } = AntdApp.useApp();
  const { user, loading: authLoading, logout } = useAuth();
  const [replyTo, setReplyTo] = useState<SharedComment | null>(null);
  const [replyText, setReplyText] = useState("");
  // 默认匿名仅适用于「未开放匿名评论」之外的场景：
  // 未登录且允许匿名时默认匿名，否则默认实名。
  const [anonymous, setAnonymous] = useState(false);
  const [nickname, setNickname] = useState("");
  const [contact, setContact] = useState("");
  const [posting, setPosting] = useState(false);
  // 收起的回复线程：默认全部收起，只显示「N 条回复，点击展开」。
  const [expandedThreads, setExpandedThreads] = useState<Set<number>>(new Set());

  // 登录态确认后初始化匿名开关：登录身份变化（登录/退出）时重新初始化，
  // 同一身份下保留用户手动选择。不允许匿名时强制实名。
  const anonymousInitializedFor = useRef<string | null>(null);
  useEffect(() => {
    if (authLoading) return;
    const identity = user ? `user:${user.id}` : "guest";
    if (anonymousInitializedFor.current === identity) return;
    anonymousInitializedFor.current = identity;
    setAnonymous(allowAnonymous && !user);
  }, [allowAnonymous, authLoading, user]);

  /** 未登录评论实名：提示「请登录」，跳登录页，登录后按 next 回到本页。 */
  const goLogin = () => {
    message.warning(t("share.loginRequired"));
    const next = encodeURIComponent(window.location.pathname + window.location.search);
    window.location.href = `/login?next=${next}`;
  };

  /** 退出登录：执行标准退出流程，成功后仍停留在当前分享页并按匿名状态展示。 */
  const handleLogout = async () => {
    try {
      await logout();
      message.success(t("share.loggedOut"));
    } catch {
      message.error(t("error.generic"));
    }
  };

  const toggleThread = (rootId: number) => {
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
    // 实名评论需要登录：未登录时先提示并跳转，登录完成后再回到本页。
    if (!anonymous && !user && !authLoading) {
      goLogin();
      return;
    }
    setPosting(true);
    try {
      await sharePublicApi.addComment(shareUuid, {
        content,
        parentId: replyTo?.id ?? null,
        anonymous,
        nickname: anonymous ? nickname.trim() : undefined,
        contact: anonymous ? contact.trim() : undefined,
      }, password);
      message.success(t("share.commentPosted"));
      setReplyText("");
      setNickname("");
      setContact("");
      setReplyTo(null);
      onChanged();
    } catch (error) {
      // 401：未登录发实名评论 → 提示「请登录」，跳登录页，登录后由
      // LoginRedirect 按 next 参数跳回当前分享页继续评论。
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

  const react = async (comment: SharedComment, reaction: "like" | "dislike") => {
    try {
      // 增加/减少模式：已赞/踩时再次点击为取消；目标为评论序号。
      const active = reaction === "like" ? Boolean(comment.liked) : Boolean(comment.disliked);
      await sharePublicApi.react(
        shareUuid, "comment", comment.id, reaction, active ? "remove" : "add", password,
      );
      onChanged();
    } catch (error) {
      message.error(errorMessage(error));
    }
  };

  /** 单条评论：登录用户显示头像，回复项额外注明「回复 XXX」。 */
  const renderComment = (comment: SharedComment, replyToName?: string) => (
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

  /**
   * 拍平某条顶级评论下的全部回复：二级及更深层级同级展示（不再逐层缩进），
   * 同时记录每条回复的上级昵称，用于显示「回复 XXX」。
   */
  const flattenReplies = (root: SharedComment) => {
    const items: { comment: SharedComment; replyToName: string }[] = [];
    const walk = (node: SharedComment) => {
      for (const child of node.children ?? []) {
        items.push({ comment: child, replyToName: node.nickname });
        walk(child);
      }
    };
    walk(root);
    return items;
  };

  const renderThread = (root: SharedComment) => {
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
        <h2>{t("share.comments")}</h2>
      </div>

      {comments.length === 0 && <p className="muted">{t("share.noComments")}</p>}
      <div className="share-comment-list">{comments.map((root) => renderThread(root))}</div>

      <div className="share-comment-editor">
        {/* 评论区身份栏：登录用户显示头像与用户名（右侧红色「退出」链接），
            未登录显示匿名账户与蓝色「去登录」链接。 */}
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
          {/* 未开放匿名评论时，整行匿名开关与昵称/联系方式都不渲染，按实名处理。 */}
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
            </>
          )}
          <Button type="primary" size="small" loading={posting} onClick={() => void submit()}>
            {replyTo ? t("share.reply") : t("share.postComment")}
          </Button>
        </div>
      </div>
    </section>
  );
}
