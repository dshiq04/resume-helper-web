import type { ReactNode } from "react";

/**
 * 轻量评论项：替代已废弃的 @ant-design/compatible Comment 组件。
 * 保留原有 .ant-comment-* 类名以复用既有样式。
 */
export function CommentItem({
  avatar,
  author,
  datetime,
  content,
  actions,
}: {
  avatar: ReactNode;
  author: ReactNode;
  datetime: string;
  content: ReactNode;
  actions: ReactNode[];
}) {
  return (
    <article className="ant-comment share-comment-item">
      <div className="ant-comment-inner">
        <div className="ant-comment-avatar">{avatar}</div>
        <div className="ant-comment-content">
          <div className="ant-comment-content-author">
            <span className="ant-comment-content-author-name">{author}</span>
            <span className="ant-comment-content-author-time">{datetime}</span>
          </div>
          <div className="ant-comment-content-detail">{content}</div>
          {actions.length > 0 && (
            <ul className="ant-comment-actions">
              {actions.map((action, index) => (
                <li key={index}>{action}</li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </article>
  );
}
