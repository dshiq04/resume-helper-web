import { request } from "../utils/request";
import type { PageResult } from "./types";

export type NotificationMode = "IMMEDIATE" | "SCHEDULED";

export interface NotificationInput {
  title: string;
  content: string;
  enabled: boolean;
  mode: NotificationMode;
  scheduledAt?: string | null;
  senderId?: string | null;
  recipientType?: "ALL" | "SPECIFIC";
  recipientIds?: string[];
}

export interface NotificationSender {
  id: string;
  username: string;
  displayName?: string | null;
  avatarUrl?: string | null;
}

export type NotificationRecipient = NotificationSender;

export interface AdminNotification {
  id: string;
  title: string;
  content: string;
  enabled: boolean;
  mode: NotificationMode | string;
  status: "SCHEDULED" | "PUBLISHED" | string;
  scheduledAt?: string | null;
  publishedAt?: string | null;
  createdBy?: string | null;
  createdByName?: string | null;
  senderId?: string | null;
  senderName?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
  readCount: number;
  unreadCount: number;
  totalCount: number;
  recipientType?: "ALL" | "SPECIFIC" | string;
  recipientIds?: string[];
}

export interface NotificationReader {
  userId: string;
  username?: string | null;
  displayName?: string | null;
  avatarUrl?: string | null;
  readAt?: string | null;
}

export interface NotificationReaders {
  notificationId: string;
  title: string;
  readCount: number;
  unreadCount: number;
  totalCount: number;
  readUsers: NotificationReader[];
  unreadUsers: NotificationReader[];
}

export interface UserNotification {
  id: string;
  title: string;
  read: boolean;
  publishedAt?: string | null;
}

export interface UserNotificationDetail {
  id: string;
  title: string;
  content: string;
  read: boolean;
  readAt?: string | null;
  publishedAt?: string | null;
  senderName?: string | null;
}

export interface NotificationImageResult {
  id: string;
  url: string;
}

/** 通知管理接口（仅管理员可用），对应后端 /api/admin/notifications。 */
export const notificationAdminApi = {
  list(params: { page?: number; pageSize?: number; search?: string } = {}) {
    const search = new URLSearchParams();
    search.set("page", String(params.page ?? 1));
    search.set("pageSize", String(params.pageSize ?? 20));
    if (params.search) search.set("search", params.search);
    return request<PageResult<AdminNotification>>(`/admin/notifications?${search.toString()}`);
  },
  get(id: string) {
    return request<AdminNotification>(`/admin/notifications/${id}`);
  },
  senders(search?: string) {
    const query = new URLSearchParams();
    if (search) query.set("search", search);
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<NotificationSender[]>(`/admin/notifications/senders${suffix}`);
  },
  recipients(search?: string) {
    const query = new URLSearchParams();
    if (search) query.set("search", search);
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return request<NotificationRecipient[]>(`/admin/notifications/recipients${suffix}`);
  },
  create(input: NotificationInput) {
    return request<AdminNotification>("/admin/notifications", {
      method: "POST",
      data: input,
    });
  },
  update(id: string, input: NotificationInput) {
    return request<AdminNotification>(`/admin/notifications/${id}`, {
      method: "PUT",
      data: input,
    });
  },
  setEnabled(id: string, enabled: boolean) {
    return request<AdminNotification>(`/admin/notifications/${id}/enabled`, {
      method: "PUT",
      data: { enabled },
    });
  },
  remove(id: string) {
    return request<{ deleted: boolean }>(`/admin/notifications/${id}`, {
      method: "DELETE",
    });
  },
  readers(id: string) {
    return request<NotificationReaders>(`/admin/notifications/${id}/readers`);
  },
  /** 管理员查看指定用户收到的通知（与用户端通知中心规则一致）。 */
  userNotifications(
    userId: string,
    params: {
      page?: number;
      pageSize?: number;
      search?: string;
      status?: string;
    } = {},
  ) {
    const query = new URLSearchParams();
    query.set("page", String(params.page ?? 1));
    query.set("pageSize", String(params.pageSize ?? 10));
    if (params.search) query.set("search", params.search);
    if (params.status) query.set("status", params.status);
    return request<PageResult<UserNotification>>(
      `/admin/users/${encodeURIComponent(userId)}/notifications?${query.toString()}`,
    );
  },
  userNotificationDetail(userId: string, notificationId: string) {
    return request<UserNotificationDetail>(
      `/admin/users/${encodeURIComponent(userId)}/notifications/${encodeURIComponent(notificationId)}`,
    );
  },
  uploadImage(file: File) {
    const data = new FormData();
    data.append("file", file);
    return request<NotificationImageResult>("/admin/notifications/images", {
      method: "POST",
      data,
      timeout: 60_000,
    });
  },
};

/** 普通用户通知中心接口，对应后端 /api/notifications。 */
export const notificationApi = {
  list(
    params: {
      page?: number;
      pageSize?: number;
      search?: string;
      status?: string;
    } = {},
  ) {
    const query = new URLSearchParams();
    query.set("page", String(params.page ?? 1));
    query.set("pageSize", String(params.pageSize ?? 10));
    if (params.search) query.set("search", params.search);
    if (params.status) query.set("status", params.status);
    return request<PageResult<UserNotification>>(`/notifications?${query.toString()}`);
  },
  unreadCount() {
    return request<{ count: number }>("/notifications/unread-count");
  },
  detail(id: string) {
    return request<UserNotificationDetail>(`/notifications/${id}`);
  },
  markRead(id: string) {
    return request<UserNotificationDetail>(`/notifications/${id}/read`, {
      method: "POST",
    });
  },
};
