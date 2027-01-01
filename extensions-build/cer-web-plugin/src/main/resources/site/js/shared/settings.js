"use strict";

const darkPreference = matchMedia("(prefers-color-scheme: dark)");
const languageSelectors = [byId("locale"), byId("settings-locale")];
const desktopLayout = matchMedia("(min-width: 981px)");
const stationLayoutAnchor = document.createComment("workstation layout position");
byId("workstations").before(stationLayoutAnchor);

function applyStationLayout() {
  const stations = byId("workstations");
  const directories = byId("station-directories");
  if (stationSidebarActive()) {
    directories.after(stations);
    directories.append(byId("station-groups"));
  } else {
    stationLayoutAnchor.after(stations);
    byId("station").before(byId("station-groups"));
  }
  directories.hidden = !stationSidebarActive() || byId("browser-content").hidden;
  if (ui) renderStations();
}

function stationSidebarActive() {
  return desktopLayout.matches && document.documentElement.dataset.stationLayout === "sidebar";
}

applyStationLayout();
if (desktopLayout.addEventListener) desktopLayout.addEventListener("change", applyStationLayout);
else desktopLayout.addListener(applyStationLayout);

function storePreference(key, value) {
  try { localStorage.setItem(key, value); } catch {}
}

function isDark() {
  const theme = document.documentElement.dataset.theme;
  return theme ? theme === "dark" : darkPreference.matches;
}

function updateSettings() {
  if (!ui) return;
  const text = ui.settings, theme = byId("settings-theme");
  byId("theme-label").textContent = text.theme;
  for (const opt of theme.options) opt.textContent = text.themeOptions[opt.value];
  theme.value = document.documentElement.dataset.theme || "system";
  const header = byId("theme");
  header.title = text.themeOptions.dark;
  header.setAttribute("aria-label", text.themeOptions.dark);
  header.setAttribute("aria-pressed", String(isDark()));
  byId("language-label").textContent = text.language;
  byId("station-layout-label").textContent = text.stationLayout;
  byId("station-layout-hint").textContent = text.stationLayoutHint;
  const stationLayout = byId("settings-station-layout");
  for (const option of stationLayout.options) option.textContent = text.stationLayoutOptions[option.value];
  stationLayout.value = document.documentElement.dataset.stationLayout;
  byId("locale").setAttribute("aria-label", text.language);
  byId("sounds-label").textContent = text.sounds;
  byId("game-sounds").checked = gameSounds.enabled;
  byId("fold-label").textContent = text.fold;
  updateFoldHint();
  byId("fold-inventory").checked = document.documentElement.dataset.foldInventory === "true";
}

function setTheme(value) {
  if (value === "system") delete document.documentElement.dataset.theme;
  else document.documentElement.dataset.theme = value;
  storePreference("cer-theme", value);
  updateSettings();
}

function syncLanguage(value) {
  for (const select of languageSelectors) select.value = value;
}

function initializeSettings() {
  byId("theme").onclick = () => setTheme(isDark() ? "light" : "dark");
  byId("settings-theme").onchange = event => setTheme(event.target.value);
  byId("settings-station-layout").onchange = event => {
    document.documentElement.dataset.stationLayout = event.target.value;
    storePreference("cer-station-layout", event.target.value);
    applyStationLayout();
  };
  const systemChanged = () => {
    document.documentElement.toggleAttribute("data-system-dark", darkPreference.matches);
    updateSettings();
  };
  if (darkPreference.addEventListener) darkPreference.addEventListener("change", systemChanged);
  else darkPreference.addListener(systemChanged);
  byId("game-sounds").onchange = event => gameSounds.setEnabled(event.target.checked);
  byId("fold-inventory").onchange = event => {
    const value = String(event.target.checked);
    document.documentElement.dataset.foldInventory = value;
    storePreference("cer-fold-inventory", value);
  };
  for (const select of languageSelectors) {
    for (const code of db.locales) {
      const tag = code.replace("_","-");
      const languageCode = code.split("_")[0];
      const shared = db.locales.some(other => other !== code && other.split("_")[0] === languageCode);
      const headerTag = {zh_CN:"zh-Hans", zh_TW:"zh-Hant"}[code] || (shared ? tag : languageCode);
      const name = typeof Intl.DisplayNames === "function"
        ? new Intl.DisplayNames([tag], {type:"language"}).of(select.id === "locale" ? headerTag : tag)
        : tag;
      select.add(new Option(name,code));
    }
    select.onchange = () => {
      syncLanguage(select.value);
      language(select.value, true);
    };
  }
  let saved;
  try { saved = localStorage.getItem("cer-locale"); } catch {}
  const value = db.locales.includes(saved) ? saved :
    db.locales.find(code => code.replace("_","-").toLowerCase() === navigator.language.toLowerCase())
    || db.locales.find(code => code.startsWith(navigator.language.split("-")[0]))
    || (db.locales.includes("en_US") ? "en_US" : db.locales[0]);
  syncLanguage(value);
  updateSettings();
  return value;
}

function updateFoldHint() {
  const range = db.inventoryFold;
  byId("fold-hint").textContent = ui.settings.foldHint.replace(
    /\{(from|to|height)\}/g, (_, field) => String(range[field]));
}
