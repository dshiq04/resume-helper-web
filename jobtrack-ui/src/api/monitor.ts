import { request } from "./client";

export interface MonitorSnapshot {
  generatedAt: string;
  application: {
    name: string;
    startTime: string;
    uptimeSeconds: number;
    javaVersion: string;
    pid: number;
  };
  system: {
    os: string;
    arch: string;
    version: string;
    processors: number;
    loadAverage: number;
    cpuUsage?: number;
    processCpuUsage?: number;
    memoryTotal?: number;
    memoryFree?: number;
    memoryUsed?: number;
  };
  jvm: {
    heapUsed: number;
    heapCommitted: number;
    heapMax: number;
    nonHeapUsed: number;
    threadCount: number;
    peakThreadCount: number;
    daemonThreadCount: number;
  };
  database: {
    connected: boolean;
    message?: string;
    latencyMs: number;
    poolName?: string;
    active?: number;
    idle?: number;
    total?: number;
    waiting?: number;
  };
  redis: {
    enabled: boolean;
    mode: string;
    degraded: boolean;
    host: string;
    connected: boolean;
    latencyMs?: number;
    message?: string;
  };
  sessions: {
    online: number | null;
    mode: string;
  };
  storage: {
    path: string;
    total?: number;
    free?: number;
    used?: number;
    usablePercent?: number;
  };
}

/** 监控看板接口：独立令牌，不复用业务 JWT。 */
export const monitorApi = {
  login(username: string, password: string) {
    return request<{ token: string }>("/monitor/login", {
      method: "POST",
      data: { username, password },
    });
  },
  logout(token: string) {
    return request<void>("/monitor/logout", {
      method: "POST",
      headers: { "X-Monitor-Token": token },
    });
  },
  overview(token: string) {
    return request<MonitorSnapshot>("/monitor/overview", {
      headers: { "X-Monitor-Token": token },
    });
  },
};
