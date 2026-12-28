/* 履途 ResumeTrail 离线缓存：应用壳缓存优先，接口始终走网络。
 * 缓存版本变更后，activate 阶段会清掉全部旧版本缓存；
 * 运行时只缓存 /assets/ 带 hash 的构建产物与应用壳，并限制条目数量。 */
const CACHE = "resume-trail-v2";
const SHELL = ["/", "/index.html", "/logo.svg", "/favicon.svg", "/manifest.webmanifest"];
const ASSET_PREFIX = "/assets/";
const MAX_RUNTIME_ENTRIES = 80;

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(CACHE)
      .then((cache) => cache.addAll(SHELL))
      .then(() => self.skipWaiting())
      .catch(() => undefined),
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((key) => key !== CACHE).map((key) => caches.delete(key))))
      .then(() => self.clients.claim()),
  );
});

/** 只缓存同源的 /assets/ 构建产物与少量应用壳资源。 */
function isCacheableAsset(url) {
  if (url.origin !== self.location.origin) return false;
  if (url.pathname.startsWith(ASSET_PREFIX)) return true;
  return SHELL.includes(url.pathname);
}

/** 限制运行时缓存条目数量，超出后按插入顺序淘汰旧资源，避免发版后无限增长。 */
async function trimCache(cache) {
  const keys = await cache.keys();
  if (keys.length <= MAX_RUNTIME_ENTRIES) return;
  await Promise.all(
    keys
      .slice(0, keys.length - MAX_RUNTIME_ENTRIES)
      .map((request) => cache.delete(request)),
  );
}

/** 点击浏览器级通知：聚焦已打开的页面并跳转到通知中心，否则新开窗口。 */
self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const targetUrl = (event.notification.data && event.notification.data.url) || "/notifications";
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clients) => {
      for (const client of clients) {
        if ("focus" in client) {
          void client.focus();
          if ("navigate" in client) {
            void client.navigate(targetUrl).catch(() => undefined);
          }
          return undefined;
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
      return undefined;
    }),
  );
});

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;
  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;
  // 业务接口、监控与带查询参数的动态请求不缓存，避免读到过期数据。
  if (url.pathname.startsWith("/api/") || url.pathname.startsWith("/actuator/")) return;
  if (url.pathname.startsWith("/sba")) return;

  // 页面导航：网络优先，发版后立即拿到最新 index.html，弱网时回退缓存。
  if (request.mode === "navigate") {
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone();
            void caches.open(CACHE).then((cache) => cache.put("/index.html", copy));
          }
          return response;
        })
        .catch(() => caches.match("/index.html").then((cached) => cached || caches.match("/"))),
    );
    return;
  }

  if (!isCacheableAsset(url) || url.search) return;

  // 静态资源：缓存优先，后台更新。
  event.respondWith(
    caches.match(request).then((cached) => {
      const network = fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone();
            void caches.open(CACHE).then(async (cache) => {
              await cache.put(request, copy);
              await trimCache(cache);
            });
          }
          return response;
        })
        .catch(() => cached);
      return cached || network;
    }),
  );
});
