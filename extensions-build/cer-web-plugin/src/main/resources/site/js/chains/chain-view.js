"use strict";

function variantInRecipe(recipe, role, id) {
  for (const page of recipe.pages || []) {
    for (const slot of page) {
      if (slot.role !== role) continue;
      const found = slot.items.find(i => db.items[i].id === id);
      if (found !== undefined) return found;
    }
  }
  return itemIds.get(id);
}

async function renderRecipePreview(body, index, close) {
  const recipe = db.recipes[index];
  try {
    await ensureRecipeData(index);
  } catch {
    body.textContent = ui.itemData.unavailable;
    return;
  }
  let currentPage = 0;
  function draw() {
    hideTip();
    body.replaceChildren();
    const info = el("div", undefined, "preview-info");
    const move = delta => {
      const next = currentPage + delta;
      if (next < 0 || next >= recipe.pages.length) return;
      currentPage = next;
      draw();
    };
    body.append(recipePanel(index, currentPage, info, move, close));
    if (recipe.pages.length > 1) {
      const pager = el("div", undefined, "pager");
      const prev = el("button", "‹"), next = el("button", "›");
      prev.setAttribute("aria-label", ui.navigation.previous); next.setAttribute("aria-label", ui.navigation.next);
      prev.disabled = currentPage === 0; next.disabled = currentPage === recipe.pages.length - 1;
      prev.onclick = () => move(-1); next.onclick = () => move(1);
      pager.append(prev, el("output", (currentPage + 1) + " / " + recipe.pages.length), next);
      body.append(pager);
    }
    body.append(info);
  }
  draw();
}

let selectedChainOutput;
function goToRecipe(index, expand, saveHistory = true, output) {
  leaveChainFullscreen();
  if (saveHistory && active !== index) remember();
  selectChainRecipe(index, expand, output);
  (expand ? byId("recipe-chain") : byId("name")).scrollIntoView({block:"start"});
}

function selectChainRecipe(index, expand, output) {
  selectedChainOutput = output === undefined ? undefined : {index, item:output};
  if (active !== index) {
    byId("search").value = ""; stationFilter = ""; lookup = null;
    active = index; page = 0; cycle = 0;
    renderStations(); refresh(true);
  }
  if (expand) {
    byId("recipe-chain").open = true;
    renderPlan();
  }
}

let displayedPlan, displayedOutput, displayedLocale, displayedGraph, disposeDetails;
function renderPlan() {
  const section = byId("recipe-chain"), content = byId("chain-content"), words = ui.chain;
  if (selectedChainOutput?.index !== active) selectedChainOutput = undefined;
  const output = selectedChainOutput?.item ?? db.recipes[active]?.outputs[0];
  const sameTarget = displayedPlan === active && displayedOutput === output;
  section.hidden = active < 0 || !Object.keys(db.recipes[active].yields).length;
  byId("chain-heading").textContent = words.heading;
  if (section.hidden || !section.open) {
    if (!section.hidden && sameTarget) return;
    disposeDetails?.(); disposeDetails = undefined;
    displayedGraph?.dispose(); displayedGraph = null;
    content.replaceChildren();
    displayedPlan = undefined;
    return;
  }
  if (sameTarget && displayedLocale === locale) return;
  disposeDetails?.();
  const edits = sameTarget ? displayedGraph?.edits() : undefined;
  displayedGraph?.dispose();
  content.replaceChildren();
  displayedPlan = active; displayedOutput = output; displayedLocale = locale;
  const plan = recipeChains().plan(active, output);
  const stationBranches = stationRecipeBranches(plan, recipeChains(), db.recipes, db.stations, db.items);
  displayedGraph = renderChainGraph(content, graphPlanWithStationBranches(plan, stationBranches), edits);
  disposeDetails = renderChainDetails(content, plan, stationBranches);
}
document.getElementById("recipe-chain").addEventListener("toggle", () => { if (labels) renderPlan(); });
