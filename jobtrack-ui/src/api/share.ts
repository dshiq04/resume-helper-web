import { request } from "./client";
import type {
  ShareLink,
  ShareLinkDetail,
  ShareLinkManage,
  ShareReactionResult,
  SharedApplicationView,
  SharedComment,
  SharedCommentInput,
} from "./types";

/** 访客标识：匿名点赞/踩时用于在 Redis 集合中区分不同访客。 */
const VISITOR_KEY = "jobtrack.visitorId";

export function visitorId(): string {
  let id = localStorage.getItem(VISITOR_KEY);
  if (!id) {
    id = crypto.randomUUID();
    localStorage.setItem(VISITOR_KEY, id);
  }
  return id;
}

/** 本人端分享链接管理（需登录），对应后端 ShareLinkController。 */
export const shareApi = {
  create(applicationId: number, input: ShareLinkInput) {
    return request<ShareLink>(`/application/${applicationId}/share-links`, {
      method: "POST",
      data: input,
    });
  },
  list(applicationId: number) {
    return request<ShareLink[]>(`/application/${applicationId}/share-links`);
  },
  /** 管理页：当前工作区全部分享链接（含投递摘要与赞/踩/评论计数）。 */
  listAll() {
    return request<ShareLinkManage[]>(`/share-links`);
  },
  /** 修改链接：限时范围、公开方式、评论开关、启用状态。 */
  update(uuid: string, input: ShareLinkUpdateInput) {
    return request<ShareLink>(`/share-links/${uuid}`, { method: "PUT", data: input });
  },
  /**
   * 删除链接（硬删除，连带评论与赞踩记录，并清理 Redis 相关数据）。
   * 后端校验流程：链接存在 → 投递存在 → 状态为已关闭；不通过会抛错。
   */
  remove(uuid: string) {
    return request<{ deleted: number }>(`/share-links/${uuid}`, { method: "DELETE" });
  },
  /** 链接详情：评论树 + 点赞/踩人数与用户名单。 */
  detail(uuid: string) {
    return request<ShareLinkDetail>(`/share-links/${uuid}`);
  },
};

/** 分享页公开接口（无需登录），对应后端 SharePublicController。 */
export const sharePublicApi = {
  /** visitorId 用于后端识别匿名访客当前的赞/踩状态。 */
  view(uuid: string, visitor?: string) {
    const query = visitor ? `?visitorId=${encodeURIComponent(visitor)}` : "";
    return request<SharedApplicationView>(`/share/${uuid}${query}`);
  },
  comments(uuid: string, visitor?: string) {
    const query = visitor ? `?visitorId=${encodeURIComponent(visitor)}` : "";
    return request<SharedComment[]>(`/share/${uuid}/comments${query}`);
  },
  addComment(uuid: string, input: SharedCommentInput) {
    return request<SharedComment>(`/share/${uuid}/comments`, {
      method: "POST",
      data: input,
    });
  },
  /**
   * 点赞/踩（增加/减少模式，按目标序号定位）：
   * action = "add" 增加（自动撤回另一方向）/ "remove" 取消。
   * 链接反应的 targetId 为后端返回的 linkId，评论反应为评论序号。
   */
  react(
    uuid: string,
    targetType: "link" | "comment",
    targetId: number,
    reaction: "like" | "dislike",
    action: "add" | "remove",
  ) {
    return request<ShareReactionResult>(`/share/${uuid}/reactions`, {
      method: "POST",
      data: {
        targetType,
        targetId,
        reaction,
        action,
        visitorId: visitorId(),
      },
    });
  },
};

export interface ShareLinkInput {
  startAt?: string | null;
  endAt?: string | null;
  isPublic: boolean;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/** 修改分享链接：全部字段可选，null/未提供表示保持原值。 */
export interface ShareLinkUpdateInput {
  startAt?: string | null;
  endAt?: string | null;
  isPublic?: boolean;
  allowComment?: boolean;
  allowAnonymousComment?: boolean;
  enabled?: boolean;
}
