const {test} = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const scripts = path.join(__dirname, "../../main/resources/site/js");
function readScript(file) {
  return fs.readFileSync(path.join(scripts, file), "utf8");
}
const build = vm.runInThisContext(readScript("chains/chains.js") + "\nbuildRecipeChains;");

function recipe(id, yields, ...inputs) {
  return {id, address:"cer-recipe:test/" + id, outputs: Object.keys(yields), yields, inputs: inputs.map(([choices, amount]) =>
    ({choices: Array.isArray(choices) ? choices : [choices], amount}))};
}

test("finds the longest alternative and combines diamonds before rounding batch counts", () => {
  const recipes = [recipe("short", {bolt: 3}, ["metal",1]),
    recipe("ore", {ingot: 1}, ["ore",2]),
    recipe("long", {bolt: 3}, [["metal","ingot"],1]),
    recipe("A", {A: 1}, ["bolt",2]), recipe("B", {B: 1}, ["bolt",2]),
    recipe("machine", {machine: 1}, ["A",1], ["B",1])];
  const chains = build(recipes);
  assert.deepEqual(chains.longest.path.slice(0,3), ["ore","ingot","bolt"]);
  assert.equal(chains.longest.depth,4);
  const plan = chains.plan(5);
  assert.deepEqual(plan.raw,[{item:"ore",amount:4n}]);
  assert.equal(plan.steps.find(s=>s.item==="bolt").batches,2n);
  assert.equal(plan.steps.at(-1).index,5);
});

test("display-only tree outputs remain searchable and never supply fixed quantities", () => {
  const tree = {...recipe("oak", {}, ["sapling", 1]), outputs:["log", "leaves"]};
  const recipes = [tree, recipe("boards", {planks:4}, ["log", 1])];
  const chains = build(recipes);
  assert.ok(tree.outputs.includes("log"));
  assert.deepEqual(chains.plan(0, "log"), {steps:[], raw:[], links:[]});
  assert.deepEqual(chains.plan(1).raw, [{item:"log", amount:1n}]);
  assert.deepEqual([...chains.candidates()].map(root => root.index), [1]);
  assert.deepEqual(chains.longest.path, ["log", "planks"]);
});

test("joint products satisfy two demands with a single batch", () => {
  const chains = build([recipe("saw",{A:1, B:2},["wood",1]),recipe("pair",{C:1},["B",2],["A",1])]);
  assert.equal(chains.plan(1).steps.length,2);
  assert.equal(chains.plan(1).raw[0].amount,1n);
});

test("workstation recipes attach as supporting branches without becoming consumed inputs", () => {
  const api = vm.runInThisContext(["chains/chains.js", "chains/station-branches.js", "chains/chain-layout.js"].map(readScript).join("\n")
    + "\n({buildRecipeChains, stationRecipeBranches, graphPlanWithStationBranches, layoutChain});");
  const furnace = "cer-item:craftengine:iron_furnace";
  const target = "cer-item:example:steel";
  const recipes = [recipe("furnace", {[furnace]:1}, ["iron",8]),
    recipe("steel", {[target]:1}, ["ore",2])];
  recipes[0].station = "cer-station:minecraft:crafting_table";
  recipes[1].station = "cer-station:craftengine:iron_furnace";
  const items = [{id:"iron"}, {id:furnace}, {id:"cer-item:minecraft:crafting_table"}];
  const stations = [{id:recipes[1].station, icon:1}, {id:recipes[0].station, icon:2}];
  const chains = api.buildRecipeChains(recipes), plan = chains.plan(1);
  const branches = api.stationRecipeBranches(plan, chains, recipes, stations, items);
  assert.equal(branches.length, 2);
  assert.equal(branches[0].recipeIndex, 0);
  assert.equal(branches[0].plan.raw[0].item, "iron");
  assert.equal(branches[0].owners[0], plan.steps[0].id);
  assert.equal(plan.raw[0].item, "ore");
  const graphPlan = api.graphPlanWithStationBranches(plan, branches);
  assert.equal(graphPlan.rootStep, plan.steps.at(-1).id);
  assert.equal(graphPlan.steps.length, 2);
  assert.equal(graphPlan.raw.find(raw => raw.item === "iron").stationSupport, true);
  assert.equal(graphPlan.links.some(link => link.kind === "station"), true);
  const layout = api.layoutChain(graphPlan);
  assert.equal(layout.root.step.index, 1);
  assert.ok(layout.links.every(link => link.from.x < link.to.x));
});

