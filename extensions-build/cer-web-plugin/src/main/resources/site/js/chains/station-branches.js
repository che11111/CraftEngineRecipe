"use strict";

// 同一份目录中的工作站制作方案可以跨物品复用。只为当前合成链实际遇到的工作站求解。
const stationCatalogs = new WeakMap();
function stationCatalog(chains, recipes, stations, items) {
  if (stationCatalogs.has(chains)) return stationCatalogs.get(chains);
  const definitions = new Map(stations.map(station => [station.id, station]));
  const producers = new Map(), plans = new Map();
  recipes.forEach((recipe, index) => {
    for (const item of Object.keys(recipe.yields)) {
      if (!producers.has(item)) producers.set(item, []);
      producers.get(item).push(index);
    }
  });
  function lookup(id) {
    const icon = definitions.get(id)?.icon;
    const item = items[icon]?.id;
    if (item && !plans.has(item)) {
      let best = null;
      for (const index of producers.get(item) ?? []) {
        const candidate = chains.plan(index, item);
        if (!candidate.steps.length || candidate.raw.some(raw => raw.item === item)) continue;
        if (!best || candidate.steps.length > best.steps.length) best = candidate;
      }
      plans.set(item, best);
    }
    const plan = plans.get(item) ?? null;
    return {stationId:id, icon, item:item ?? id, plan, recipeIndex:plan?.steps.at(-1).index};
  }
  stationCatalogs.set(chains, lookup);
  return lookup;
}

function stationRecipeBranches(plan, chains, recipes, stations, items) {
  const lookup = stationCatalog(chains, recipes, stations, items);
  const byStation = new Map(), branches = [];
  function collect(steps, ownerBranch) {
    for (const step of steps) {
      const id = recipes[step.index].station;
      if (!id) continue;
      let branch = byStation.get(id);
      if (!branch) {
        const info = lookup(id);
        const nodeId = "station:" + branches.length;
        const stepIds = new Map(info.plan?.steps.map(used => [used.id, nodeId + ":step:" + used.id]));
        branch = {...info, nodeId, stepIds, owners:[], requirements:new Map()};
        byStation.set(id, branch);
        branches.push(branch);
      }
      if (ownerBranch) {
        if (!ownerBranch.requirements.has(id)) ownerBranch.requirements.set(id, []);
        ownerBranch.requirements.get(id).push(ownerBranch.stepIds.get(step.id));
      } else branch.owners.push(step.id);
    }
  }
  collect(plan.steps, null);
  // 新发现的工作站追加在队尾，每种工作站的制作步骤只展开一次。
  for (const branch of branches) if (branch.plan) collect(branch.plan.steps, branch);
  return branches;
}

function graphPlanWithStationBranches(plan, branches) {
  if (!branches.length) return plan;
  const result = {...plan, rootStep:plan.steps.at(-1)?.id, steps:[...plan.steps],
    raw:plan.raw.map(raw => ({...raw})), links:[...plan.links], stationNodes:[]};
  const rawByItem = new Map(result.raw.map(raw => [raw.item, raw]));
  const byStation = new Map(branches.map(branch => [branch.stationId, branch]));
  const stationsByNode = new Map();
  function stationNode(branch, reference = false) {
    const id = reference ? branch.nodeId + ":reference" : branch.nodeId;
    if (!stationsByNode.has(id)) {
      const producerStep = branch.stepIds.get(branch.plan?.steps.at(-1).id);
      const node = {id, item:branch.item, icon:branch.icon, stationId:branch.stationId,
        recipeIndex:branch.recipeIndex, producerStep, reference};
      stationsByNode.set(id, node);
      result.stationNodes.push(node);
    }
    return id;
  }
  function connect(branch, owners, reference = false) {
    const from = stationNode(branch, reference);
    for (const to of owners) result.links.push({from, to, amounts:[], kind:"station"});
  }
  for (const branch of branches) {
    const id = stationNode(branch);
    connect(branch, branch.owners);
    if (!branch.plan) continue;
    const ids = branch.stepIds;
    for (const step of branch.plan.steps) result.steps.push({...step, id:ids.get(step.id), stationRecipe:true});
    for (const raw of branch.plan.raw) {
      const existing = rawByItem.get(raw.item);
      if (existing) {
        existing.amount += raw.amount;
        existing.cycle ||= raw.cycle;
        existing.stationSupport = true;
      } else {
        const copy = {...raw, stationSupport:true};
        rawByItem.set(copy.item, copy);
        result.raw.push(copy);
      }
    }
    for (const link of branch.plan.links) result.links.push({...link, from:ids.get(link.from) ?? link.from,
      to:ids.get(link.to)});
    result.links.push({from:ids.get(branch.plan.steps.at(-1).id), to:id, amounts:[], kind:"station-output"});
  }

  // 工作站有时会用到自己，或有两个工作站互为前置。只把指向当前祖先的边接到终端引用，
  // 保留每步真正使用的工作站及其配方卡片，其余分支仍共用同一套工作站和材料。
  const visited = new Set(), active = new Set();
  function enter(branch) {
    visited.add(branch);
    active.add(branch);
    return {branch, edges:branch.requirements.entries()};
  }
  for (const branch of branches) {
    if (visited.has(branch)) continue;
    const stack = [enter(branch)];
    while (stack.length) {
      const frame = stack[stack.length - 1], next = frame.edges.next();
      if (next.done) {
        active.delete(frame.branch);
        stack.pop();
        continue;
      }
      const [id, owners] = next.value, required = byStation.get(id);
      connect(required, owners, active.has(required));
      if (!visited.has(required)) stack.push(enter(required));
    }
  }
  return result;
}
