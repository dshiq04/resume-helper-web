import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";
import { fileURLToPath } from "node:url";

// 前后端分离：前端产物默认输出到 frontend/dist，由 Nginx 等静态服务器托管；
// 开发环境通过 Vite 代理把 /api 转发到后端。
const frontendRoot = fileURLToPath(new URL(".", import.meta.url));

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, frontendRoot, "");
  // 默认监听所有网卡，方便同一局域网内的手机/平板访问开发服务器。
  // 如需只允许本机访问，可设置 VITE_DEV_HOST=127.0.0.1。
  const devHost = env.VITE_DEV_HOST || "0.0.0.0";
  return {
    plugins: [react()],
    resolve: {
      // Ant Design 内部也引用 dayjs。统一指向同一入口，避免开发环境出现两份 dayjs
      // 实例，导致日期组件语言与设置中的语言不同步。
      alias: [
        { find: /^dayjs$/, replacement: "dayjs/dayjs.min.js" },
        // 限制 anyview 内部 shiki 全量语言包，只保留常用代码语言。
        { find: /^shiki$/, replacement: fileURLToPath(new URL("./src/utils/shikiLite.ts", import.meta.url)) },
      ],
      dedupe: ["dayjs"],
    },
    server: {
      host: devHost,
      port: 5173,
      strictPort: true,
      proxy: {
        // AIGC 独立服务（jobtrack-aigc，路由前缀 /api/aigc），优先于 /api 匹配。
        "/api/aigc": {
          target: env.VITE_AIGC_API_PROXY_TARGET || "http://127.0.0.1:18090",
          changeOrigin: true,
        },
        "/api": {
          target: env.VITE_API_PROXY_TARGET || "http://127.0.0.1:18080",
          changeOrigin: true,
        },
        "/oauth2": {
          target: env.VITE_API_PROXY_TARGET || "http://127.0.0.1:18080",
          changeOrigin: true,
        },
        "/.well-known": {
          target: env.VITE_API_PROXY_TARGET || "http://127.0.0.1:18080",
          changeOrigin: true,
        },
      },
    },
    preview: {
      host: devHost,
      port: 4173,
      strictPort: true,
    },
    build: {
      outDir: "dist",
      emptyOutDir: true,
      chunkSizeWarningLimit: 2000,
      rollupOptions: {
        output: {
          // 大依赖手动分包：echarts（统计页，配合路由懒加载）与 antd/react 框架库
          // 各自成 chunk，主包只保留业务代码；其余依赖交给默认拆包，
          // 懒加载的简历预览大依赖（anyview/pdfjs/shiki/xlsx）仍按需异步加载。
          manualChunks(id) {
            if (!id.includes("node_modules")) {
              return undefined;
            }
            if (id.includes("echarts") || id.includes("zrender")) {
              return "echarts";
            }
            if (id.includes("antd") || id.includes("@ant-design")
              || id.includes("rc-") || id.includes("@rc-component")) {
              return "antd";
            }
            if (id.includes("react") || id.includes("scheduler") || id.includes("dayjs")) {
              return "react-vendor";
            }
            return undefined;
          },
        },
      },
    },
  };
});
