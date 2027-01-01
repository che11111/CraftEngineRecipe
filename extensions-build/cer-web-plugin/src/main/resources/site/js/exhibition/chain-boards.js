"use strict";

const defaultBoardSize = 3, maxBoardSize = 10;
const singleBoards = ["steps", "itemKinds", "itemQuantity", "branches"];
const boardFields = ["overall", ...singleBoards];
const scoreMetrics = [...singleBoards, "depth"];
const boardTieBreakers = ["steps", "itemKinds", "branches"];

// 同一产物可能有多种方案。每个产物在每项参考分布中只占一票。
function scoreOverall(entries) {
  const bestByProduct = new Map();
  for (const entry of entries) {
    const best = bestByProduct.get(entry.item);
    if (!best || (entry.grounded && !best.grounded)) {
      bestByProduct.set(entry.item, {...entry});
    } else if (entry.grounded === best.grounded) {
      for (const field of scoreMetrics) {
        if (entry[field] > best[field]) best[field] = entry[field];
      }
    }
  }
  const distributions = scoreMetrics.map(field => [...bestByProduct.values()]
    .map(best => best[field])
    .sort((a, b) => a < b ? -1 : a > b ? 1 : 0));

  // 百分位使用“小于或等于”的产物数。数量和分支可超过安全整数，比较时保留 BigInt。
  function countAtMost(sorted, value) {
    let low = 0, high = sorted.length;
    while (low < high) {
      const mid = Math.floor((low + high) / 2);
      if (sorted[mid] <= value) low = mid + 1;
      else high = mid;
    }
    return low;
  }
  for (const entry of entries) {
    const counts = scoreMetrics.map((field, i) => countAtMost(distributions[i], entry[field]));
    entry.overall = 100 * counts.reduce((sum, n) => sum + n, 0) / (scoreMetrics.length * bestByProduct.size);
    entry.weakestRank = Math.min(...counts);
  }
}

// 按「查看合成链」实际打开的方案给排行榜计分，同一产物的替代配方也参与。
// 各榜单分别去重，因为不同指标下排名最高的配方可能不同。
async function rankRecipeChains(chains) {
  const newBoard = () => Object.fromEntries(boardFields.map(field => [field, []]));
  const all = newBoard(), byProvider = new Map();
  function precedes(a, b, field) {
    if (a.grounded !== b.grounded) return a.grounded;
    if (a[field] !== b[field]) return a[field] > b[field];
    if (field === "overall" && a.weakestRank !== b.weakestRank) return a.weakestRank > b.weakestRank;
    for (const other of boardTieBreakers) {
      if (a[other] !== b[other]) return a[other] > b[other];
    }
    return a.index < b.index;
  }
  function add(boards, entry) {
    for (const field of boardFields) {
      const entries = boards[field];
      const previous = entries.findIndex(row => row.item === entry.item);
      if (previous !== -1) {
        if (!precedes(entry, entries[previous], field)) continue;
        entries.splice(previous, 1);
      }
      const before = entries.findIndex(row => precedes(entry, row, field));
      entries.splice(before === -1 ? entries.length : before, 0, entry);
      if (entries.length > maxBoardSize) entries.pop();
    }
  }
  const candidates = [];
  let deadline = performance.now() + 8;
  for (const root of chains.candidates()) {
    if (performance.now() >= deadline) {
      await new Promise(resolve => setTimeout(resolve, 0));
      deadline = performance.now() + 8;
    }
    candidates.push({...root, ...chainMetrics(chains.plan(root.index, root.item))});
  }
  scoreOverall(candidates);
  for (const entry of candidates) {
    add(all, entry);
    const provider = /^cer-item:([^/]+)\//.exec(entry.item)?.[1];
    if (provider) {
      if (!byProvider.has(provider)) byProvider.set(provider, newBoard());
      add(byProvider.get(provider), entry);
    }
  }
  return {...all, byProvider};
}

const providerNames = new Map([
  ["minecraft","Minecraft"], ["slimefun","Slimefun"], ["craftengine","CraftEngine"],
  ["customfishing","CustomFishing"], ["pylon","Pylon"], ["mekanized","Mekanized"]
]);
let activeBoard = "overall", activeProvider = "", boardExpanded = false, galleryBoards, rankingPending;

