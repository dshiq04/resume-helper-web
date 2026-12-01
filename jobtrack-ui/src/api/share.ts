import { request } from "./client";
import type {
  ShareLink,
  ShareLinkDetail,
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
  revoke(uuid: string) {
    return request<{ revoked: number }>(`/share-links/${uuid}`, { method: "DELETE" });
  },
  /** 链接详情：评论树 + 点赞/踩人数与用户名单。 */
  detail(uuid: string) {
    return request<ShareLinkDetail>(`/share-links/${uuid}`);
  },
};

/** 分享页公开接口（无需登录），对应后端 SharePublicController。 */
export const sharePublicApi = {
  view(uuid: string) {
    return request<SharedApplicationView>(`/share/${uuid}`);
  },
  comments(uuid: string) {
    return request<SharedComment[]>(`/share/${uuid}/comments`);
  },
  addComment(uuid: string, input: SharedCommentInput) {
    return request<SharedComment>(`/share/${uuid}/comments`, {
      method: "POST",
      data: input,
    });
  },
  react(
    uuid: string,
    targetType: "link" | "comment",
    targetId: number,
    reaction: "like" | "dislike",
  ) {
    return request<ShareReactionResult>(`/share/${uuid}/reactions`, {
      method: "POST",
      data: {
        targetType,
        targetId,
        reaction,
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
