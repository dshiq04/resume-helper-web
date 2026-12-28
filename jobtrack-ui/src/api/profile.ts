import { request } from "../utils/request";
import type { ResumeContent } from "../features/profile/resumeTypes";

export interface UserResumeSummary {
  id: string;
  name: string;
  visible: boolean;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface UserResumeResponse extends UserResumeSummary {
  userId: string;
  content: ResumeContent | Record<string, never>;
}

export interface PublicCollectionItem {
  id: string;
  name: string;
  shareUuid: string;
  itemCount: number;
  updatedAt?: string | null;
}

export interface PublicShareItem {
  shareUuid: string;
  companyName: string;
  position?: string | null;
  status?: string | null;
  category?: string | null;
  year?: number | null;
  appliedAt?: string | null;
}

export interface PublicJobFairItem {
  id: string;
  name: string;
  location?: string | null;
  companyCount?: number | null;
  startAt?: string | null;
  endAt?: string | null;
  shareUuid: string;
}

export interface PublicResumeItem {
  id: string;
  name: string;
  visible?: boolean;
  content: ResumeContent | Record<string, never>;
}

export interface PublicProfile {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl?: string | null;
  gender?: string | null;
  jobStatus?: string | null;
  school?: string | null;
  major?: string | null;
  degree?: string | null;
  company?: string | null;
  title?: string | null;
  targetPosition?: string | null;
  expectedSalary?: string | null;
  location?: string | null;
  bio?: string | null;
  skills?: string | null;
  resumeVisible: boolean;
  resumeName?: string | null;
  resume: ResumeContent | Record<string, never>;
  resumes?: PublicResumeItem[];
  owner: boolean;
  /** 账号状态：NORMAL 正常 / BANNED 已封禁 / CANCELLED 已注销（含停用） */
  accountStatus?: "NORMAL" | "BANNED" | "CANCELLED";
  accountStatusMessage?: string | null;
  resumeCount?: number;
  collectionCount?: number;
  shareCount?: number;
  jobFairCount?: number;
  collections: PublicCollectionItem[];
  shares: PublicShareItem[];
  jobFairs: PublicJobFairItem[];
}

export interface DirectoryUser {
  userId: string;
  username: string;
  displayName: string;
  avatarUrl?: string | null;
  gender?: string | null;
  jobStatus?: string | null;
  school?: string | null;
  company?: string | null;
  targetPosition?: string | null;
}

/** 结构化个人简历、公开个人主页与用户目录接口。 */
export const profileApi = {
  resume() {
    return request<UserResumeResponse>("/account/resume");
  },
  saveResume(input: { visible: boolean; content: ResumeContent }) {
    return request<UserResumeResponse>("/account/resume", { method: "PUT", data: input });
  },
  resumes() {
    return request<UserResumeSummary[]>("/account/resumes");
  },
  resumeDetail(id: string) {
    return request<UserResumeResponse>(`/account/resumes/${encodeURIComponent(id)}`);
  },
  createResume(input: { name: string; content?: ResumeContent }) {
    return request<UserResumeResponse>("/account/resumes", { method: "POST", data: input });
  },
  updateResume(
    id: string,
    input: { name?: string; visible?: boolean; content?: ResumeContent },
  ) {
    return request<UserResumeResponse>(`/account/resumes/${encodeURIComponent(id)}`, {
      method: "PUT",
      data: input,
    });
  },
  deleteResume(id: string) {
    return request<{ deleted: boolean }>(`/account/resumes/${encodeURIComponent(id)}`, {
      method: "DELETE",
    });
  },
  publicProfile(userId: string) {
    return request<PublicProfile>(`/public-profiles/${encodeURIComponent(userId)}`);
  },
  searchUsers(keyword: string) {
    return request<DirectoryUser[]>(
      `/directory/users?keyword=${encodeURIComponent(keyword.trim())}`,
    );
  },
};
