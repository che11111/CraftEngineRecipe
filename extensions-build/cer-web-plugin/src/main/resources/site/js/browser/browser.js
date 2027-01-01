"use strict";

const searchAliases = new Map(Array.from(itemAliases, ([alias, id]) => [slug(alias), slug(id)]));

function indexedSearch(recipe, index) {
  const entry = Array.isArray(db.search) ? db.search[index] : undefined;
  return Array.isArray(entry) ? {results:entry[0] || [], items:entry[1] || []} : undefined;
}

function refresh(preserve) {
  if (!labels) return;
  const typed = slug(byId("search").value).trim(), station = stationFilter;
  const query = searchAliases.get(typed) ?? typed;
  const matchingItems = new Set();
  if (query) db.items.forEach((item, i) => {
    if (slug(item.id).includes(query)
        || slug(itemName(i)).includes(query) || slug(itemSummary(i)).includes(query)) matchingItems.add(i);
  });
  filtered = [];
  const otherMatches = [];
  db.recipes.forEach((r,index) => {
    if (station && r.station !== station) return;
    if (lookup?.mode === "inputs") {
      if (!r.inputs.some(input => input.choices.includes(lookup.id))) return;
    } else if (lookup && !r[lookup.mode].includes(lookup.id)) return;
    const search = indexedSearch(r,index);
    if (!query || r.outputs.some(id => slug(id).includes(query) || matchingItems.has(itemIds.get(id)))
        || (search ? search.results.some(i => matchingItems.has(i))
          : (r.pages || []).some(slots => slots.some(slot => slot.role === "result" && slot.items.some(i => matchingItems.has(i)))))) {
      filtered.push(index);
      return;
    }
    if (search && ([r.id, r.address, r.station, labels.titles[index], ...r.uses].some(value =>
          slug(value).includes(query) || matchingItems.has(itemIds.get(value)))
        || search.items.some(i => matchingItems.has(i)))
        || !search && ([r.id, r.address, r.station, labels.titles[index], ...r.uses].some(value =>
          slug(value).includes(query) || matchingItems.has(itemIds.get(value)))
          || (r.pages || []).some(slots => slots.some(slot => !["previous","next","back"].includes(slot.role)
            && slot.items.some(i => matchingItems.has(i)))))) {
      otherMatches.push(index);
    }
  });
  filtered = filtered.concat(otherMatches);
  if (!preserve || !filtered.includes(active)) { active = filtered[0] ?? -1; page = 0; }
  listPage = Math.max(0,Math.floor(filtered.indexOf(active)/size));
  showList();
  detail();
}
function showList() {
  byId("count").textContent = (lookup ? (lookup.mode === "outputs" ? ui.browser.showRecipes : ui.browser.showUses)+" · " : "")+recipeCount(filtered.length);
  const list = byId("list");
  if (list.contains(tipOwner)) hideTip();
  list.replaceChildren();
  filtered.slice(listPage*size,(listPage+1)*size).forEach(i => {
    const button = el("button",undefined,"row");
    const item = firstResults[i];
    if (item !== undefined) bindTooltip(button, () => description(item));
    const caption = el("span", outputName(i));
    const summary = itemSummary(item);
    if (summary) caption.append(el("small", summary, "item-summary"));
    button.append(image(item), caption);
    button.setAttribute("aria-current",String(active === i));
    button.onclick = () => { active = i; page = 0; cycle = 0; showList(); detail(); };
    list.append(button);
  });
  byId("listPage").textContent = filtered.length ? (listPage+1)+" / "+Math.ceil(filtered.length/size) : "";
  byId("prevList").disabled = listPage === 0;
  byId("nextList").disabled = (listPage+1)*size >= filtered.length;
}
function remember() {
  byId("back").hidden = false;
  states.push({exhibition:location.hash === "#exhibition", q:byId("search").value,station:stationFilter,folder:selectedStationFolder,lookup,active,page,listPage,chainOpen:byId("recipe-chain").open});
}
function back() {
  const s = states.pop();
  if (!s) return;
  byId("search").value = s.q; stationFilter = s.station; selectedStationFolder = s.folder; renderStations();
  byId("recipe-chain").open = s.chainOpen;
  ({lookup,active,page,listPage} = s);
  refresh(true);
  if (s.exhibition && location.hash === "#browse") history.back();
}
function follow(id,mode,successSound = "success") {
  id = catalogItemAddress(id);
  if (!db.recipes.some(r => r[mode].includes(id))) {
    gameSounds.play("failure");
    return false;
  }
  gameSounds.play(successSound);
  leaveChainFullscreen();
  remember();
  lookup = {id,mode};
  byId("search").value = ""; stationFilter = ""; renderStations();
  refresh(false);
  return true;
}
function navigate(direction) {
  const r = db.recipes[active];
  if (!r) return;
  let next = page+direction;
  if (next>=0 && next<r.pages.length) page = next;
  else {
    const i = filtered.indexOf(active)+direction;
    if (i<0 || i>=filtered.length) return;
    active = filtered[i];
    listPage = Math.floor(i/size);
    page = direction<0 ? db.recipes[active].pages.length-1 : 0;
  }
  cycle = 0; showList(); detail();
}
let detailToken = 0;
async function detail() {
  const token = ++detailToken, index = active;
  const viewer = byId("viewer"), info = byId("details");
  hideTip();
  viewer.replaceChildren(); info.replaceChildren();
  byId("recipe-image-error").hidden = true;
  byId("previous").disabled = true;
  byId("next").disabled = true;
  byId("export-recipe-image").disabled = true;
  byId("back").hidden = !states.length;
  const r = db.recipes[index];
  byId("name").textContent = r ? outputName(active) : ui.browser.noMatches;
  byId("address").textContent = r?.address || "";
  byId("position").textContent = "";
  if (!r) {
    updateRecipeExportButton();
    return;
  }
  try {
    await ensureRecipeData(index);
  } catch {
    if (token === detailToken) {
      const error = byId("recipe-image-error");
      error.textContent = ui.itemData.unavailable;
      error.hidden = false;
    }
    return;
  }
  if (token !== detailToken || active !== index) return;
  updateRecipeExportButton();
  const dataButton = byId("view-item-data"), product = firstResults[active];
  dataButton.hidden = !db.items[product]?.details;
  dataButton.textContent = ui.itemData.heading;
  dataButton.onclick = () => showItemData(product);
  byId("previous").disabled = !r || (active === filtered[0] && page === 0);
  byId("next").disabled = !r || (active === filtered[filtered.length - 1] && page === r.pages.length-1);
  byId("position").textContent = r ? (filtered.indexOf(active)+1)+" / "+filtered.length+
        (r.pages.length>1 ? " · "+(page+1)+" / "+r.pages.length : "") : "";
  renderPlan();
  viewer.append(recipePanel(active, page, info, navigate, back, true));
  if (labels.notes[active].length) info.append(el("p",labels.notes[active].join("\n")));
}