function renderBoardSources(words) {
  const select = byId("board-source");
  byId("board-source-label").textContent = words.source;
  const providers = new Set(["minecraft", "slimefun", "craftengine"]);
  if (galleryBoards) {
    for (const key of [...galleryBoards.byProvider.keys()].sort()) providers.add(key);
  }
  select.replaceChildren();
  for (const key of ["", ...providers]) {
    const option = el("option", key ? providerNames.get(key) ?? key : words.allSources);
    option.value = key;
    select.append(option);
  }
  select.value = activeProvider;
  select.onchange = () => { activeProvider = select.value; boardExpanded = false; renderLongest(); };
}

function renderLongest() {
  const words = ui.exhibition.rankings;
  const section = byId("longest"), status = byId("board-status");
  const chains = recipeChains();
  section.hidden = false;
  const overall = activeBoard === "overall";
  section.classList.toggle("board-overall", overall);
  renderBoardSources(words);
  byId("longest-heading").textContent = words.title;
  const switches = byId("board-switches").children;
  boardFields.forEach((field, i) => {
    const button = switches[i];
    button.textContent = words.sortBy[field];
    button.setAttribute("aria-pressed", String(field === activeBoard));
    button.onclick = () => {
      if (activeBoard === field) return;
      activeBoard = field;
      boardExpanded = false;
      renderLongest();
    };
  });
  status.hidden = Boolean(galleryBoards);
  if (!galleryBoards) {
    status.textContent = words.loading;
    rankingPending ??= rankRecipeChains(chains).then(boards => {
      galleryBoards = boards;
      if (!byId("gallery").hidden) renderLongest();
    });
    return;
  }
  const board = activeProvider ? galleryBoards.byProvider.get(activeProvider) : galleryBoards;
  const entries = board?.[activeBoard] ?? [];
  const limit = byId("board-limit");
  limit.hidden = entries.length <= defaultBoardSize;
  limit.textContent = boardExpanded ? words.showTopThree : words.showTopTen;
  limit.setAttribute("aria-expanded", String(boardExpanded));
  limit.onclick = () => { boardExpanded = !boardExpanded; renderLongest(); };
  status.hidden = entries.length > 0;
  status.textContent = entries.length ? "" : words.emptySource;
  const fields = overall ? ["overall", ...scoreMetrics] : scoreMetrics;
  const headings = byId("board-columns");
  headings.hidden = !entries.length;
  headings.replaceChildren(el("span", words.product));
  fields.forEach(field => headings.append(el("span", words.metrics[field], field === activeBoard ? "board-selected" : "")));
  const list = byId("longest-list");
  list.replaceChildren();
  const visible = boardExpanded ? entries : entries.slice(0, defaultBoardSize);
  for (const [rank, entry] of visible.entries()) {
    const row = el("li"), product = el("div", undefined, "board-product");
    const number = el("span", String(rank + 1), "chain-rank");
    number.setAttribute("aria-hidden", "true");
    const iconIndex = variantInRecipe(db.recipes[entry.index], "result", entry.item);
    const info = el("div"), name = el("h3", itemName(iconIndex) || entry.item);
    const actions = el("div", undefined, "chain-actions");
    const canvas = el("button", ui.chain.canvas + " ↗");
    canvas.onclick = () => openBoardCanvas(entry, rank);
    actions.append(canvas);
    info.append(name, actions);
    const icon = image(iconIndex, true);
    if (iconIndex !== undefined) bindTooltip(icon, () => description(iconIndex));
    product.append(number, icon, info);
    const metrics = el("dl", undefined, "board-values");
    fields.forEach(field => {
      const value = el("div", undefined, field === activeBoard ? "board-selected" : "");
      const format = field === "overall" ? {minimumFractionDigits: 2, maximumFractionDigits: 3} : undefined;
      value.append(el("dt", words.metrics[field]), el("dd", entry[field].toLocaleString(locale.replace("_", "-"), format)));
      metrics.append(value);
    });
    row.append(product, metrics);
    list.append(row);
  }
}
