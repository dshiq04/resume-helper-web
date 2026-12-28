import { useMemo } from "react";
import { adminApi } from "../../api/admin";
import {
  ResumeLibraryEditor,
  type ResumeLibraryApi,
} from "../../features/profile/ResumeLibraryEditor";

/** 管理员查看与代管指定用户的结构化简历集：复用个人简历页的完整交互。 */
export function AdminUserResumeSetsPanel({ userId }: { userId: string }) {
  const api = useMemo<ResumeLibraryApi>(
    () => ({
      resumes: () => adminApi.userResumeSets(userId),
      resumeDetail: (id) => adminApi.userResumeSet(userId, id),
      createResume: (input) => adminApi.createUserResumeSet(userId, input),
      updateResume: (id, input) => adminApi.updateUserResumeSet(userId, id, input),
      deleteResume: (id) => adminApi.deleteUserResumeSet(userId, id),
    }),
    [userId],
  );
  return <ResumeLibraryEditor api={api} />;
}
