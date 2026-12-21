import contentScriptPath from "../content/index.ts?script&iife";

(async () => {
  let opened = false;
  try {
    const [tab] = await chrome.tabs.query({ active: true, currentWindow: true });
    if (tab && typeof tab.id === "number") {
      try {
        await chrome.scripting.executeScript({
          target: { tabId: tab.id },
          files: [contentScriptPath],
        });
        await chrome.tabs.sendMessage(tab.id, { type: "jobtrack:toggle-panel" });
        opened = true;
      } catch {
        opened = false;
      }
    }
  } catch {
    opened = false;
  }

  try {
    if (!opened) {
      // 浏览器内置页面等无法注入脚本的场景，回退到独立窗口。
      await chrome.windows.create({
        url: chrome.runtime.getURL("popup.html"),
        type: "popup",
        width: 400,
        height: 640,
      });
    }
  } finally {
    window.close();
  }
})();
