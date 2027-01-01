"use strict";

function chainNodeBatches(node) {
  return node.step?.batches ?? 1n;
}

function graphNodeName(node) {
  return node.station ? stationName(node.station.stationId) : itemName(node.icon) || node.item;
}

// 工作站圆框打开的是制作这台工作站的配方，须沿制作步骤找到该配方实际使用的工作站。
function graphRecipeStationEdge(graph, node) {
  if (!node) return;
  const step = node.step ? node : node.station?.producerStep != null
    ? graph.nodes.get(node.station.producerStep) : null;
  return step?.edges?.find(edge => edge.kind === "station" && edge.to === step);
}

function highlightGraphSelection(graph, selected) {
  function mark(target, role, element) {
    target.relation = role;
    if (element) {
      if (role) element.dataset.relation = role;
      else delete element.dataset.relation;
    }
  }
  for (const target of graph.highlighted ?? []) mark(target, null, target.card ?? target.line);
  graph.selected?.card?.setAttribute("aria-pressed", "false");
  graph.selected = selected;
  graph.highlighted = [];
  if (!selected) return;
  selected.card?.setAttribute("aria-pressed", "true");
  function highlight(target, role, element) {
    mark(target, role, element);
    graph.highlighted.push(target);
  }
  highlight(selected, selected.station ? "station" : selected.step ? "product" : "ingredient", selected.card);
  for (const edge of selected.edges) {
    const incoming = edge.to === selected;
    const role = incoming && edge.kind === "station" ? "station"
      : incoming && edge.kind === "ingredient" ? "ingredient" : "product";
    const neighbor = incoming ? edge.from : edge.to;
    highlight(neighbor, role, neighbor.card);
    highlight(edge, role, edge.line);
  }
  if (selected.station) {
    const edge = graphRecipeStationEdge(graph, selected);
    if (edge) {
      highlight(edge.from, "station", edge.from.card);
      highlight(edge, "station", edge.line);
    }
  }
}

