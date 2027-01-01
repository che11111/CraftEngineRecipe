"use strict";

function leaveChainFullscreen() {
  // Following a recipe or item from the graph navigates within the browser.
  if (history.state?.fromExhibition && location.hash.startsWith(graphHashPrefix))
    history.replaceState(null, "", "#browse");
  displayedGraph?.closeFullscreen();
}

function graphFullscreen(box, bar, words, onChange) {
  const button = graphToolButton("fullscreen", words.fullscreen);
  const dialog = el("dialog",undefined,"graph-full-dialog");
  dialog.setAttribute("aria-label", words.heading);
  const isOpen = () => document.fullscreenElement === box || dialog.open;
  let lastOpen = false, opening = false;
  function update() {
    const full = isOpen();
    button.setAttribute("aria-pressed", String(full));
    const tool = full ? "exitFullscreen" : "fullscreen";
    setGraphTool(button, tool, words[tool]);
    if (lastOpen !== full) {
      lastOpen = full;
      onChange(full);
    }
  }
  async function open(native = true) {
    if (isOpen() || opening) return;
    if (native && document.fullscreenEnabled && box.requestFullscreen) {
      opening = true;
      try {
        await box.requestFullscreen();
        if (!opening && document.fullscreenElement === box) await document.exitFullscreen();
        opening = false;
        return;
      } catch {
        if (!opening) return;
        opening = false;
      }
    }
    if (!box.isConnected) return;
    box.before(dialog);
    dialog.append(box);
    dialog.showModal();
    button.focus();
    update();
  }
  function close() {
    opening = false;
    if (document.fullscreenElement === box) document.exitFullscreen().catch(() => {});
    if (dialog.open) {
      dialog.close();
      restore();
    }
    if (lastOpen) {
      lastOpen = false;
      onChange(false);
    }
  }
  button.onclick = () => { if (isOpen()) close(); else open(); };
  function restore() {
    if (!dialog.open && box.parentNode === dialog) dialog.replaceWith(box);
    update();
  }
  dialog.onclose = () => {
    restore();
    if (!dialog.open && button.getClientRects().length) button.focus({preventScroll:true});
  };
  document.addEventListener("fullscreenchange",update);
  bar.append(button);
  update();
  function dispose() {
    document.removeEventListener("fullscreenchange", update);
    dialog.onclose = null;
    lastOpen = false;
    close();
    if (box.contains(tip)) document.body.append(tip);
  }
  return {open, close, isOpen, dispose};
}

function graphRecipePreview(plot, view, stationForRecipe, focusStation) {
  const popup = el("section",undefined,"graph-recipe-preview");
  popup.hidden = true;
  const head = el("div",undefined,"graph-preview-head");
  const label = el("strong"), close = el("button","×");
  close.setAttribute("aria-label", ui.navigation.close);
  head.append(label,close);
  const stationLink = el("button", undefined, "graph-preview-station");
  stationLink.type = "button";
  const body = el("div",undefined,"graph-preview-body");
  popup.append(head,stationLink,body);
  plot.append(popup);
  let current;
  function hide() {
    if (!current) return;
    if (popup.contains(tipOwner)) hideTip();
    popup.hidden = true; body.replaceChildren(); current = null;
  }
  function position() {
    if (!current) return;
    const area = plot.getBoundingClientRect(), anchor = current.card.getBoundingClientRect();
    const available = area.width - popup.offsetWidth - 5;
    const left = anchor.right - area.left + 5;
    const x = left <= available ? left : anchor.left - area.left - popup.offsetWidth - 5;
    popup.style.left = Math.max(5, Math.min(available, x)) + "px";
    popup.style.top = Math.max(5, Math.min(area.height - popup.offsetHeight - 5,
        (anchor.top + anchor.bottom) / 2 - area.top - popup.offsetHeight / 2)) + "px";
  }
  function show(n) {
    const recipeIndex = n?.step?.index ?? n?.station?.recipeIndex;
    if (recipeIndex === undefined || !db.recipes[recipeIndex]) { hide(); return false; }
    if (n !== current) {
      current = n;
      label.textContent = graphNodeName(n);
      popup.setAttribute("aria-label",label.textContent);
      const station = stationForRecipe(n);
      stationLink.hidden = !station;
      if (station) {
        stationLink.textContent = ui.graph.station + " · " + graphNodeName(station) + " ◎";
        stationLink.onclick = () => { hide(); focusStation(station); };
      }
      popup.hidden = false;
      renderRecipePreview(body, recipeIndex, hide);
    }
    position();
    return true;
  }
  close.onclick = hide;
  view.addEventListener("pointerdown",hide);
  plot.addEventListener("keydown", e => {
    if (e.key !== "Escape" || popup.hidden) return;
    hide(); e.preventDefault(); e.stopPropagation();
  });
  const resize = new ResizeObserver(position);
  resize.observe(popup);
  return {show,hide,dispose() { hide(); resize.disconnect(); }};
}
