"use strict";

const graphHashPrefix = "#graph?";

function graphLink(graph, selected) {
  const recipe = db.recipes[graph.root.step.index];
  const params = new URLSearchParams({recipe:recipe.address, output:graph.root.item});
  if (selected !== graph.root) {
    params.set("node", selected.item);
    // 同一物品可能同时是原料、制作步骤和多台工作站的图标，保留所在分支以便精确定位。
    if (selected.station) params.set("station", selected.station.stationId);
    if (selected.station || selected.step?.stationRecipe) params.set("branch", String(selected.id));
    if (selected.step) {
      const step = db.recipes[selected.step.index];
      params.set("step", step.address);
    }
  }
  const url = new URL(location.href);
  url.hash = graphHashPrefix + params;
  return url;
}

function sharedGraphNode(graph, params) {
  const item = catalogItemAddress(params.get("node")), step = params.get("step");
  if (item !== null) {
    const station = params.get("station"), branch = params.get("branch");
    if (station || branch) {
      const matches = [...graph.nodes.values()].filter(n => n.item === item &&
        (!station || n.station?.stationId === station) &&
        (!step || n.step && recipeAddressMatches(db.recipes[n.step.index], step)));
      const target = matches.find(n => String(n.id) === branch) ?? matches[0];
      if (target) return target;
    }
    if (step === null) return graph.nodes.get(item) ?? [...graph.nodes.values()].find(n => n.item === item) ?? graph.root;
    for (const n of graph.nodes.values()) {
      if (n.item === item && n.step
          && recipeAddressMatches(db.recipes[n.step.index], step)) return n;
    }
  }
  return graph.root;
}

function openSharedGraph() {
  if (!location.hash.startsWith(graphHashPrefix)) return false;
  const params = new URLSearchParams(location.hash.slice(graphHashPrefix.length));
  const recipe = params.get("recipe"), output = catalogItemAddress(params.get("output"));
  const matches = [];
  db.recipes.forEach((candidate, index) => {
    if (recipeAddressMatches(candidate, recipe)
        && (output ? candidate.outputs.includes(output) : candidate.outputs.length)) matches.push(index);
  });
  if (matches.length !== 1) {
    history.replaceState(history.state, "", "#browse");
    return false;
  }
  const index = matches[0];
  const target = output || db.recipes[index].outputs[0];
  if (!Object.hasOwn(db.recipes[index].yields, target)) {
    history.replaceState(history.state, "", "#browse");
    leaveChainFullscreen();
    selectChainRecipe(index, false);
    return true;
  }
  selectChainRecipe(index, true, target);
  displayedGraph.openShared(params);
  return true;
}

function addGraphShareButton(bar, words, getUrl) {
  const button = graphToolButton("copyLink", words.copyLink);
  button.setAttribute("aria-live", "polite");
  bar.append(button);

  const manual = el("label", words.copyManually + " ");
  const input = el("input");
  input.type = "text";
  input.readOnly = true;
  input.size = 22;
  manual.append(input);
  input.onblur = event => { if (event.relatedTarget) manual.remove(); };

  let resetTimer;
  button.onclick = async () => {
    const url = getUrl().href;
    clearTimeout(resetTimer);
    manual.remove();
    setGraphTool(button, "copyLink", words.copyLink);
    try {
      await navigator.clipboard.writeText(url);
    } catch {
      if (!button.isConnected) return;
      // 全屏和模态框中只能聚焦图内的输入框。
      button.after(manual);
      input.value = url;
      input.focus({preventScroll:true});
      input.select();
      try { if (!document.execCommand("copy")) return; } catch { return; }
      button.focus({preventScroll:true});
      manual.remove();
    }
    setGraphTool(button, "linkCopied", words.linkCopied);
    resetTimer = setTimeout(() => { setGraphTool(button, "copyLink", words.copyLink); }, 2200);
  };
}
