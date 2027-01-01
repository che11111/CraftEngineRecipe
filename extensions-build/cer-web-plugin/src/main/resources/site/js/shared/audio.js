"use strict";

const gameSounds = (() => {
  const playing = new Set();
  let enabled = true;
  try { enabled = localStorage.getItem("cer-game-sounds") !== "false"; } catch {}

  function play(action) {
    const clips = db.sounds?.[action];
    if (!enabled || !clips?.length) return;
    let pick = Math.random() * clips.reduce((sum, clip) => sum + clip.weight, 0);
    const clip = clips.find(entry => (pick -= entry.weight) < 0) || clips[0];
    if (clip.volume <= 0) return;
    const sound = new Audio(siteResource("assets/sounds/" + clip.file));
    sound.volume = Math.min(1, clip.volume);
    sound.preservesPitch = false;
    sound.playbackRate = Math.min(2, Math.max(0.5, clip.pitch));
    playing.add(sound);
    const release = () => playing.delete(sound);
    sound.onended = sound.onerror = release;
    sound.play().catch(release);
  }

  function setEnabled(value) {
    enabled = value;
    storePreference("cer-game-sounds", String(value));
    if (enabled) play("click");
    else {
      for (const sound of playing) sound.pause();
      playing.clear();
    }
  }

  // 查看器先判断物品是否有匹配配方，再处理查询操作。
  document.addEventListener("click", event => {
    const target = event.target;
    if (target.closest(".graph-viewport")?.suppressClick && event.detail) return;
    if (target.closest("[data-icon-index], .brand img") && !target.closest("#viewer")) return;
    const control = target.closest("button, summary, a[href]");
    if (!control || control.disabled || control.closest("[inert]")) return;
    if (control.matches("#icon-close, [data-sound=query]")) return;
    if (control.matches('#back, [data-role="back"]')) play("back");
    else if (control.matches('.pager button, [data-role="next"], [data-role="previous"]')) play("page");
    else if (control.matches(".station-tile, .folder, #all-stations, .site-views a")) play("category");
    else if (!control.matches(".slot")) play("click");
  }, true);
  document.addEventListener("focusin", event => {
    if (event.target.id === "search") play("search");
  });
  document.addEventListener("change", event => {
    if (event.target.matches("select, #fold-inventory")) play("click");
  });
  return { play, setEnabled, get enabled() { return enabled; } };
})();
