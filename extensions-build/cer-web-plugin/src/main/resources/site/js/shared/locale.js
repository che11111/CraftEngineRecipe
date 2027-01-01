"use strict";

const localeLoads = new Map();
let waitingForLocale = 0;

function loadLanguagePart(code, part) {
  return new Promise((resolve, reject) => {
    const script = el("script");
    script.src = siteResource("lang/" + encodeURIComponent(code) + "/" + part + ".js");
    script.onload = () => { script.remove(); resolve(); };
    script.onerror = () => { script.remove(); reject(new Error(script.src)); };
    document.head.append(script);
  });
}

function loadLanguage(code) {
  if (!localeLoads.has(code)) {
    const loaded = Promise.all(["ui", "items", "recipes"].map(part => loadLanguagePart(code, part)))
      .then(() => {
        const bundle = window.CER_LANG[code];
        if (!bundle?.ui || !bundle.stations || !bundle.folders ||
            ![bundle.names, bundle.lore, bundle.titles, bundle.notes].every(Array.isArray)) {
          throw new Error(siteResource("lang/" + encodeURIComponent(code) + "/ui.js"));
        }
        return bundle;
      }).catch(error => {
        localeLoads.delete(code);
        throw error;
      });
    localeLoads.set(code, loaded);
  }
  return localeLoads.get(code);
}

async function language(requested, save = false) {
  const token = ++waitingForLocale;
  const candidates = locale ? [requested] : [...new Set([requested, "en_US", ...db.locales])];
  for (const code of candidates) {
    if (!db.locales.includes(code)) continue;
    let bundle;
    try { bundle = await loadLanguage(code); }
    catch (error) {
      if (token !== waitingForLocale) return;
      if (locale) syncLanguage(locale);
      showLanguageError(ui || window.CER_LANG[code]?.ui, error.message);
      continue;
    }
    if (token !== waitingForLocale) return;
    locale = code;
    labels = bundle;
    ui = bundle.ui;
    syncLanguage(code);
    if (code === requested) {
      byId("language-error").hidden = true;
      if (save) storePreference("cer-locale", code);
    } else showLanguageError(ui);
    document.documentElement.lang = code.replace("_", "-");
    byId("site-copyright").textContent = db.footerCopyright || ui.copyright;
    if (db.serverName) document.querySelector(".brand img").alt = db.serverName;
    updateSettings();
    byId("search").placeholder = ui.browser.search;
    byId("search").setAttribute("aria-label", ui.browser.search);
    byId("icon-close").setAttribute("aria-label", ui.navigation.close);
    for (const [id, key] of [["prevList","previous"], ["previous","previous"], ["nextList","next"], ["next","next"], ["back","back"]]) {
      byId(id).setAttribute("aria-label", ui.navigation[key]);
    }
    renderStations();
    renderSitePage();
    refresh(true);
    break;
  }
}

function showLanguageError(dictionary, detail) {
  const alert = byId("language-error");
  alert.textContent = dictionary?.settings.loadFailed ?? detail;
  alert.hidden = false;
}

function stationName(id) {
  return labels.stations[id] || id;
}

function recipeCount(count) {
  return ui.browser.recipeCount.replace("{count}", count.toLocaleString(document.documentElement.lang));
}

function batchCount(count) {
  return ui.chain.batches.replace("{count}", count.toLocaleString(document.documentElement.lang));
}
