import axios from "axios";

/**
 * 扩展内所有 HTTP 请求统一使用 axios。
 * 使用 fetch adapter，保证在 Service Worker 与扩展页面中行为一致；
 * validateStatus 始终返回 true，由业务层根据响应状态码解析后端的统一响应结构。
 */
export const http = axios.create({
  adapter: "fetch",
  validateStatus: () => true,
  headers: { Accept: "application/json" },
});
