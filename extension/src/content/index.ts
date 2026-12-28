(function () {
  const win = window as unknown as { __jobtrackResumePanelInjected?: boolean };
  if (win.__jobtrackResumePanelInjected) return;
  win.__jobtrackResumePanelInjected = true;

  const HOST_ID = "jobtrack-resume-panel-host";
  const EXT_ORIGIN = chrome.runtime.getURL("").replace(/\/$/, "");
  let activeFrame: HTMLIFrameElement | null = null;

  function removePanel() {
    const host = document.getElementById(HOST_ID);
    if (host) {
      host.remove();
    }
    activeFrame = null;
  }

  function buildFrameUrl(link: string, title: string) {
    const params = new URLSearchParams();
    params.set("embedded", "1");
    if (link) params.set("link", link);
    if (title) params.set("title", title);
    return `${chrome.runtime.getURL("popup.html")}?${params.toString()}`;
  }

  function showPanel() {
    removePanel();

    const host = document.createElement("div");
    host.id = HOST_ID;
    const shadow = host.attachShadow({ mode: "open" });

    const style = document.createElement("style");
    style.textContent = `
      :host {
        all: initial;
        position: fixed !important;
        top: 16px !important;
        right: 16px !important;
        left: auto !important;
        bottom: auto !important;
        z-index: 2147483647 !important;
        display: block !important;
        width: 380px !important;
        max-width: calc(100vw - 32px) !important;
        height: auto !important;
        margin: 0 !important;
        padding: 0 !important;
        border: 0 !important;
        border-radius: 12px;
        background: #f3f4fa;
        box-shadow: 0 10px 30px rgba(15, 23, 42, 0.22);
        overflow: hidden;
      }
      iframe {
        display: block;
        width: 100%;
        height: 360px;
        border: 0;
        background: #f3f4fa;
      }
    `;

    const iframe = document.createElement("iframe");
    iframe.title = chrome.i18n.getMessage("quickEntryTitle") || "履途 ResumeTrail · 快速录入";
    iframe.src = buildFrameUrl(window.location.href, document.title);
    iframe.style.height = "360px";

    shadow.appendChild(style);
    shadow.appendChild(iframe);
    (document.body || document.documentElement).appendChild(host);
    activeFrame = iframe;
  }

  chrome.runtime.onMessage.addListener((message: { type?: string } | undefined, _sender, sendResponse) => {
    if (!message || message.type !== "jobtrack:toggle-panel") return undefined;
    if (document.getElementById(HOST_ID)) {
      removePanel();
    } else {
      showPanel();
    }
    sendResponse({ ok: true });
    return undefined;
  });

  window.addEventListener("message", (event) => {
    if (event.origin !== EXT_ORIGIN) return;
    const data = event.data as Record<string, unknown> | null;
    if (!data || typeof data !== "object") return;

    if (data.type === "jobtrack:close-panel") {
      removePanel();
      return;
    }

    if (data.type === "jobtrack:panel-height") {
      if (!activeFrame || !activeFrame.isConnected) return;
      const height = Number(data.height);
      if (!Number.isFinite(height) || height <= 0) return;
      const maxHeight = Math.max(120, Math.round(window.innerHeight * 0.85));
      activeFrame.style.height = `${Math.min(Math.max(Math.ceil(height), 60), maxHeight)}px`;
    }
  });
})();