let searchTimer;
byId("search").oninput = () => {
  lookup = null;
  states.length = 0;
  if (stationFilter && byId("search").value.trim()) {
    stationFilter = "";
    renderStations();
  }
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => refresh(false), 120);
};
byId("back").onclick = back;
byId("previous").onclick = () => navigate(-1); byId("next").onclick = () => navigate(1);
byId("prevList").onclick = () => { listPage--; showList(); };
byId("nextList").onclick = () => { listPage++; showList(); };
setInterval(() => {
  if (document.hidden) return;
  cycle++;
  const surface = document.fullscreenElement || document.querySelector(".graph-full-dialog[open]") || document;
  surface.querySelectorAll(".cycling-slot").forEach(node => node.redraw());
},1000);
let recipeExportBusy = false;
function updateRecipeExportButton() {
  const button = byId("export-recipe-image");
  button.disabled = recipeExportBusy || !db.recipes[active];
  button.textContent = recipeExportBusy ? ui.browser.exportingImage : ui.browser.exportImage;
  button.setAttribute("aria-busy", String(recipeExportBusy));
}
byId("export-recipe-image").onclick = async () => {
  if (recipeExportBusy || !db.recipes[active]) return;
  recipeExportBusy = true;
  updateRecipeExportButton();
  const error = byId("recipe-image-error");
  error.hidden = true;
  try {
    const {blob, filename} = await currentRecipePng();
    downloadImageBlob(blob, filename);
  } catch {
    error.textContent = ui.browser.exportImageFailed;
    error.hidden = false;
  } finally {
    recipeExportBusy = false;
    updateRecipeExportButton();
  }
};
language(initializeSettings());