function renderChainGraph(parent, plan, edits) {
  const original = layoutChain(plan);
  if (!original.root) return;
  const cuts = edits?.cuts ?? new Set(), positions = edits?.positions ?? new Map();
  function currentLayout() {
    const next = cuts.size ? layoutChain(remainingChainPlan(original, cuts, db.recipes)) : layoutChain(plan);
    for (const n of next.nodes.values()) {
      if (positions.has(n.id)) Object.assign(n, positions.get(n.id));
    }
    return next;
  }
  let graph = cuts.size || positions.size ? currentLayout() : original;
  const words = ui.graph, box = el("section", undefined, "chain-graph");
  const bar = el("div", undefined, "graph-toolbar");
  bar.append(el("h3", words.heading));
  const view = el("div", undefined, "graph-viewport"), stage = el("div", undefined, "graph-stage");
  view.tabIndex = 0;
  view.setAttribute("role", "group"); view.setAttribute("aria-label", words.heading);
  const ns = "http://www.w3.org/2000/svg", svg = document.createElementNS(ns,"svg");
  svg.classList.add("graph-lines");
  svg.setAttribute("aria-hidden","true");
  stage.append(svg);
  const plot = el("div", undefined, "graph-plot");
  plot.append(view);
  const preview = graphRecipePreview(plot, view, node => graphRecipeStationEdge(graph, node)?.from, station => {
    camera.focus(station);
    show(station);
    station.card.focus({preventScroll:true});
  });
  const info = el("div", undefined, "graph-info");
  const title = n => n === graph.root ? words.target : n.station ? words.station
    : n.step?.stationRecipe ? words.stationRecipe : n.step ? words.step : words.ingredient;
  let selected = null, syncedHash;
  const currentLink = () => graph.root ? graphLink(graph, selected ?? graph.root) : graphLink(original, original.root);
  function syncAddress(full) {
    if (full) {
      const url = currentLink();
      syncedHash = url.hash;
      if (location.hash !== syncedHash) history.replaceState(history.state, "", url);
    } else if (syncedHash === location.hash) {
      if (history.state?.fromExhibition) history.back();
      else history.replaceState(history.state, "", "#browse");
    }
  }
  function show(n) {
    selected = n;
    if (fullscreen.isOpen()) syncAddress(true);
    cutButton.hidden = !selected;
    focusButton.disabled = !graph.root;
    download.disabled = !graph.root || download.hasAttribute("aria-busy");
    highlightGraphSelection(graph, n);
    renderInfo(n ?? graph.root, fullscreen.isOpen());
  }
  function renderInfo(n, full) {
    if (!n) {
      info.replaceChildren(el("span", words.emptyCanvas, "graph-info-title"));
      return;
    }
    const recipeIndex = n.step?.index ?? n.station?.recipeIndex;
    const recipe = recipeIndex === undefined ? null : db.recipes[recipeIndex];
    const text = el("div",undefined,"graph-info-title");
    text.append(el("strong", graphNodeName(n)), el("code",n.item));
    info.replaceChildren(text);
    if (full) return;
    const details = el("div",undefined,"graph-facts");
    // 工作站节点没有普通步骤对象，使用它对应的制作配方时按一批展示。
    // 这里不能直接读取 n.step.batches，否则点击工作站节点会在预览打开前抛出异常。
    if (recipe) details.append(el("span",stationName(recipe.station) + " · " + batchCount(chainNodeBatches(n))));
    if (n.station && itemName(n.icon) && itemName(n.icon) !== graphNodeName(n))
      details.append(el("span",itemName(n.icon)));
    if (n.cycle) details.append(el("span",ui.chain.externalInput));
    // 连线标签表示当前分支的用量，同一配方产出多种物品时也按此计算。
    for (const edge of n.edges) {
      const other = edge.to === n ? edge.from : edge.to;
      const amounts = edge.amounts.map(a=>(itemName(itemIds.get(a.item)) || a.item) + " ×" + a.amount).join(" + ");
      const name = graphNodeName(other);
      const link = el("button", edge.to === n ? "← " + (amounts || name) : "→ " + name + (amounts ? " · " + amounts : ""));
      link.dataset.sound = "query";
      link.onclick = () => { camera.focus(other); queryNode(other); };
      details.append(link);
    }
    info.append(details);
    const actions = el("div",undefined,"item-actions");
    if (recipe) {
      const open = el("button",words.viewStep); open.onclick = () => goToRecipe(recipeIndex,false);
      actions.append(open);
    }
    if (db.recipes.some(r=>r.uses.includes(n.item))) {
      const uses = el("button",ui.browser.showUses); uses.dataset.sound = "query"; uses.onclick = () => follow(n.item,"uses"); actions.append(uses);
    }
    if (actions.childElementCount) info.append(actions);
  }
  function queryNode(node) {
    node.card.focus({preventScroll:true});
    if (selected === node) {
      gameSounds.play(preview.show(node) ? "click" : "failure");
    } else {
      preview.hide();
      show(node);
      gameSounds.play("click");
    }
  }
  function createCard(n, compact) {
    const name = graphNodeName(n);
    const card = el("button",undefined,"graph-node");
    card.graphNode = n;
    card.dataset.kind = n === graph.root ? "target" : n.station ? "station"
      : n.step?.stationRecipe ? "station-step" : n.step ? "step" : "raw";
    card.setAttribute("aria-label",name); card.style.width = graph.width+"px"; card.style.height = graph.height+"px";
    card.dataset.sound = "query";
    if (compact) {
      card.setAttribute("data-overview", "");
      card.textContent = name;
    } else {
      const label = el("span",undefined,"graph-label");
      label.append(el("strong",name),el("small",title(n) + " · ×" + n.amount));
      card.append(image(n.icon),label);
    }
    card.onclick = () => queryNode(n);
    return card;
  }
  const scene = graphStage(stage, svg, createCard);
  function populateStage() {
    for (const n of graph.nodes.values()) {
      n.icon = n.station ? n.station.icon
        : n.step ? variantInRecipe(db.recipes[n.step.index],"result",n.item) : itemIds.get(n.item);
    }
    scene.reset(graph);
  }
  function warnBeforeUnload(event) {
    event.preventDefault();
    event.returnValue = true;
  }
  function cutSelected() {
    if (!selected) return;
    cuts.add(selected.id);
    window.addEventListener("beforeunload", warnBeforeUnload);
    resetView();
    view.focus({preventScroll:true});
  }
  function restoreCanvas() {
    if (!window.confirm(words.restoreConfirm)) return;
    cuts.clear();
    positions.clear();
    window.removeEventListener("beforeunload", warnBeforeUnload);
    resetView();
  }
  function resetView() {
    graph = currentLayout();
    preview.hide();
    populateStage();
    show(null);
    camera.fit(true);
  }
  box.addEventListener("keydown", event => {
    if (!selected || event.repeat || event.isComposing || event.ctrlKey || event.altKey || event.metaKey
        || !["Delete", "Backspace"].includes(event.key)
        || event.target.closest("input, textarea, select, [contenteditable=true], .graph-recipe-preview")) return;
    event.preventDefault();
    cutSelected();
  });
  populateStage();
  view.append(stage); box.append(bar,plot,info); parent.append(box);
  const camera = graphViewport(view,stage,() => graph,node => {
    scene.move(node);
    positions.set(node.id, {x:node.x, y:node.y});
    window.addEventListener("beforeunload", warnBeforeUnload);
  },preview.hide,scene.update);
  view.addEventListener("keydown", event => scene.tab(event,camera.focus));
  const focusButton = graphToolButton("focusTarget", words.focusTarget, () => camera.focus(graph.root));
  const cutButton = graphToolButton("cut", words.cut, cutSelected);
  cutButton.setAttribute("aria-keyshortcuts", "Delete");
  cutButton.hidden = true;
  const restoreButton = graphToolButton("restore", words.restore, restoreCanvas);
  const download = graphToolButton("download", words.download, async () => {
    await scene.withAll(() => downloadChainImage(graph, download));
    download.disabled = !graph.root;
  });
  bar.append(
    graphToolButton("zoomOut", words.zoomOut, () => camera.zoom(.8)),
    graphToolButton("zoomIn", words.zoomIn, () => camera.zoom(1.25)),
    graphToolButton("fit", words.fit, () => camera.fit()),
    focusButton, cutButton, restoreButton, download
  );
  addGraphShareButton(bar, words, currentLink);
  addGraphLegend(bar, plot, words, ui.exhibition.rankings.product);
  const fullscreen = graphFullscreen(box,bar,words, full => {
    syncAddress(full);
    renderInfo(selected ?? graph.root, full);
  });
  if (cuts.size || positions.size) window.addEventListener("beforeunload", warnBeforeUnload);
  show(graph.nodes.get(edits?.selected) ?? null);
  camera.fit(true);
  let lastWidth = view.clientWidth, lastHeight = view.clientHeight;
  const resize = new ResizeObserver(() => {
    if (view.clientWidth !== lastWidth || view.clientHeight !== lastHeight) {
      lastWidth = view.clientWidth; lastHeight = view.clientHeight;
      camera.fit(true);
      if (selected && selected !== graph.root) camera.focus(selected);
    }
  });
  resize.observe(view);
  return {
    edits() { return {cuts, positions, selected:selected?.id}; },
    openFullscreen: fullscreen.open,
    closeFullscreen: fullscreen.close,
    openShared(params) {
      show(params.has("node") ? sharedGraphNode(graph, params) : null);
      fullscreen.open(false);
      if (selected && selected !== graph.root) camera.focus(selected);
    },
    dispose() {
      window.removeEventListener("beforeunload", warnBeforeUnload);
      resize.disconnect(); camera.dispose(); preview.dispose(); fullscreen.dispose();
    }
  };
}