test("unavailable workstation recipes still create a distinct dependency node", () => {
  const source = [readScript("chains/chains.js"), readScript("chains/chain-layout.js")].join("\n");
  const api = vm.runInThisContext("(() => {" + source
    + "\nreturn {buildRecipeChains, stationRecipeBranches, graphPlanWithStationBranches, layoutChain};})()");
  const kiln = "cer-item:example:kiln", target = "cer-item:example:brick";
  const recipes = [recipe("brick", {[target]:1}, ["clay",4])];
  recipes[0].station = "cer-station:example:kiln";
  const items = [{id:"clay"}, {id:kiln}];
  const stations = [{id:recipes[0].station, icon:1}];
  const chains = api.buildRecipeChains(recipes), plan = chains.plan(0);
  const branches = api.stationRecipeBranches(plan, chains, recipes, stations, items);
  assert.equal(branches[0].recipeIndex, undefined);
  assert.equal(branches[0].plan, null);
  const graph = api.layoutChain(api.graphPlanWithStationBranches(plan, branches));
  const node = [...graph.nodes.values()].find(candidate => candidate.station?.stationId === recipes[0].station);
  assert.ok(node);
  assert.equal(node.item, kiln);
  assert.ok(graph.links.some(link => link.kind === "station" && link.from === node && link.to === graph.root));
  assert.ok(graph.links.every(link => link.from.x < link.to.x));
});

test("工作站分支的每个步骤都有工作站，共享设备和循环引用仅展开一份制作消耗", () => {
  const source = ["chains/chains.js", "chains/station-branches.js", "chains/chain-layout.js"].map(readScript).join("\n");
  const api = vm.runInNewContext(source + "\n({buildRecipeChains, stationRecipeBranches, graphPlanWithStationBranches, layoutChain, remainingChainPlan});");
  const make = (item, station, ...inputs) => ({...recipe(item, {[item]:1}, ...inputs), station});
  const recipes = [make("target", "A", ["part",1]), make("part", "A", ["ore",1]),
    make("stationA", "B", ["tool",1]), make("tool", "C", ["stick",1]),
    make("stationB", "A", ["stone",2]), make("stationC", "D", ["leaf",1])];
  const items = ["stationA","stationB","stationC"].map(id => ({id}));
  const stations = ["A","B","C"].map((id, icon) => ({id, icon})); // D 模拟目录缺少定义，但配方保留了站 ID。
  const chains = api.buildRecipeChains(recipes), plan = chains.plan(0);
  const branches = api.stationRecipeBranches(plan, chains, recipes, stations, items);
  const expanded = api.graphPlanWithStationBranches(plan, branches);
  function verify(graph) {
    for (const n of graph.nodes.values()) {
      if (!n.step) continue;
      const incoming = graph.links.filter(e=>e.kind==="station" && e.to===n);
      assert.equal(incoming.length,1);
      assert.equal(incoming[0].from.station.stationId,recipes[n.step.index].station);
    }
    assert.ok(graph.links.every(e=>e.from.depth>e.to.depth));
  }
  const full = api.layoutChain(expanded);
  verify(full);
  assert.equal(expanded.stationNodes.length,5);
  assert.equal(expanded.steps.length,recipes.length);
  const alias = expanded.stationNodes.find(n=>n.reference);
  const original = expanded.stationNodes.find(n=>!n.reference && n.stationId===alias.stationId);
  assert.equal(alias.stationId,"A");
  assert.equal(alias.recipeIndex,original.recipeIndex);
  assert.equal(alias.producerStep,original.producerStep);
  assert.equal(full.nodes.get(alias.producerStep).step.index,alias.recipeIndex);
  assert.equal(full.nodes.get("stone").amount,2n);
  assert.equal(full.links.filter(e=>e.kind==="station" && e.from.id===original.id).length,2);
  const part=expanded.steps.find(s=>s.item==="part").id;
  const kept=api.layoutChain(api.remainingChainPlan(full,new Set([part]),recipes));
  verify(kept);
  assert.equal(kept.nodes.has("ore"),false);
  assert.equal(kept.nodes.get("stone").amount,2n);
  const restored=api.layoutChain(expanded);
  assert.equal(restored.nodes.get("ore").amount,1n);
  verify(restored);
});

