"use strict";

// 步骤按制作顺序传入。沿连线逆向遍历，使每个产物的制作步骤位于所有使用步骤的左边，
// 共用的子配方也按此排列。
function layoutChain(plan) {
  const width = 172, height = 56, pitchX = 220, pitchY = 76;
  const nodes = new Map();
  function add(id, item, amount, step, cycle) {
    nodes.set(id, {id, item, amount, step, cycle, depth:0, inputs:[], consumers:[]});
  }
  for (const raw of plan.raw) add(raw.item, raw.item, raw.amount, null, raw.cycle);
  for (const step of plan.steps) add(step.id, step.item, step.amount, step, false);
  for (const station of plan.stationNodes ?? []) {
    nodes.set(station.id, {id:station.id, item:station.item, amount:1n, step:null, cycle:false,
      station, depth:0, inputs:[], consumers:[]});
  }
  const links = plan.links.map(link => {
    const from = nodes.get(link.from), to = nodes.get(link.to);
    if (!from || !to) return null;
    from.consumers.push(to);
    to.inputs.push(from);
    return {from, to, amounts:link.amounts, kind:link.kind ?? "ingredient"};
  }).filter(Boolean);
  const root = nodes.get(plan.rootStep ?? plan.steps[plan.steps.length - 1]?.id);
  if (!root) return {nodes, links, root:null, width, height};
  // 多个工作站分支可能共用同一供应节点。所有使用步骤确定深度后，再向上游传播一次。
  const pending = new Map([...nodes.values()].map(node => [node, node.consumers.length]));
  const queue = [root];
  for (let index = 0; index < queue.length; index++) {
    const node = queue[index];
    for (const input of node.inputs) {
      input.depth = Math.max(input.depth, node.depth + 1);
      const remaining = pending.get(input) - 1;
      pending.set(input, remaining);
      if (remaining === 0) queue.push(input);
    }
  }
  const levels = [];
  for (const node of nodes.values()) (levels[node.depth] ??= []).push(node);
  let rows = 0;
  for (const level of levels) rows = Math.max(rows, level.length);
  levels.forEach((level, depth) => {
    // 同一分支的输入节点尽量靠近，位置相同时保留原有输入顺序。
    for (const n of level) {
      n.center = n.consumers.reduce((sum, c) => sum + c.y, 0) / (n.consumers.length || 1);
    }
    level.sort((a, b) => a.center - b.center);
    level.forEach((n, i) => {
      n.x = (levels.length - depth - 1) * pitchX;
      n.y = ((rows - level.length) / 2 + i) * pitchY;
    });
  });
  return {nodes, links, root, width, height};
}

// 从最终目标向原料传播剩余需求。共用的产物先汇总各条保留分支的需求，再计算整批用量。
function remainingChainPlan(original, cuts, recipes) {
  const {root} = original;
  const result = {rootStep:root.id, steps:[], raw:[], stationNodes:[], links:[]};
  if (cuts.has(root.id)) return result;
  const incoming = new Map();
  for (const edge of original.links) {
    if (!incoming.has(edge.to)) incoming.set(edge.to, []);
    incoming.get(edge.to).push(edge);
  }
  const demand = new Map([[root, new Map([[root.item, 1n]])]]);
  for (const node of [...original.nodes.values()].sort((a,b) => a.depth - b.depth)) {
    const needed = demand.get(node);
    if (!needed) continue;
    let batches = 1n;
    if (node.step) {
      const yields = recipes[node.step.index].yields;
      for (const [item, amount] of needed) {
        const perBatch = BigInt(yields[item]);
        const count = (amount + perBatch - 1n) / perBatch;
        if (count > batches) batches = count;
      }
      result.steps.push({...node.step, batches, amount:batches * BigInt(yields[node.item])});
    } else if (node.station) {
      result.stationNodes.push(node.station);
    } else {
      result.raw.push({item:node.item, amount:needed.get(node.item), cycle:node.cycle});
    }
    for (const edge of incoming.get(node) ?? []) {
      const source = edge.from;
      if (cuts.has(source.id)) continue;
      if (!demand.has(source)) demand.set(source, new Map());
      const upstream = demand.get(source);
      const amounts = edge.amounts.map(entry => {
        const amount = entry.amount / node.step.batches * batches;
        upstream.set(entry.item, (upstream.get(entry.item) ?? 0n) + amount);
        return {item:entry.item, amount};
      });
      // 工作站由一批制作步骤提供，可供全部使用它的步骤共用。
      if (edge.kind === "station-output") upstream.set(source.item, 1n);
      result.links.push({from:source.id, to:node.id, kind:edge.kind, amounts});
    }
  }
  return result;
}

// 沿画布绘制的产物与使用步骤之间的连线统计路径。
// 一个子配方被多处使用时，每处都计入经过它的路径数。
function chainMetrics(plan) {
  const inputsByStep = new Map();
  for (const link of plan.links) {
    if (!inputsByStep.has(link.to)) inputsByStep.set(link.to, []);
    inputsByStep.get(link.to).push(link.from);
  }
  const paths = new Map(plan.raw.map(raw => [raw.item, 1n]));
  const items = new Set(paths.keys());
  // 中间产物按下游实际使用量计一次，最后加上目标配方一批的产出。
  let itemQuantity = plan.steps.at(-1)?.amount ?? 0n;
  let branches = 0n;
  for (const step of plan.steps) {
    items.add(step.item);
    for (const input of step.inputs) {
      items.add(input.item);
      itemQuantity += input.amount;
    }
    const inputs = inputsByStep.get(step.id);
    branches = inputs ? inputs.reduce((sum, source) => sum + paths.get(source), 0n) : 1n;
    paths.set(step.id, branches);
  }
  return {branches, itemKinds:items.size, itemQuantity, steps:plan.steps.length};
}
