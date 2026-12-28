import { REQUEST_ID_HEADER, request } from "../utils/request";
import { encryptedRequest } from "../utils/secureForm";
import type { ResumeContent } from "../features/profile/resumeTypes";
import type { UserResumeResponse, UserResumeSummary } from "./profile";
import type {
  AccessToken,
  AccessTokenInput,
  AccessTokenLogPage,
  AdminUser,
  AdminUserDetail,
  AdminUserPage,
  Application,
  ApplicationInput,
  ApplicationList,
  ApplicationSuggest,
  ApplicationUpdate,
  DeleteResult,
  OnlineUser,
  PageResult,
  SsoSession,
  PendingEvent,
  PendingEventInput,
  PermissionItem,
  Resume,
  ResumeList,
  HistoryResponse,
  MaintenanceStatus,
  MaintenanceStartInput,
  MaintenanceRecordPage,
  ShareInfo,
  ShareLinkDetail,
  ShareLinkManage,
  Status,
  UserAgreementRecord,
  UserOperationPage,
  UserProfile,
} from "./types";
import type { ShareLinkListParams, ShareLinkUpdateInput } from "./share";

function requestIdHeaders(requestId?: string) {
  return requestId ? { [REQUEST_ID_HEADER]: requestId } : undefined;
}

/** 管理员控制台接口，对应后端 /api/admin/**。 */
export const adminApi = {
  users(params: { search?: string; status?: string; page?: number; pageSize?: number } = {}) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    if (params.search) search.set("search", params.search);
    if (params.status) search.set("status", params.status);
    return request<AdminUserPage>(`/admin/users?${search.toString()}`);
  },
  user(id: string) {
    return request<AdminUserDetail>(`/admin/users/${id}`);
  },
  /** 用户协议签署记录：管理员查看状态并按签署语言导出。 */
  userAgreement(id: string) {
    return request<UserAgreementRecord>(`/admin/users/${id}/agreement`);
  },
  /** 用户操作记录：按用户、类型与时间范围分页查询。 */
  operations(
    params: {
      userId?: string;
      type?: string;
      from?: string;
      to?: string;
      keyword?: string;
      page?: number;
      pageSize?: number;
    } = {},
  ) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    if (params.userId) search.set("userId", String(params.userId));
    if (params.type && params.type !== "ALL") search.set("type", params.type);
    if (params.from) search.set("from", params.from);
    if (params.to) search.set("to", params.to);
    if (params.keyword) search.set("keyword", params.keyword);
    return request<UserOperationPage>(`/admin/operations?${search.toString()}`);
  },
  updateUser(id: string, input: { username: string; displayName: string; tenantName: string }) {
    return request<AdminUser>(`/admin/users/${id}`, { method: "PUT", data: input });
  },
  saveProfile(id: string, input: UserProfile) {
    return request<UserProfile>(`/admin/users/${id}/profile`, { method: "PUT", data: input });
  },
  saveContact(id: string, input: { countryCode?: string; phone?: string; email?: string }) {
    return request<UserProfile>(`/admin/users/${id}/contact`, { method: "PUT", data: input });
  },
  uploadAvatar(id: string, file: File) {
    const data = new FormData();
    data.append("file", file);
    return request<UserProfile>(`/admin/users/${id}/avatar`, { method: "POST", data });
  },
  resetPassword(id: string, newPassword: string) {
    return encryptedRequest<AdminUser>(`/admin/users/${id}/password`, { newPassword });
  },
  updateStatus(
    id: string,
    input: {
      status: "NORMAL" | "CANCELLED" | "BANNED";
      banType?: "PERMANENT" | "TEMPORARY";
      banUntil?: string | null;
      reason?: string;
    },
  ) {
    return request<AdminUser>(`/admin/users/${id}/status`, {
      method: "PUT",
      data: input,
    });
  },
  deleteUser(id: string) {
    return request<{ deleted: boolean }>(`/admin/users/${id}`, { method: "DELETE" });
  },
  /** 管理员关闭用户二次验证。 */
  disableTwoFactor(id: string) {
    return request<AdminUser>(`/admin/users/${id}/2fa/disable`, { method: "POST" });
  },
  /** 管理员分页查看用户全部 OAuth 2.1 单点登录会话（含已退出/已过期），支持多条件筛选。 */
  ssoSessions(
    id: string,
    params: {
      page?: number;
      pageSize?: number;
      clientIds?: string[];
      scopes?: string[];
      from?: string;
      to?: string;
    } = {},
  ) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    (params.clientIds ?? []).forEach((value) => search.append("clientIds", value));
    (params.scopes ?? []).forEach((value) => search.append("scopes", value));
    if (params.from) search.set("from", params.from);
    if (params.to) search.set("to", params.to);
    return request<PageResult<SsoSession>>(`/admin/users/${id}/sso?${search.toString()}`);
  },
  /** 管理员退出指定用户的一条单点登录会话（效果与普通用户退出登录一致）。 */
  logoutSsoSession(id: string, sessionId: string) {
    return request<{ revoked: boolean }>(
      `/admin/users/${id}/sso/${encodeURIComponent(sessionId)}/logout`,
      { method: "POST" },
    );
  },
  /** 管理员删除指定用户的一条单点登录会话记录。 */
  deleteSsoSession(id: string, sessionId: string) {
    return request<{ deleted: boolean }>(
      `/admin/users/${id}/sso/${encodeURIComponent(sessionId)}`,
      { method: "DELETE" },
    );
  },
  /** 管理员批量退出指定用户的单点登录会话。 */
  batchLogoutSsoSessions(id: string, sessionIds: string[]) {
    return request<{ revoked: number }>(`/admin/users/${id}/sso/batch-logout`, {
      method: "POST",
      data: { ids: sessionIds },
    });
  },
  /** 管理员批量删除指定用户的单点登录会话记录。 */
  batchDeleteSsoSessions(id: string, sessionIds: string[]) {
    return request<{ deleted: number }>(`/admin/users/${id}/sso/batch-delete`, {
      method: "POST",
      data: { ids: sessionIds },
    });
  },
  tokens(id: string) {
    return request<AccessToken[]>(`/admin/users/${id}/tokens`);
  },
  createToken(id: string, input: AccessTokenInput) {
    return request<AccessToken>(`/admin/users/${id}/tokens`, {
      method: "POST",
      data: input,
    });
  },
  updateTokenStatus(id: string, tokenId: string, enabled: boolean) {
    return request<AccessToken>(`/admin/users/${id}/tokens/${tokenId}/enabled`, {
      method: "PUT",
      data: { enabled },
    });
  },
  deleteToken(id: string, tokenId: string) {
    return request<{ deleted: boolean }>(`/admin/users/${id}/tokens/${tokenId}`, {
      method: "DELETE",
    });
  },
  tokenLogs(
    id: string,
    params: { page?: number; pageSize?: number; name?: string; result?: string } = {},
  ) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    if (params.name) search.set("name", params.name);
    if (params.result) search.set("result", params.result);
    return request<AccessTokenLogPage>(`/admin/users/${id}/tokens/logs?${search.toString()}`);
  },
  applications(
    id: string,
    params: {
      search?: string;
      category?: string;
      status?: string;
      channel?: string;
      priority?: string;
      year?: number;
      page?: number;
      pageSize?: number;
    } = {},
  ) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    if (params.search) search.set("search", params.search);
    if (params.category && params.category !== "all") search.set("category", params.category);
    if (params.status && params.status !== "all") search.set("status", params.status);
    if (params.channel) search.set("channel", params.channel);
    if (params.priority) search.set("priority", params.priority);
    if (params.year) search.set("year", String(params.year));
    return request<ApplicationList>(`/admin/users/${id}/applications?${search.toString()}`);
  },
  createApplication(id: string, input: ApplicationInput) {
    return request<Application>(`/admin/users/${id}/applications`, {
      method: "POST",
      data: input,
    });
  },
  application(id: string, applicationId: string) {
    return request<Application>(`/admin/users/${id}/applications/${applicationId}`);
  },
  applicationHistory(id: string, applicationId: string) {
    return request<HistoryResponse>(`/admin/users/${id}/applications/${applicationId}/history`);
  },
  appendApplicationHistory(
    id: string,
    applicationId: string,
    input: { status: Status; changedAt: string },
  ) {
    return request<{ items: unknown[] }>(
      `/admin/users/${id}/applications/${applicationId}/history`,
      { method: "POST", data: input },
    );
  },
  deleteApplicationHistory(id: string, applicationId: string, changeId: string) {
    return request<HistoryResponse>(
      `/admin/users/${id}/applications/${applicationId}/history/${changeId}`,
      { method: "DELETE" },
    );
  },
  updateApplication(id: string, applicationId: string, input: ApplicationUpdate) {
    return request<Application>(`/admin/users/${id}/applications/${applicationId}`, {
      method: "PUT",
      data: input,
    });
  },
  deleteApplication(id: string, applicationId: string) {
    return request<DeleteResult>(`/admin/users/${id}/applications/${applicationId}`, {
      method: "DELETE",
    });
  },
  applicationCompanies(id: string, search?: string) {
    const query = new URLSearchParams();
    if (search) query.set("search", search);
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<{ items: string[] }>(`/admin/users/${id}/applications/companies${suffix}`);
  },
  suggestApplications(id: string, search?: string, page = 1, pageSize = 20) {
    const query = new URLSearchParams();
    query.set("page", String(page));
    query.set("pageSize", String(pageSize));
    if (search) query.set("search", search);
    return request<{
      items: ApplicationSuggest[];
      total: number;
      page: number;
      pageSize: number;
    }>(`/admin/users/${id}/applications/suggest?${query.toString()}`);
  },
  userShareLinks(id: string, params: ShareLinkListParams) {
    const query = new URLSearchParams();
    query.set("page", String(params.page));
    query.set("pageSize", String(params.pageSize));
    if (params.search) query.set("search", params.search);
    if (params.status) query.set("status", params.status);
    if (params.type) query.set("type", params.type);
    return request<PageResult<ShareLinkManage>>(
      `/admin/users/${id}/share-links?${query.toString()}`,
    );
  },
  batchCloseUserShareLinks(id: string, uuids: string[], requestId?: string) {
    return request<{ revoked: number }>(`/admin/users/${id}/share-links/batch-close`, {
      method: "POST",
      data: { ids: uuids },
      headers: requestIdHeaders(requestId),
    });
  },
  batchReopenUserShareLinks(id: string, uuids: string[], requestId?: string) {
    return request<{ reopened: number }>(`/admin/users/${id}/share-links/batch-reopen`, {
      method: "POST",
      data: { ids: uuids },
      headers: requestIdHeaders(requestId),
    });
  },
  batchDeleteUserShareLinks(id: string, uuids: string[], requestId?: string) {
    return request<{ deleted: number }>(`/admin/users/${id}/share-links/batch-delete`, {
      method: "POST",
      data: { ids: uuids },
      headers: requestIdHeaders(requestId),
    });
  },
  updateUserShareLink(id: string, uuid: string, input: ShareLinkUpdateInput, requestId?: string) {
    return request(`/admin/users/${id}/share-links/${uuid}`, {
      method: "PUT",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  deleteUserShareLink(id: string, uuid: string, requestId?: string) {
    return request<DeleteResult>(`/admin/users/${id}/share-links/${uuid}`, {
      method: "DELETE",
      headers: requestIdHeaders(requestId),
    });
  },
  userShareLinkDetail(id: string, uuid: string) {
    return request<ShareLinkDetail>(`/admin/users/${id}/share-links/${uuid}`);
  },
  userShareLinkInfo(id: string, shareId: string) {
    return request<ShareInfo>(`/admin/users/${id}/share-links/${shareId}/share-info`);
  },
  pendingEvents(
    id: string,
    params: { search?: string; eventType?: string; page?: number; pageSize?: number } = {},
  ) {
    const query = new URLSearchParams();
    query.set("page", String(params.page ?? 1));
    query.set("pageSize", String(params.pageSize ?? 10));
    if (params.search) query.set("search", params.search);
    if (params.eventType) query.set("eventType", params.eventType);
    return request<{
      items: PendingEvent[];
      total: number;
      page: number;
      pageSize: number;
    }>(`/admin/users/${id}/pending-events?${query.toString()}`);
  },
  createUserPendingEvent(id: string, input: PendingEventInput, requestId?: string) {
    return request<PendingEvent>(`/admin/users/${id}/pending-events`, {
      method: "POST",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  updateUserPendingEvent(
    id: string,
    eventId: string,
    input: PendingEventInput,
    requestId?: string,
  ) {
    return request<PendingEvent>(`/admin/users/${id}/pending-events/${eventId}`, {
      method: "PUT",
      data: input,
      headers: requestIdHeaders(requestId),
    });
  },
  deleteUserPendingEvent(id: string, eventId: string, requestId?: string) {
    return request<DeleteResult>(`/admin/users/${id}/pending-events/${eventId}`, {
      method: "DELETE",
      headers: requestIdHeaders(requestId),
    });
  },
  resumes(id: string, search?: string) {
    const query = new URLSearchParams();
    if (search) query.set("search", search);
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<ResumeList>(`/admin/users/${id}/resumes${suffix}`);
  },
  createResume(id: string, name: string, tags: string[], file: File) {
    const data = new FormData();
    data.append("name", name);
    data.append("tags", JSON.stringify(tags));
    data.append("file", file);
    return request<Resume>(`/admin/users/${id}/resumes`, {
      method: "POST",
      data,
      timeout: 120_000,
    });
  },
  updateResume(id: string, resumeId: string, input: { name?: string; tags?: string[]; pinned?: boolean }) {
    return request<Resume>(`/admin/users/${id}/resumes/${resumeId}`, {
      method: "PUT",
      data: input,
    });
  },
  deleteResume(id: string, resumeId: string) {
    return request<DeleteResult>(`/admin/users/${id}/resumes/${resumeId}`, {
      method: "DELETE",
    });
  },
  resumeFile(id: string, resumeId: string) {
    return request<Blob>(`/admin/users/${id}/resumes/${resumeId}/file`, {
      responseType: "blob",
    });
  },
  userResumeSets(id: string) {
    return request<UserResumeSummary[]>(`/admin/users/${id}/resume-sets`);
  },
  userResumeSet(id: string, resumeId: string) {
    return request<UserResumeResponse>(
      `/admin/users/${id}/resume-sets/${encodeURIComponent(resumeId)}`,
    );
  },
  createUserResumeSet(id: string, input: { name: string; content?: ResumeContent }) {
    return request<UserResumeResponse>(`/admin/users/${id}/resume-sets`, {
      method: "POST",
      data: input,
    });
  },
  updateUserResumeSet(
    id: string,
    resumeId: string,
    input: { name?: string; visible?: boolean; content?: ResumeContent },
  ) {
    return request<UserResumeResponse>(
      `/admin/users/${id}/resume-sets/${encodeURIComponent(resumeId)}`,
      { method: "PUT", data: input },
    );
  },
  deleteUserResumeSet(id: string, resumeId: string) {
    return request<{ deleted: boolean }>(
      `/admin/users/${id}/resume-sets/${encodeURIComponent(resumeId)}`,
      { method: "DELETE" },
    );
  },
  online() {
    return request<OnlineUser[]>("/admin/online");
  },
  kick(id: string) {
    return request<{ kicked: boolean; sessions: number }>(`/admin/online/${id}/kick`, {
      method: "POST",
    });
  },
  permissions() {
    return request<PermissionItem[]>("/admin/permissions");
  },
  permissionUsers(search?: string) {
    const query = new URLSearchParams();
    query.set("page", "1");
    query.set("pageSize", "200");
    if (search) query.set("search", search);
    return request<AdminUserPage>(`/admin/permissions/users?${query.toString()}`);
  },
  userPermissions(id: string) {
    return request<string[]>(`/admin/users/${id}/permissions`);
  },
  grant(id: string, code: string) {
    return request<AdminUser>(`/admin/users/${id}/permissions`, {
      method: "POST",
      data: { code },
    });
  },
  revoke(id: string, code: string) {
    return request<AdminUser>(`/admin/users/${id}/permissions/${encodeURIComponent(code)}`, {
      method: "DELETE",
    });
  },
  maintenance() {
    return request<MaintenanceStatus>("/admin/maintenance");
  },
  maintenanceRecords(params: { page?: number; pageSize?: number } = {}) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 10));
    return request<MaintenanceRecordPage>(`/admin/maintenance/records?${search.toString()}`);
  },
  startMaintenance(input: MaintenanceStartInput) {
    return request<MaintenanceStatus>("/admin/maintenance/start", {
      method: "POST",
      data: input,
    });
  },
  updateMaintenance(input: MaintenanceStartInput) {
    return request<MaintenanceStatus>("/admin/maintenance", {
      method: "PUT",
      data: input,
    });
  },
  stopMaintenance() {
    return request<MaintenanceStatus>("/admin/maintenance/stop", {
      method: "POST",
    });
  },
};