test("自举工作站显示可查询的制作步骤及一条有限的工作站引用", () => {
  const source = ["chains/chains.js", "chains/station-branches.js", "chains/chain-layout.js"].map(readScript).join("\n");
  const api = vm.runInNewContext(source + "\n({buildRecipeChains, stationRecipeBranches, graphPlanWithStationBranches, layoutChain});");
  const recipes = [{...recipe("make_bench",{bench:1},["wood",4]),station:"workbench"}];
  const chains=api.buildRecipeChains(recipes), plan=chains.plan(0);
  const expanded=api.graphPlanWithStationBranches(plan,api.stationRecipeBranches(plan,chains,recipes,
    [{id:"workbench",icon:0}],[{id:"bench"}]));
  const layout=api.layoutChain(expanded);
  const references=expanded.stationNodes.filter(n=>n.reference);
  assert.equal(references.length,1);
  assert.equal(references[0].recipeIndex,0);
  assert.ok(layout.links.every(e=>e.from.x<e.to.x));
  assert.ok(layout.links.some(e=>e.from.id===references[0].id && e.to.id===references[0].producerStep));
});

test("workstation graph nodes use one batch for their supporting recipe preview", () => {
  const source = readScript("chains/chain-graph.js");
  const batches = vm.runInThisContext(source + "\nchainNodeBatches;");
  assert.equal(batches({station:{recipeIndex:12}}), 1n);
  assert.equal(batches({step:{batches:4n}}), 4n);
});

test("选中节点时同时区分直接原料、工作站、产物，切换选择会清除旧颜色", () => {
  const highlight = vm.runInNewContext(readScript("chains/chain-graph.js") + "\nhighlightGraphSelection");
  function node(properties) {
    return {...properties, card:{dataset:{}, setAttribute() {}}};
  }
  function edge(from, to, kind) {
    return {from, to, kind, line:{dataset:{}}};
  }
  const ore = node({}), smelt = node({step:{}}), forge = node({station:{}}),
    createForge = node({step:{stationRecipe:true}}), plate = node({step:{}});
  const graph = {nodes:[ore, smelt, forge, createForge, plate], links:[
    edge(ore, smelt, "ingredient"), edge(forge, smelt, "station"),
    edge(smelt, plate, "ingredient"), edge(createForge, forge, "station-output")]};
  for (const n of graph.nodes) n.edges = graph.links.filter(e => e.from === n || e.to === n);
  const colors = () => graph.nodes.map(n => n.card.dataset.relation);
  const lines = () => graph.links.map(e => e.line.dataset.relation);
  highlight(graph, smelt);
  assert.deepEqual(colors(), ["ingredient","product","station",undefined,"product"]);
  assert.deepEqual(lines(), ["ingredient","station","product",undefined]);
  highlight(graph, plate);
  assert.deepEqual(colors(), [undefined,"ingredient",undefined,undefined,"product"]);
  highlight(graph, forge);
  assert.deepEqual(colors(), [undefined,"product","station","product",undefined]);
  assert.deepEqual(lines(), [undefined,"product",undefined,"product"]);
  highlight(graph, createForge);
  assert.equal(forge.card.dataset.relation, "product");
});

test("packaging does not lengthen the chain and closed cycles identify external input", () => {
  const chains = build([recipe("mine",{ingot:1},["ore",1]),recipe("pack",{block:1},["ingot",9]),
    recipe("unpack",{ingot:9},["block",1]),recipe("U",{U:1},["V",1]),recipe("V",{V:1},["U",1])]);
  assert.deepEqual(chains.longest.path,["ore","ingot","block"]);
  assert.deepEqual(chains.plan(3).raw,[{item:"V",amount:1n,cycle:true}]);
});

