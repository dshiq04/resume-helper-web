import { createContext, useContext, type RefObject } from "react";
import type { InputRef } from "antd";
import type { Category, CredentialInfo } from "../shared/types";

export type PopupBusyKind = "connect" | "sso" | "submit" | null;

export interface PopupContextValue {
  offline: boolean;
  connectError: string;
  activeEnvName: string;
  serverUrl: string;
  accessCode: string;
  info: CredentialInfo | null;
  company: string;
  link: string;
  category: Category;
  busy: PopupBusyKind;
  setAccessCode: (value: string) => void;
  updateCompany: (value: string) => void;
  updateLink: (value: string) => void;
  selectCategory: (value: Category) => void;
  handleConnect: () => Promise<void>;
  handleSsoLogin: () => Promise<void>;
  handleClear: () => void;
  handleSubmit: () => Promise<void>;
  openConnect: () => void;
  companyInputRef: RefObject<InputRef>;
  linkInputRef: RefObject<InputRef>;
}

export const PopupContext = createContext<PopupContextValue | null>(null);

export function usePopupContext(): PopupContextValue {
  const context = useContext(PopupContext);
  if (!context) {
    throw new Error("usePopupContext must be used within PopupContext.Provider");
  }
  return context;
}
