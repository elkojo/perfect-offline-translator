"use strict";
const api = typeof browser !== "undefined" ? browser : chrome;
const defaults = { serverUrl: "http://127.0.0.1:8765", targetLang: "sk", theme: "carbon", showSelectionPill: true, enableDoubleCopy: true };

api.storage.local.get(defaults, (res) => {
  const cfg = { ...defaults, ...(res || {}) };
  document.getElementById("target-lang").value = cfg.targetLang;
  document.getElementById("theme").value = cfg.theme;
  document.getElementById("server-url").value = cfg.serverUrl;
  document.getElementById("show-pill").checked = !!cfg.showSelectionPill;
  document.getElementById("double-copy").checked = !!cfg.enableDoubleCopy;
});

function save() {
  const serverUrl = document.getElementById("server-url").value.trim() || "http://127.0.0.1:8765";
  const next = {
    targetLang: document.getElementById("target-lang").value,
    theme: document.getElementById("theme").value,
    serverUrl,
    showSelectionPill: document.getElementById("show-pill").checked,
    enableDoubleCopy: document.getElementById("double-copy").checked,
  };
  api.storage.local.set(next, () => {
    const el = document.getElementById("saved-msg");
    el.textContent = "Saved ✓";
    setTimeout(() => { el.textContent = ""; }, 1400);
  });
}

["target-lang", "theme", "server-url", "show-pill", "double-copy"].forEach((id) => {
  document.getElementById(id).addEventListener("change", save);
});
