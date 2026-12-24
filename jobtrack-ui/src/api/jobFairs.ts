import { REQUEST_ID_HEADER, request } from "../utils/request";
import type {
  JobFair,
  JobFairComment,
  JobFairCommentInput,
  JobFairCompany,
  JobFairCompanyInput,
  JobFairInput,
  JobFairPage,
  JobFairPublicView,
  JobFairReactionInput,
  JobFairShare,
  JobFairShareInput,
  JobFairType,
  PrivateJobFairCreateInput,
} from "./types";

/** 显式指定 UUID 请求头；不传时由 axios 拦截器自动生成。 */
function requestIdHeaders(requestId?: string) {
  return requestId ? { [REQUEST_ID_HEADER]: requestId } : undefined;
}

interface JobFairListParams {
  search?: string;
  province?: string;
  city?: string;
  district?: string;
  type?: JobFairType;
  page?: number;
  pageSize?: number;
}

/** 按 path 前缀创建招聘会接口集合，本人端与管理员代管共用。 */
function createJobFairApi(base: string) {
  const path = (suffix = "") => `${base}${suffix}`;
  return {
    list(params: JobFairListParams = {}) {
      const query = new URLSearchParams();
      if (params.search) query.set("search", params.search);
      if (params.province) query.set("province", params.province);
      if (params.city) query.set("city", params.city);
      if (params.district) query.set("district", params.district);
      if (params.type) query.set("type", params.type);
      query.set("page", String(params.page ?? 1));
      query.set("pageSize", String(params.pageSize ?? 10));
      return request<JobFairPage>(`${path()}?${query.toString()}`);
    },
    detail(id: string) {
      return request<JobFair>(path(`/${id}`));
    },
    /** requestId 由表单打开时生成，通过 X-Request-Id 请求头发送。 */
    create(input: JobFairInput, requestId?: string) {
      return request<JobFair>(path(), {
        method: "POST",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
    update(id: string, input: JobFairInput, requestId?: string) {
      return request<JobFair>(path(`/${id}`), {
        method: "PUT",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
    /** requestId 由调用方生成并复用到本次删除，服务端据此拦截重复执行。 */
    remove(id: string, requestId?: string) {
      return request<{ deleted: number }>(path(`/${id}`), {
        method: "DELETE",
        headers: requestIdHeaders(requestId),
      });
    },
    batchDelete(ids: string[], requestId?: string) {
      return request<{ deleted: number }>(path("/batch-delete"), {
        method: "POST",
        data: { ids },
        headers: requestIdHeaders(requestId),
      });
    },
    companies(id: string, search?: string) {
      const query = new URLSearchParams();
      if (search) query.set("search", search);
      const suffix = query.toString() ? `?${query.toString()}` : "";
      return request<JobFairCompany[]>(path(`/${id}/companies${suffix}`));
    },
    addCompany(id: string, input: JobFairCompanyInput, requestId?: string) {
      return request<JobFairCompany>(path(`/${id}/companies`), {
        method: "POST",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
    updateCompany(
      id: string,
      companyId: string,
      input: JobFairCompanyInput,
      requestId?: string,
    ) {
      return request<JobFairCompany>(path(`/${id}/companies/${companyId}`), {
        method: "PUT",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
    removeCompany(id: string, companyId: string, requestId?: string) {
      return request<{ deleted: number }>(path(`/${id}/companies/${companyId}`), {
        method: "DELETE",
        headers: requestIdHeaders(requestId),
      });
    },
    /** 从公开招聘会复制所选企业，生成仅本人登录后可见的私人投递与专属链接。 */
    createPrivateDelivery(input: PrivateJobFairCreateInput, requestId?: string) {
      return request<JobFairShare>(path("/private-deliveries"), {
        method: "POST",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
    /** 私人投递：将企业及其全部岗位同步标记为投递完毕 / 未投递。 */
    setCompanyFaired(id: string, companyId: string, isFaired: boolean, requestId?: string) {
      return request<JobFairCompany>(path(`/${id}/companies/${companyId}/faired`), {
        method: "PATCH",
        data: { isFaired },
        headers: requestIdHeaders(requestId),
      });
    },
    /** 私人投递：标记单个岗位是否投递完毕，并同步企业整体状态。 */
    setPositionFaired(
      id: string,
      companyId: string,
      positionId: string,
      isFaired: boolean,
      requestId?: string,
    ) {
      return request<JobFairCompany>(
        path(`/${id}/companies/${companyId}/positions/${positionId}/faired`),
        {
          method: "PATCH",
          data: { isFaired },
          headers: requestIdHeaders(requestId),
        },
      );
    },
    /** 本人端：查询招聘会公开链接设置；尚未生成时返回 null。 */
    getShare(id: string) {
      return request<JobFairShare | null>(path(`/${id}/share`));
    },
    /** 本人端：生成或修改招聘会公开链接（requestId 由 axios 自动写入请求头）。 */
    saveShare(id: string, input: JobFairShareInput, requestId?: string) {
      return request<JobFairShare>(path(`/${id}/share`), {
        method: "POST",
        data: input,
        headers: requestIdHeaders(requestId),
      });
    },
    /** 关闭 / 重新开启公开链接：关闭后公开页立即失效，设置与评论保留。 */
    setShareEnabled(id: string, enabled: boolean, requestId?: string) {
      return request<JobFairShare>(path(`/${id}/share/enabled`), {
        method: "PATCH",
        data: { enabled },
        headers: requestIdHeaders(requestId),
      });
    },
  };
}

/** 招聘会与意向企业管理（需登录），对应后端 JobFairController。 */
export const jobFairApi = createJobFairApi("/job-fairs");

/**
 * 管理员代管指定用户的招聘会时切换数据接口。
 *
 * <p>接口形状与本人端完全一致，仅路径前缀改为 /admin/users/{userId}/job-fairs；
 * 后端会切换到目标用户的工作区，并允许管理员忽略公开链接启用限制修改内容。</p>
 */
export function jobFairApiFor(adminUserId?: string) {
  return adminUserId
    ? createJobFairApi(`/admin/users/${adminUserId}/job-fairs`)
    : jobFairApi;
}

/** 招聘会公开页地址。 */
export function jobFairShareUrl(shareUuid: string) {
  return `${window.location.origin}/job-fair-share/${shareUuid}`;
}

function shareQuery(params: { visitorId?: string; password?: string } = {}) {
  const search = new URLSearchParams();
  if (params.visitorId) search.set("visitorId", params.visitorId);
  if (params.password) search.set("password", params.password);
  const text = search.toString();
  return text ? `?${text}` : "";
}

/** 招聘会公开页接口（无需登录），对应后端 JobFairPublicController。 */
export const jobFairPublicApi = {
  view(uuid: string, visitorId?: string, password?: string) {
    // 密码错误 / 缺少密码的 401 属于公开页门禁，不能触发全局登录失效。
    return request<JobFairPublicView>(
      `/job-fair-share/${uuid}${shareQuery({ visitorId, password })}`,
      { handleUnauthorized: false },
    );
  },
  addComment(uuid: string, input: JobFairCommentInput, password?: string) {
    return request<JobFairComment>(
      `/job-fair-share/${uuid}/comments${shareQuery({ password })}`,
      {
        method: "POST",
        data: input,
        handleUnauthorized: false,
      },
    );
  },
  react(
    uuid: string,
    commentId: string,
    input: JobFairReactionInput,
    password?: string,
  ) {
    return request<JobFairComment>(
      `/job-fair-share/${uuid}/comments/${commentId}/reaction${shareQuery({ password })}`,
      {
        method: "POST",
        data: input,
        handleUnauthorized: false,
      },
    );
  },
};
