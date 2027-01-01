"use strict";

let galleryData;
function exhibitionRankings() {
  const stations = new Map(), ingredients = new Map(), products = new Map();
  function count(group, id) { group.set(id, (group.get(id) || 0) + 1); }
  for (const recipe of db.recipes) {
    count(stations, recipe.station);
    for (const id of new Set(recipe.inputs.flatMap(input => input.choices))) count(ingredients, id);
    for (const id of new Set(recipe.outputs)) count(products, id);
  }
  function top(group, minimum) {
    return Array.from(group.entries()).filter(entry => entry[1] >= minimum)
      .sort((first, second) => second[1] - first[1]).slice(0, 5);
  }
  return {
    totals: [db.recipes.length, db.stations.length, db.items.length, ingredients.size, products.size],
    ranks: [top(stations, 1), top(ingredients, 1), top(products, 2)]
  };
}

function leaveGallery() {
  remember();
  history.pushState(null, "", "#browse");
  renderSitePage();
}

function openBoardCanvas(entry, rank) {
  const boardPosition = {board:activeBoard, provider:activeProvider, expanded:boardExpanded, rank, scrollY:window.scrollY};
  history.replaceState({...history.state, boardPosition}, "");
  history.pushState({fromExhibition:true}, "", "#browse");
  renderSitePage();
  selectChainRecipe(entry.index, true, entry.item);
  displayedGraph.openFullscreen();
}

function exhibitLookup(id, mode) {
  leaveGallery();
  byId("search").value = "";
  stationFilter = mode === "station" ? id : "";
  if (stationFilter) selectedStationFolder = stationIndex.get(id)?.folder || "";
  lookup = stationFilter ? null : {id, mode};
  renderStations();
  refresh(false);
  byId("browser-content").scrollIntoView({block:"start"});
}

function renderExhibition(titles) {
  galleryData ??= exhibitionRankings();
  const stats = byId("catalog-stats");
  stats.replaceChildren();
  const totals = ["recipes", "stations", "items", "ingredients", "products"];
  for (const [i, value] of galleryData.totals.entries()) {
    const cell = el("div");
    cell.append(el("dt", titles.totals[totals[i]]), el("dd", value.toLocaleString(locale.replace("_", "-"))));
    stats.append(cell);
  }
  renderLongest();
  const panels = byId("highlights");
  panels.replaceChildren();
  const highlightNames = ["stations", "ingredients", "products"];
  galleryData.ranks.forEach((entries, group) => {
    if (!entries.length) return;
    const panel = el("section", undefined, "highlight-group");
    panel.append(el("h2", titles.highlights[highlightNames[group]]));
    const list = el("ol");
    const mode = ["station","inputs","outputs"][group];
    for (const [id, count] of entries) {
      const station = mode === "station" ? stationIndex.get(id) : undefined;
      const icon = station?.icon ?? itemIds.get(id);
      const label = station ? stationName(id) : itemName(icon) || id;
      const row = el("li"), button = el("button");
      button.append(image(icon), el("span", label), el("small", recipeCount(count)));
      button.onclick = () => exhibitLookup(id, mode);
      row.append(button);
      list.append(row);
    }
    panel.append(list);
    panels.append(panel);
  });
  if (!db.recipes.length) panels.append(el("p", ui.browser.noMatches));
}

function renderSitePage(event) {
  if (!labels) return;
  const view = location.hash === "#settings" ? "settings" : location.hash === "#exhibition" ? "exhibition" : "browse";
  byId("gallery").hidden = view !== "exhibition";
  byId("settings").hidden = view !== "settings";
  byId("workstations").hidden = byId("browser-content").hidden = view !== "browse";
  byId("station-directories").hidden = view !== "browse" || !stationSidebarActive();
  for (const id of ["browse", "exhibition", "settings"]) {
    const title = ui.navigation[id];
    const link = byId(id + "-link");
    link.textContent = title;
    if (id === view) {
      link.setAttribute("aria-current", "page");
      byId("heading").textContent = document.title = db.serverName ? db.serverName + " · " + title : title;
    } else link.removeAttribute("aria-current");
  }
  hideTip();
  if (view === "browse" && openSharedGraph()) return;
  leaveChainFullscreen();
  if (view !== "exhibition") return;
  const position = history.state?.boardPosition;
  const restore = position && (!byId("longest-list").childElementCount ||
      (event?.oldURL && new URL(event.oldURL).hash.startsWith(graphHashPrefix)));
  if (restore) {
    activeBoard = position.board;
    activeProvider = position.provider;
    boardExpanded = position.expanded === true;
  }
  renderExhibition(ui.exhibition);
  if (restore) {
    const focusRow = () => {
      if (location.hash !== "#exhibition" || activeBoard !== position.board || activeProvider !== position.provider) return;
      if (document.fullscreenElement) {
        document.addEventListener("fullscreenchange", focusRow, {once:true});
        return;
      }
      const row = byId("longest-list").children[position.rank];
      row?.querySelector(".chain-actions button")?.focus({preventScroll:true});
      window.scrollTo({top:position.scrollY, behavior:"instant"});
    };
    if (galleryBoards) focusRow();
    else rankingPending.then(focusRow);
  }
}
window.addEventListener("hashchange", renderSitePage);