test("deep linear chains and quantities have no browser stack or fixed precision limit", () => {
  const recipes = Array.from({length:12000},(_,i) =>
    recipe(String(i),{[String(i)]:1},[String(i-1),2]));
  const chains = build(recipes);
  assert.equal(chains.longest.depth,12000);
  assert.equal(chains.plan(11999).raw[0].amount,2n**12000n);
});

test("graph links carry branch quantities and identify the same upstream batch for joint products", () => {
  const recipes = [recipe("saw", {beam:2, chip:3}, ["wood",1]), recipe("frame", {frame:1}, ["beam",3]),
    recipe("board", {board:1}, ["chip",4]), recipe("crate", {crate:1}, ["frame",1], ["board",1])];
  const plan = build(recipes).plan(3);
  const layout = vm.runInThisContext(readScript("chains/chain-layout.js") + "\nlayoutChain;")(plan);
  const saw = plan.steps.find(s => s.index === 0);
  assert.equal(saw.batches, 2n);
  assert.equal(layout.nodes.size, 5);
  assert.equal(layout.root.step.index, 3);
  assert.deepEqual(plan.links.filter(link => link.from === saw.id).flatMap(link => link.amounts)
    .sort((a, b) => a.item.localeCompare(b.item)), [{item:"beam", amount:3n}, {item:"chip", amount:4n}]);
  assert.ok(layout.links.every(edge => edge.from.x < edge.to.x));
});

test("cutting a branch recomputes shared batches, joint products, and workstation ingredients", () => {
  const api = vm.runInThisContext("(() => {" + ["chains/chains.js", "chains/station-branches.js", "chains/chain-layout.js"].map(readScript).join("\n")
    + "\nreturn {buildRecipeChains, stationRecipeBranches, graphPlanWithStationBranches, layoutChain, remainingChainPlan};})()");
  const recipes = [recipe("saw", {board:3, chip:2}, ["wood",2]), recipe("large", {box:1}, ["board",7], ["handle",1]),
    recipe("small", {rod:1}, ["chip",3]), recipe("tool", {tool:1}, ["box",1], ["rod",1]),
    recipe("bench", {bench:1}, ["wood",1])];
  recipes[1].station = recipes[2].station = "workbench";
  const chains = api.buildRecipeChains(recipes), plan = chains.plan(3);
  const stations = api.stationRecipeBranches(plan, chains, recipes, [{id:"workbench", icon:0}], [{id:"bench"}]);
  const full = api.layoutChain(api.graphPlanWithStationBranches(plan, stations));
  const idOf = item => [...full.nodes.values()].find(n => n.item === item).id;
  const cuts = new Set([idOf("box")]);
  const left = api.layoutChain(api.remainingChainPlan(full,cuts,recipes));
  assert.equal(left.nodes.has("handle"), false);
  assert.equal(left.nodes.get("wood").amount, 5n); // 两批木料供应副产物，另一份木料制作共用工作台。
  assert.equal(left.nodes.get(idOf("board")).step.batches, 2n);
  assert.equal(left.nodes.get(idOf("board")).amount, 6n);
  assert.equal(left.links.filter(e => e.kind === "station").length, 1);
  cuts.add(idOf("rod"));
  const rootOnly = api.layoutChain(api.remainingChainPlan(full,cuts,recipes));
  assert.deepEqual([...rootOnly.nodes.keys()], [full.root.id]);
  assert.equal(rootOnly.links.length, 0);
  cuts.add(full.root.id);
  assert.equal(api.layoutChain(api.remainingChainPlan(full,cuts,recipes)).root, null);
  assert.equal(full.nodes.get("wood").amount, 7n);
});

