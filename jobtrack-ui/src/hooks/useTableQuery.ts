import { useCallback, useMemo, useRef } from "react";
import { useSearchParams } from "react-router-dom";

export type TableQueryValue = string | number;

/**
 * 表格查询参数与地址栏同步。
 *
 * <p>读取时从 URL 查询参数还原（刷新、前进后退、直接粘贴链接都能保持筛选条件），
 * 修改时使用 react-router 的 setSearchParams 写回地址栏。等于默认值的参数会从
 * URL 中移除，保持地址简洁，同时不影响其他业务参数（例如 tab、password）。</p>
 */
export function useTableQuery<T extends Record<string, TableQueryValue>>(defaults: T) {
  const [searchParams, setSearchParams] = useSearchParams();
  // 默认值通常以字面量传入，用 ref 固定首屏快照，避免每次渲染都重建回调。
  const defaultsRef = useRef(defaults);

  const values = useMemo(() => {
    const result = {} as T;
    for (const key of Object.keys(defaultsRef.current) as Array<keyof T>) {
      const fallback = defaultsRef.current[key];
      const raw = searchParams.get(String(key));
      if (raw === null || raw === "") {
        result[key] = fallback;
      } else if (typeof fallback === "number") {
        const parsed = Number(raw);
        result[key] = (Number.isFinite(parsed) ? parsed : fallback) as T[keyof T];
      } else {
        result[key] = raw as T[keyof T];
      }
    }
    return result;
  }, [searchParams]);

  const setValues = useCallback(
    (patch: Partial<T>) => {
      setSearchParams(
        (previous) => {
          const next = new URLSearchParams(previous);
          for (const key of Object.keys(patch) as Array<keyof T>) {
            const value = patch[key];
            const fallback = defaultsRef.current[key];
            const text = value == null ? "" : String(value);
            if (text === "" || text === String(fallback)) {
              next.delete(String(key));
            } else {
              next.set(String(key), text);
            }
          }
          return next;
        },
        { replace: true },
      );
    },
    [setSearchParams],
  );

  return [values, setValues] as const;
}
