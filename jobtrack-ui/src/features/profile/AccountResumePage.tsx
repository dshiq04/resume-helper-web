import { profileApi } from "../../api/profile";
import { ResumeLibraryEditor } from "./ResumeLibraryEditor";

/**
 * 结构化个人简历编辑页（账户中心 → 个人简历）。
 * 复用简历集编辑器组件，接口走当前登录用户的账户接口。
 */
export function AccountResumePage() {
  return <ResumeLibraryEditor api={profileApi} />;
}
