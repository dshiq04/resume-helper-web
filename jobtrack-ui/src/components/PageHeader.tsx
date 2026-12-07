import type { ReactNode } from "react";

export function PageHeader({
  eyebrow,
  title,
  titleExtra,
  subtitle,
  actions,
}: {
  eyebrow?: string;
  title: string;
  /** 标题右侧的附属信息，例如状态标签。 */
  titleExtra?: ReactNode;
  subtitle?: string;
  actions?: ReactNode;
}) {
  return (
    <header className="page-head">
      <div className="page-head-text">
        {eyebrow && <span className="eyebrow">{eyebrow}</span>}
        <div className="page-head-title-row">
          <h1>{title}</h1>
          {titleExtra && <div className="page-head-title-extra">{titleExtra}</div>}
        </div>
        {subtitle && <p>{subtitle}</p>}
      </div>
      {actions && <div className="page-head-actions">{actions}</div>}
    </header>
  );
}