test("exhibition ranks distinct primary products, with stable ties and short or empty catalogues", () => {
  const recipes = [recipe("ore", {bar:1}, ["ore",1]), recipe("first gear", {gear:1}, ["bar",1]),
    recipe("short", {tool:1}, ["ore",1]), recipe("tool", {tool:1}, ["gear",1]),
    recipe("another tool", {tool:1}, ["gear",1]), recipe("axle", {axle:1}, ["bar",1])];
  const leaders = build(recipes).longestChains;
  assert.deepEqual(leaders.map(r => [r.index,r.depth]), [[3,3],[1,2],[5,2]]);
  assert.deepEqual(leaders[0].path, ["ore","bar","gear","tool"]);
  assert.deepEqual(build(recipes.slice(0,1)).longestChains.map(r => r.item), ["bar"]);
  assert.deepEqual(build([]).longestChains, []);
});

test("exhibition measures paths through shared nodes and the distinct items used by the selected plan", () => {
  const metrics = vm.runInThisContext(readScript("chains/chain-layout.js") + "\nchainMetrics;");
  const chains = build([recipe("scale",{metal:2, chips:1, dust:1},["ore",3]),
    recipe("press",{part:1},["metal",2],["chips",1]),
    recipe("assemble",{frame:1},["part",2],["chips",1],["chips",1],["wire",1])]);
  // 同批产出的 metal 和 chips 沿同一条连线送往压机，dust 未参与制作。
  // ore 也会经由 chips 直接通往目标，wire 提供第三条路径。
  assert.deepEqual(metrics(chains.plan(2)),{branches:3n,itemKinds:6,itemQuantity:24n,steps:3});
  assert.deepEqual(metrics(build([recipe("spring",{water:1})]).plan(0)),{branches:1n,itemKinds:1,itemQuantity:1n,steps:1});
  assert.deepEqual(metrics(chains.plan(-1)),{branches:0n,itemKinds:0,itemQuantity:0n,steps:0});
});

test("exhibition reports the full item catalogue separately from ingredients and products", () => {
  const context = vm.createContext({db: {
    recipes: [{station:"station-a", inputs:[{choices:["ingredient-a", "ingredient-b"]}], outputs:["product-a"]}],
    stations: [{id:"station-a"}, {id:"station-b"}],
    items: [{id:"ingredient-a"}, {id:"ingredient-b"}, {id:"product-a"}, {id:"unused-item"}]
  }});
  const source = readScript("exhibition/exhibition.js").split("window.addEventListener")[0];
  const totals = vm.runInContext(source + "\nexhibitionRankings().totals;", context);
  assert.deepEqual(Array.from(totals), [1, 2, 4, 2, 1]);
});

test("boards choose the highest-scoring displayed recipe for each product and each criterion", async () => {
  const source = ["chains/chain-layout.js", "exhibition/chain-boards.js"].map(readScript).join("\n");
  const rank = vm.runInThisContext("(() => {" + source + "\nreturn rankRecipeChains;})()");
  const recipes = [
    recipe("bar", {bar:1}, ["ore",1]), recipe("pin", {pin:1}, ["bar",1]),
    recipe("tool assembled", {tool:1}, ["pin",1]),
    recipe("tool mixed", {tool:1}, ["a",1], ["b",1], ["c",1], ["d",1], ["e",1]),
    recipe("tie B", {other:1}, ["a",1], ["b",1], ["c",1], ["d",1], ["e",1]),
    recipe("tie C", {third:1}, ["a",1], ["b",1], ["c",1], ["d",1], ["e",1]),
    recipe("loop", {bad:1}, ["bad",1], ["a",1], ["b",1], ["c",1], ["d",1], ["e",1], ["f",1])
  ];
  const boards = await rank(build(recipes));
  assert.deepEqual(boards.steps.slice(0,3).map(r => r.index), [2,1,4]);
  assert.deepEqual(boards.itemKinds.slice(0,3).map(r => r.index), [3,4,5]);
  assert.deepEqual(boards.branches.slice(0,3).map(r => r.index), [3,4,5]);
  assert.equal(boards.steps[0].steps, 3);
  assert.equal(boards.itemKinds[0].itemKinds, 6);
  assert.equal(boards.branches[0].branches, 5n);
  assert.deepEqual((await rank(build([]))).branches, []);
});

