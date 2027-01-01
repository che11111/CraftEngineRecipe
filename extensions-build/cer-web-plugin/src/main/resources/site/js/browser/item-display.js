"use strict";

const formatting = /§(#[0-9a-f]{6}|[0-9a-fk-or])/gi;
const palette = ["#000000", "#0000aa", "#00aa00", "#00aaaa", "#aa0000", "#aa00aa", "#ffaa00", "#aaaaaa",
                 "#555555", "#5555ff", "#55ff55", "#55ffff", "#ff5555", "#ff55ff", "#ffff55", "#ffffff"];
function itemName(index) {
  return (labels.names[index] || db.items[index]?.id || "").replace(formatting, "");
}
function itemSummary(index) {
  const count = db.items[index]?.summaryLines;
  return count ? (labels.lore[index] || []).slice(0, count).join(" · ").replace(formatting, "") : "";
}
const firstResults = db.recipes.map(recipe => {
  const id = recipe.outputs[0];
  for (const slots of recipe.pages || []) {
    const result = slots.find(slot => slot.role === "result" && db.items[slot.items[0]]?.id === id);
    if (result) return result.items[0];
  }
  return itemIds.get(id);
});
function outputName(index) {
  return itemName(firstResults[index]) || db.recipes[index].id;
}
function styledLine(raw, cls) {
  const line = el("div", undefined, cls);
  let start = 0, style = {}, decoration = [];
  const append = text => {
    if (!text) return;
    const span = el("span", text);
    Object.assign(span.style, style);
    span.style.textDecorationLine = decoration.join(" ");
    line.append(span);
  };
  for (const match of raw.matchAll(formatting)) {
    append(raw.slice(start, match.index));
    start = match.index + match[0].length;
    const code = match[1].toLowerCase();
    if (code.length > 1 || "0123456789abcdefr".includes(code)) {
      style = {};
      decoration = [];
      if (code !== "r") style.color = code.startsWith("#") ? code : palette[parseInt(code, 16)];
    } else if (code === "l") style.fontWeight = "bold";
    else if (code === "o") style.fontStyle = "italic";
    else if (code === "n") decoration.push("underline");
    else if (code === "m") decoration.push("line-through");
    else if (code === "k") style.webkitTextSecurity = "square";
  }
  append(raw.slice(start));
  return line;
}
function description(index, name, lore) {
  const lines = document.createDocumentFragment();
  lines.append(styledLine(name ?? labels.names[index] ?? itemName(index), "item-name"));
  for (const line of lore ?? labels.lore[index] ?? []) lines.append(styledLine(line, "item-lore"));
  return lines;
}

const tip = byId("item-tip");
let tipOwner, tipPoint;
function hideTip() {
  tip.hidden = true;
  tipOwner?.removeAttribute("aria-describedby");
  tipOwner = null;
  tipPoint = null;
}
function positionTip() {
  if (!tipOwner?.isConnected) { hideTip(); return; }
  const box = tipOwner.getBoundingClientRect(), margin = 10;
  const x = tipPoint?.[0] ?? box.right, y = tipPoint?.[1] ?? box.top;
  const width = tip.offsetWidth, height = tip.offsetHeight;
  const right = x + 14, below = y + 14;
  tip.style.left = Math.max(margin, right + width <= innerWidth - margin ? right : x - width - 14) + "px";
  tip.style.top = Math.max(margin, below + height <= innerHeight - margin ? below : Math.min(y - height - 10, innerHeight - height - margin)) + "px";
}
function showTip(owner, point) {
  if (tipOwner !== owner || tip.hidden) {
    hideTip();
    const host = owner.closest(".chain-graph") || document.body;
    if (tip.parentNode !== host) host.append(tip);
    tipOwner = owner;
    tip.replaceChildren(owner.describeItem());
    tip.scrollTop = 0;
    owner.setAttribute("aria-describedby", "item-tip");
    tip.hidden = false;
  }
  tipPoint = point;
  positionTip();
}
function bindTooltip(owner, content) {
  owner.describeItem = content;
  owner.addEventListener("pointerenter", e => { if (e.pointerType !== "touch") showTip(owner, [e.clientX, e.clientY]); });
  owner.addEventListener("pointermove", e => {
    if (tipOwner === owner && e.pointerType !== "touch") {
      tipPoint = [e.clientX, e.clientY];
      positionTip();
    }
  });
  owner.addEventListener("wheel", e => {
    if (tipOwner !== owner || tip.scrollHeight <= tip.clientHeight) return;
    const previous = tip.scrollTop;
    tip.scrollTop += e.deltaY * (e.deltaMode === 1 ? 20 : e.deltaMode === 2 ? tip.clientHeight : 1);
    if (tip.scrollTop !== previous) e.preventDefault();
  }, {passive: false});
  owner.addEventListener("pointerleave", () => { if (tipOwner === owner) hideTip(); });
  owner.addEventListener("focus", () => { if (owner.matches(":focus-visible")) showTip(owner); });
  owner.addEventListener("blur", () => { if (tipOwner === owner) hideTip(); });
}
document.addEventListener("keydown", e => { if (e.key === "Escape") hideTip(); });
document.addEventListener("pointerdown", hideTip);
window.addEventListener("resize", hideTip);
document.addEventListener("scroll", e => { if (e.target !== tip) hideTip(); }, true);
function image(index, focusable = false) {
  const item = db.items[index];
  const e = item?.image ? el("img") : el("span",Array.from(itemName(index))[0] || "?","placeholder");
  if (!item) return e;
  if (item.image) {
    e.src = item.image;
    e.alt = "";
  }
  e.dataset.iconIndex = index;
  if (focusable) {
    e.tabIndex = 0;
    e.setAttribute("role", "button");
    e.setAttribute("aria-label", itemName(index));
    e.setAttribute("aria-haspopup", "dialog");
  }
  return e;
}
