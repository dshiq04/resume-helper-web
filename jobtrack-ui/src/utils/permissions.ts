import type { User } from "../api/types";

export const ADMIN_USERS = "ADMIN_USERS";
export const ADMIN_ONLINE = "ADMIN_ONLINE";
export const ADMIN_OPERATIONS = "ADMIN_OPERATIONS";
export const ADMIN_PERMISSIONS = "ADMIN_PERMISSIONS";
export const ADMIN_MAINTENANCE = "ADMIN_MAINTENANCE";
export const ADMIN_NOTIFICATIONS = "ADMIN_NOTIFICATIONS";
export const ADMIN_OAUTH_APPS = "ADMIN_OAUTH_APPS";
export const ADMIN_CONSOLE = "ADMIN_CONSOLE";
export const TESTER = "TESTER";

function permissionSet(user?: User | null) {
  return new Set((user?.permissions ?? []).map((code) => code.toUpperCase()));
}

function isSuperAdmin(user?: User | null) {
  if (!user) return false;
  return (user.role ?? "").toUpperCase() === "ADMIN"
    || permissionSet(user).has("ADMIN");
}

/** 拥有指定管理员权限，或拥有兼容的 ADMIN_CONSOLE / ADMIN 权限。 */
export function hasAdminPermission(user: User | null | undefined, code: string) {
  if (!user) return false;
  const set = permissionSet(user);
  return isSuperAdmin(user) || set.has(ADMIN_CONSOLE) || set.has(code.toUpperCase());
}

export function canManageUsers(user?: User | null) {
  return hasAdminPermission(user, ADMIN_USERS);
}

export function canViewOnline(user?: User | null) {
  return hasAdminPermission(user, ADMIN_ONLINE);
}

export function canViewOperations(user?: User | null) {
  return hasAdminPermission(user, ADMIN_OPERATIONS);
}

export function canGrantPermissions(user?: User | null) {
  return hasAdminPermission(user, ADMIN_PERMISSIONS);
}

/** 维护模式：管理员权限（ADMIN / ADMIN_*）可查看和操作。 */
export function canManageMaintenance(user?: User | null) {
  return hasAdminPermission(user, ADMIN_MAINTENANCE);
}

/** 通知管理：只有管理员可以发布、修改、删除通知并查看已读 / 未读用户。 */
export function canManageNotifications(user?: User | null) {
  return hasAdminPermission(user, ADMIN_NOTIFICATIONS);
}

/** 授权应用管理：维护 OAuth 2.1 单点登录应用与图标。 */
export function canManageOAuthApps(user?: User | null) {
  return hasAdminPermission(user, ADMIN_OAUTH_APPS);
}

/** 测试员权限：维护期间仍可登录并使用授权码与令牌。 */
export function isTester(user?: User | null) {
  return !!user && permissionSet(user).has(TESTER);
}

/** 当前登录用户是否可以进入管理员控制台（任意一个子权限即可）。 */
export function isAdminUser(user?: User | null) {
  return canManageUsers(user) || canViewOnline(user)
    || canViewOperations(user) || canGrantPermissions(user)
    || canManageMaintenance(user) || canManageNotifications(user)
    || canManageOAuthApps(user);
}