test("source boards rank all final products with cross-source inputs and alternate recipes", async () => {
  const source = ["chains/chain-layout.js", "exhibition/chain-boards.js"].map(readScript).join("\n");
  const rank = vm.runInThisContext("(() => {" + source + "\nreturn rankRecipeChains;})()");
  const block = "cer-item:minecraft/minecraft:block", part = "cer-item:craftengine/workshop:part";
  const chip = "cer-item:slimefun/slimefun:chip", gem = "cer-item:customloot/pack:gem";
  const recipes = [
    recipe("custom source cooks vanilla block", {[block]:1}, ["ore",1]),
    recipe("makes two products", {[part]:1,[chip]:2}, [block,1]),
    recipe("alternative chip", {[chip]:1}, ["sand",1], ["wood",1], ["oil",1]),
    recipe("gem", {[gem]:1}, [chip,1])
  ];
  const chains = build(recipes), boards = await rank(chains);
  assert.deepEqual([...boards.byProvider.keys()].sort(), ["craftengine","customloot","minecraft","slimefun"]);
  const sf = boards.byProvider.get("slimefun");
  assert.deepEqual(sf.steps.map(r => [r.index,r.item,r.steps]), [[1,chip,2]]);
  assert.deepEqual(sf.branches.map(r => [r.index,r.branches]), [[2,3n]]);
  assert.equal(chains.plan(1,chip).steps.at(-1).item, chip);
  assert.equal(chains.plan(1,chip).steps.at(-1).amount, 2n);
  assert.equal(chains.plan(1).steps.at(-1).item, part);
  assert.equal(boards.byProvider.get("customloot").steps[0].steps, 3);
  assert.equal((await rank(build([]))).byProvider.size, 0);
});

test("item quantity ranks actual units across batches, including the target yield, with exact large totals", async () => {
  const source = ["chains/chain-layout.js", "exhibition/chain-boards.js"].map(readScript).join("\n");
  const rank = vm.runInThisContext("(() => {" + source + "\nreturn rankRecipeChains;})()");
  const target = "cer-item:slimefun/test:target", bulk = "cer-item:slimefun/test:bulk";
  const recipes = [recipe("many kinds", {[target]:1}, ["a",1], ["b",1], ["c",1]),
    recipe("bulk material", {[bulk]:2}, ["ore",1_000_000_000]),
    recipe("many units", {[target]:4}, [bulk,19_999_999])];
  const boards = await rank(build(recipes));
  const results = [[2,10_000_000_019_999_999n + 4n], [1,1_000_000_002n]];
  assert.deepEqual(boards.itemQuantity.map(row => [row.index, row.itemQuantity]), results);
  assert.deepEqual(boards.byProvider.get("slimefun").itemQuantity, boards.itemQuantity);
  assert.equal(boards.itemKinds[0].index, 0);
});

function siteContext(recipes, location, extra = {}, itemAliases = {}) {
  const documentNodes = new Map();
  const document = {
    currentScript: {src:"https://example.org/js/shared/site-state.js"},
    getElementById(id) {
      if (!documentNodes.has(id)) documentNodes.set(id, {});
      return documentNodes.get(id);
    }
  };
  const ids = new Set(recipes.flatMap(r => [...r.outputs, ...r.inputs.flatMap(i => i.choices)]));
  const context = vm.createContext({window:{CER:{recipes, itemAliases, items:[...ids].map(id => ({id})), stations:[]}},
    document, location, URL, URLSearchParams, ...extra});
  vm.runInContext(readScript("shared/site-state.js"), context);
  return context;
}

