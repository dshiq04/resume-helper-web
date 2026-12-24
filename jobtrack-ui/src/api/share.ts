import { uuidv4 } from "../utils/uuid";
import { REQUEST_ID_HEADER, request } from "../utils/request";
import type {
  ShareInfo,
  ShareLink,
  ShareLinkDetail,
  ShareLinkManage,
  ShareReactionResult,
  SharedApplicationView,
  SharedComment,
  SharedCommentInput,
  PageResult,
} from "./types";

/** 访客标识：匿名点赞/踩时用于在 Redis 集合中区分不同访客。 */
const VISITOR_KEY = "jobtrack.visitorId";

export function visitorId(): string {
  let id = localStorage.getItem(VISITOR_KEY);
  if (!id) {
    id = uuidv4();
    localStorage.setItem(VISITOR_KEY, id);
  }
  return id;
}

function requestIdHeaders(requestId?: string) {
  return requestId ? { [REQUEST_ID_HEADER]: requestId } : undefined;
}

/** 分享管理列表查询参数：关键字、状态与类型筛选均可选。 */
export interface ShareLinkListParams {
  page: number;
  pageSize: number;
  search?: string;
  status?: "enabled" | "disabled";
  type?: "application" | "collection";
}

/** 本人端分享链接管理（需登录），对应后端 ShareLinkController。 */
export const shareApi = {
  create(applicationId: string, input: ShareLinkInput, requestId?: string) {
    return request<ShareLink>(`/application/${applicationId}/share-links`, {
      method: "POST",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  list(applicationId: string) {
    return request<ShareLink[]>(`/application/${applicationId}/share-links`);
  },
  /** 管理页：当前工作区分页查询分享链接（含投递摘要与赞/踩/评论计数）。 */
  listAll(params: ShareLinkListParams) {
    const query = new URLSearchParams();
    query.set("page", String(params.page));
    query.set("pageSize", String(params.pageSize));
    if (params.search) query.set("search", params.search);
    if (params.status) query.set("status", params.status);
    if (params.type) query.set("type", params.type);
    return request<PageResult<ShareLinkManage>>(`/share-links?${query.toString()}`);
  },
  /** 批量关闭分享链接（单事务，同一 requestId 幂等）。 */
  batchClose(uuids: string[], requestId?: string) {
    return request<{ revoked: number }>("/share-links/batch-close", {
      method: "POST",
      data: { ids: uuids },
      headers: requestIdHeaders(requestId),
    });
  },
  /** 批量重新开启分享链接。 */
  batchReopen(uuids: string[], requestId?: string) {
    return request<{ reopened: number }>("/share-links/batch-reopen", {
      method: "POST",
      data: { ids: uuids },
      headers: requestIdHeaders(requestId),
    });
  },
  /** 批量删除已关闭的分享链接。 */
  batchDelete(uuids: string[], requestId?: string) {
    return request<{ deleted: number }>("/share-links/batch-delete", {
      method: "POST",
      data: { ids: uuids },
      headers: requestIdHeaders(requestId),
    });
  },
  /** 修改链接：限时范围、公开方式、评论开关、启用状态。 */
  update(uuid: string, input: ShareLinkUpdateInput, requestId?: string) {
    return request<ShareLink>(`/share-links/${uuid}`, {
      method: "PUT",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  /**
   * 删除链接（硬删除，连带评论与赞踩记录，并清理 Redis 相关数据）。
   * 后端校验流程：链接存在 → 投递存在 → 状态为已关闭；不通过会抛错。
   */
  remove(uuid: string, requestId?: string) {
    return request<{ deleted: number }>(`/share-links/${uuid}`, {
      method: "DELETE",
      headers: requestIdHeaders(requestId),
    });
  },
  /** 链接详情：评论树 + 点赞/踩人数与用户名单。 */
  detail(uuid: string) {
    return request<ShareLinkDetail>(`/share-links/${uuid}`);
  },
  /**
   * 分享操作弹窗信息：后端按分享记录 ID 校验分享记录 → 投递记录 → 未公开密码，
   * 任一不通过抛异常；通过后返回前端生成分享地址所需内容。
   */
  info(id: string) {
    return request<ShareInfo>(`/share-links/${id}/share-info`);
  },
};

/** 拼接公开分享接口的查询参数；password 仅未公开链接需要。 */
function shareQuery(params: Record<string, string | undefined>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== "") {
      search.set(key, value);
    }
  }
  const text = search.toString();
  return text ? `?${text}` : "";
}

/**
 * 对外分享地址：始终不带密码参数，访客首次进入时需自行输入密码。
 * 校验成功后由分享页把密码写入 URL，刷新时再直接向后端校验。
 */
export function sharePageUrl(shareUuid: string) {
  return `${window.location.origin}/resume-detail/${shareUuid}`;
}

/** 分享页公开接口（无需登录），对应后端 SharePublicController。 */
export const sharePublicApi = {
  /** 未公开链接首次进入：服务端校验一次性图形验证码与访问密码。 */
  verify(
    uuid: string,
    input: { password?: string; captchaId?: string; captchaCode?: string },
  ) {
    return request<{ verified: boolean }>(`/share/${uuid}/verify`, {
      method: "POST",
      data: input,
      handleUnauthorized: false,
    });
  },
  /**
   * visitorId 用于后端识别匿名访客当前的赞/踩状态。
   * 未公开链接必须携带 password；公开链接会忽略该参数。
   */
  view(uuid: string, visitor?: string, password?: string) {
    const query = shareQuery({ visitorId: visitor, password });
    // 密码错误 / 缺少密码的 401 属于分享页门禁，不能触发全局登录失效。
    return request<SharedApplicationView>(`/share/${uuid}${query}`, {
      handleUnauthorized: false,
    });
  },
  comments(uuid: string, visitor?: string, password?: string) {
    const query = shareQuery({ visitorId: visitor, password });
    return request<SharedComment[]>(`/share/${uuid}/comments${query}`, {
      handleUnauthorized: false,
    });
  },
  addComment(uuid: string, input: SharedCommentInput, password?: string) {
    const query = shareQuery({ password });
    return request<SharedComment>(`/share/${uuid}/comments${query}`, {
      method: "POST",
      data: input,
      handleUnauthorized: false,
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
    targetId: string,
    reaction: "like" | "dislike",
    action: "add" | "remove",
    password?: string,
  ) {
    const query = shareQuery({ password });
    return request<ShareReactionResult>(`/share/${uuid}/reactions${query}`, {
      method: "POST",
      data: {
        targetType,
        targetId,
        reaction,
        action,
        visitorId: visitorId(),
      },
      handleUnauthorized: false,
    });
  },
};

export interface ShareLinkInput {
  startAt?: string | null;
  endAt?: string | null;
  isPublic: boolean;
  /** 未公开链接必填，最多 6 位，区分大小写。 */
  password?: string;
  allowComment: boolean;
  allowAnonymousComment: boolean;
}

/** 修改分享链接：全部字段可选，null/未提供表示保持原值，空字符串表示清除密码。 */
export interface ShareLinkUpdateInput {
  startAt?: string | null;
  endAt?: string | null;
  isPublic?: boolean;
  password?: string | null;
  allowComment?: boolean;
  allowAnonymousComment?: boolean;
  enabled?: boolean;
}
