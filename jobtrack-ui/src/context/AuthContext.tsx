import { useEffect, useRef, type ReactNode } from "react";
import { setToken } from "../utils/request";
import type { AuthResponse } from "../api/types";
import { useAppDispatch, useAppSelector } from "../store/hooks";
import {
  clearSession as clearSessionAction,
  initializeAuth,
  loginTotpUser,
  loginUser,
  logoutUser,
  refreshCurrentUser,
  registerUser,
  setUser,
  type LoginResult,
} from "../store/slices/authSlice";
import { resetTabs } from "../store/slices/tabsSlice";

interface LoginInput {
  username: string;
  password: string;
  captchaId?: string;
  captchaCode?: string;
}

interface RegisterInput extends LoginInput {
  confirmPassword?: string;
  displayName?: string;
  tenantName?: string;
  contactType?: "phone" | "email";
  countryCode?: string;
  phone?: string;
  email?: string;
  agreementAccepted?: boolean;
  agreementLanguage?: string;
  agreementTimezone?: string;
}

/**
 * 对外的 useAuth 保持不变，内部状态全部由 Redux Toolkit 管理。
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const dispatch = useAppDispatch();
  // 开发环境 StrictMode 会双挂载：只初始化一次，避免重复发 /auth/me 探测请求
  // 在令牌失效时产生两条 401 控制台噪声。
  const initializedRef = useRef(false);

  useEffect(() => {
    if (initializedRef.current) return;
    initializedRef.current = true;
    void dispatch(initializeAuth());
    const handler = () => dispatch(clearSessionAction());
    window.addEventListener("jobtrack:unauthorized", handler);
    return () => window.removeEventListener("jobtrack:unauthorized", handler);
  }, [dispatch]);

  return <>{children}</>;
}

export function useAuth() {
  const dispatch = useAppDispatch();
  const user = useAppSelector((state) => state.auth.user);
  const loading = useAppSelector((state) => state.auth.loading);

  return {
    user,
    loading,
    async login(input: LoginInput): Promise<LoginResult> {
      const result = await dispatch(loginUser(input)).unwrap();
      // 2FA 账号第一步不建立会话，不清空工作区标签；第二步通过后再清理。
      if ("user" in result) {
        dispatch(resetTabs());
      }
      return result;
    },
    async loginTotp(ticket: string, code: string) {
      await dispatch(loginTotpUser({ ticket, code })).unwrap();
      dispatch(resetTabs());
    },
    async register(input: RegisterInput) {
      await dispatch(registerUser(input)).unwrap();
      dispatch(resetTabs());
    },
    async logout() {
      await dispatch(logoutUser()).unwrap();
      dispatch(resetTabs());
    },
    /** 仅清理本地登录态；服务端令牌已失效时使用，避免再发一次注定 401 的请求。 */
    clearSession() {
      dispatch(clearSessionAction());
      dispatch(resetTabs());
    },
    async refreshUser() {
      await dispatch(refreshCurrentUser()).unwrap();
    },
    applySession(session: AuthResponse) {
      if (!session.token || !session.user) {
        return;
      }
      setToken(session.token);
      dispatch(setUser(session.user));
    },
  };
}