test("shared graph restores the selected node when a cycle uses its own secondary output", () => {
  const potato = "cer-item:craftengine/farmersdelight:wild_potatoes";
  const recipes = [recipe("harvest/野菜 & seeds", {seeds:1, [potato]:2}, [potato,1])];
  const location = new URL("https://example.org/recipes/index.html?catalog=1#browse");
  const {graphLink, sharedGraphNode} = vm.runInContext(
    readScript("chains/graph-share.js") + "\n({graphLink, sharedGraphNode})",
    siteContext(recipes, location));
  const layout = vm.runInNewContext(readScript("chains/chain-layout.js") + "\nlayoutChain");
  const graph = layout(build(recipes).plan(0, potato));
  const ingredient = graph.nodes.get(potato);
  for (const selected of [graph.root, ingredient]) {
    const url = graphLink(graph, selected);
    assert.equal(url.pathname + url.search, "/recipes/index.html?catalog=1");
    assert.ok(url.hash.startsWith("#graph?"));
    const params = new URLSearchParams(url.hash.slice("#graph?".length));
    assert.equal(params.get("recipe"), recipes[0].address);
    assert.equal(params.get("output"), potato);
    assert.equal(sharedGraphNode(graph, params), selected);
  }
});

test("graph links use qualified recipes and resolve full provider aliases for outputs and selected steps", () => {
  const item = "cer-item:pylon/pylon:dough";
  const alias = "cer-item:farmersdelight/minecraft:clay_ball/fe3994a6-c8a9-3c15-a26f-2646f6bb0f50";
  const recipes = [recipe("workshop:clay", {[item]:1}, ["ore",1])];
  const location = new URL("https://example.org/#browse");
  const calls = [];
  const context = siteContext(recipes, location, {
    history:{replaceState(...args) { calls.push(["history", ...args]); }},
    selectChainRecipe(...args) { calls.push(["select", ...args]); },
    displayedGraph:{openShared(params) { calls.push(["graph", params.get("recipe")]); }}}, {[alias]:item});
  const api = vm.runInContext(readScript("chains/graph-share.js") + "\n({graphLink, openSharedGraph, sharedGraphNode})", context);
  const graph = {root:{step:{index:0},item}, nodes:new Map()};
  const link = api.graphLink(graph, graph.root);
  const params = new URLSearchParams(link.hash.slice("#graph?".length));
  assert.equal(params.get("recipe"), recipes[0].address);
  assert.equal(params.get("output"), item);

  const selected = {step:{index:0}, item};
  graph.nodes.set("step-0", selected);
  const selectedUrl = api.graphLink(graph, selected);
  const selectedParams = new URLSearchParams(selectedUrl.hash.slice("#graph?".length));
  assert.equal(selectedParams.get("step"), recipes[0].address);
  assert.equal(api.sharedGraphNode(graph, selectedParams), selected);

  for (const output of [item, alias]) {
    const params = new URLSearchParams({recipe:recipes[0].address, output, node:output, step:recipes[0].address});
    location.hash = "#graph?" + params;
    calls.length = 0;
    assert.equal(api.openSharedGraph(), true);
    assert.deepEqual(calls[0], ["select", 0, true, item]);
    assert.equal(api.sharedGraphNode(graph, params), selected);
  }
  for (const unsupported of [{recipe:recipes[0].id, output:item},
    {recipe:recipes[0].address, output:alias.replace("cer-item:", "cer:")}]) {
    location.hash = "#graph?" + new URLSearchParams(unsupported);
    assert.equal(api.openSharedGraph(), false);
  }
  location.hash = selectedUrl.hash;
  assert.equal(api.openSharedGraph(), true);
});

test("a shared graph link for a display-only tree opens its recipe page", () => {
  const tree = {...recipe("tree/oak", {}, ["sapling", 1]), outputs:["log","leaves"]};
  const location = new URL("https://example.org");
  location.hash = "#graph?" + new URLSearchParams({recipe:tree.address, output:"leaves"});
  const calls = [];
  const context = siteContext([tree], location, {
    history:{replaceState(_, __, hash) { location.hash = hash; }},
    leaveChainFullscreen() {},
    selectChainRecipe(...args) { calls.push(args); }
  });
  const open = vm.runInContext(readScript("chains/graph-share.js") + "\nopenSharedGraph", context);
  assert.equal(open(), true);
  assert.equal(location.hash, "#browse");
  assert.deepEqual(calls, [[0, false]]);
});

test("browser search resolves provider item aliases and indexes current item, recipe and station addresses", () => {
  const id = "cer-item:pylon/pylon:monster_jerky";
  const alias = "cer-item:farmersdelight/minecraft:rotten_flesh/73ade645-b6d7-35eb-9c60-51f71e24c299";
  const recipes = [Object.assign(recipe("smith:diamond", {[id]:1}), {address:"cer-recipe:smith/smith:diamond",
    station:"cer-station:craftengine/minecraft:smithing", uses:[], pages:[]})];
  const context = siteContext(recipes, new URL("https://example.org/#browse"), {
    itemName:() => "", itemSummary:() => "", language() {}, initializeSettings() {}, setInterval() {}
  }, {[alias]:id});
  vm.runInContext(readScript("browser/browser.js") + "\nlabels = {titles:[]}; showList = () => {}; detail = () => {};", context);
  for (const address of [id, alias, alias.toUpperCase(), recipes[0].id, recipes[0].address, "minecraft:smithing", recipes[0].station]) {
    context.document.getElementById("search").value = address;
    assert.equal(vm.runInContext("refresh(false); filtered.join(',')", context), "0", address);
  }
  context.document.getElementById("search").value = alias.replace("cer-item:", "cer:");
  assert.equal(vm.runInContext("refresh(false); filtered.join(',')", context), "");
});

test("browser search consumes the generated result and item indexes", () => {
  const output = "cer-item:test:gear";
  const recipes = [Object.assign(recipe("hidden-name", {[output]:1}), {
    address:"cer-recipe:test/hidden-name", station:"cer-station:test:machine", uses:[], pages:[]
  })];
  const context = siteContext(recipes, new URL("https://example.org/#browse"), {
    itemName:() => "", itemSummary:() => "", language() {}, initializeSettings() {}, setInterval() {}
  });
  context.window.CER.search = [[[0], [0]]];
  vm.runInContext(readScript("browser/browser.js") + "\nlabels = {titles:[]}; showList = () => {}; detail = () => {};", context);
  context.document.getElementById("search").value = "hidden-name";
  assert.equal(vm.runInContext("refresh(false); filtered.join(',')", context), "0");
});

test("overall percentiles weight the five metrics equally and score each real alternative separately", () => {
  const score = vm.runInNewContext(readScript("exhibition/chain-boards.js") + "\nscoreOverall;");
  const base = 2n ** 60n;
  function entry(item, steps, level, grounded = true) {
    return {item, steps, itemKinds:level, itemQuantity:base + BigInt(level),
      branches:base + BigInt(level), depth:level, grounded};
  }
  const alternatives = [entry("A",3,1), entry("A",1,3), entry("A",100,100,false)];
  const middle = entry("B",2,2), raw = entry("C",1,1);
  score([...alternatives, middle, raw, {...middle}]);
  // Three products set the reference even when a recipe is duplicated.
  // The two valid A plans lead in different metrics, but neither scores 100.
  assert.equal(alternatives[0].overall, 700 / 15);
  assert.equal(alternatives[1].overall, 1300 / 15);
  assert.equal(middle.overall, 1000 / 15);
  assert.equal(middle.weakestRank, 2);
});


test("every leaderboard retains the ten highest distinct products, also within a source", async () => {
  const source = ["chains/chain-layout.js", "exhibition/chain-boards.js"].map(readScript).join("\n");
  const rank = vm.runInThisContext("(() => {" + source + "\nreturn rankRecipeChains;})()");
  const recipes = Array.from({length:14}, (_, i) => recipe("recipe" + i,
    {["cer-item:test/item" + i]:1}, ["stone", i + 1]));
  recipes.push(recipe("alternate", {"cer-item:test/item1":1}, ["stone", 25]));
  const boards = await rank(build(recipes));
  for (const key of ["overall", "steps", "itemKinds", "itemQuantity", "branches"]) {
    assert.equal(boards[key].length, 10);
    assert.equal(new Set(boards[key].map(e => e.item)).size, 10);
    assert.deepEqual(boards[key], boards.byProvider.get("test")[key]);
  }
  assert.deepEqual(boards.itemQuantity.map(e => e.index), [14,13,12,11,10,9,8,7,6,5]);
});
