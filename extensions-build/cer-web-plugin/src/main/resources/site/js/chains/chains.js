"use strict";

function buildRecipeChains(recipes) {
  const items = new Map();
  function itemNode(id) {
    if (!items.has(id)) items.set(id, {id, sources: [], needs: new Set(), consumers: new Set(), rank: Infinity});
    return items.get(id);
  }

  recipes.forEach((recipe, index) => {
    const products = Object.keys(recipe.yields);
    if (!products.length) return;
    const inputs = recipe.inputs.map(slot => ({
      choices: slot.choices.map(itemNode),
      amount: BigInt(slot.amount)
    }));
    for (const id of products) {
      const product = itemNode(id);
      product.sources.push({index, inputs, primary:id === products[0]});
      for (const slot of inputs) {
        for (const ingredient of slot.choices) {
          product.needs.add(ingredient);
          ingredient.consumers.add(product);
        }
      }
    }
  });

  // 使用 Kosaraju 算法找出物品可相互转换的分组，打包与拆包也归入其中。
  // 采用迭代遍历，移动端浏览器也能处理自定义资源包中的长合成链。
  function postorder(start, seen, adjacent, finish) {
    if (seen.has(start)) return;
    const stack = [{node: start, edges: adjacent(start).values()}];
    seen.add(start);
    while (stack.length) {
      const frame = stack[stack.length - 1];
      const next = frame.edges.next();
      if (next.done) {
        stack.pop();
        finish(frame.node);
      } else if (!seen.has(next.value)) {
        seen.add(next.value);
        stack.push({node: next.value, edges: adjacent(next.value).values()});
      }
    }
  }

  const finished = [], groups = [], seen = new Set();
  for (const node of items.values()) postorder(node, seen, n => n.needs, n => finished.push(n));
  seen.clear();
  for (const node of finished.reverse()) {
    if (seen.has(node)) continue;
    const group = [];
    groups.push(group);
    postorder(node, seen, n => n.consumers, member => {
      member.group = group;
      group.push(member);
    });
  }

  // 在转换环内，只采用更接近该组外部起点的原料。
  // 完全闭合的转换组需要外部提供起始物品。
  function rankGroup(group) {
    if (group.length === 1 && !group[0].needs.has(group[0])) return;
    const waiting = new Map();
    let frontier = new Set();
    for (const item of group) {
      for (const source of item.sources) {
        const recipe = {item, remaining: 0};
        for (const slot of source.inputs) {
          if (slot.choices.some(choice => choice.group !== group)) continue;
          recipe.remaining++;
          // 每个槽位遇到第一个可用的候选物品时即可解锁。
          const gate = {recipe, ready: false};
          for (const choice of slot.choices) {
            if (!waiting.has(choice)) waiting.set(choice, []);
            waiting.get(choice).push(gate);
          }
        }
        if (recipe.remaining === 0) frontier.add(item);
      }
    }
    for (let rank = 1; frontier.size; rank++) {
      const next = new Set();
      for (const item of frontier) item.rank = rank;
      for (const item of frontier) {
        for (const gate of waiting.get(item) ?? []) {
          if (gate.ready) continue;
          gate.ready = true;
          if (--gate.recipe.remaining === 0 && gate.recipe.item.rank === Infinity) {
            next.add(gate.recipe.item);
          }
        }
      }
      frontier = next;
    }
    group.sort((a, b) => a.rank - b.rank);
  }

  // 优先选择无需外部物品打破循环的路径。在可行方案中，
  // 选择单条原料分支连续制作步骤最多的路径。
  function better(grounded, depth, best) {
    if (!best) return true;
    if (grounded !== best.grounded) return grounded;
    return depth > best.depth;
  }
  const roots = new Array(recipes.length), otherOutputs = new Map();
  for (const group of groups.reverse()) {
    rankGroup(group);
    for (const product of group) {
      for (const source of product.sources) {
        const edges = [];
        let grounded = true, depth = 1, branch = null;
        for (const slot of source.inputs) {
          let selected;
          for (const item of slot.choices) {
            const cut = item.group === group && !(item.rank < product.rank);
            const upstream = cut ? null : item.best;
            const feasible = !cut && (upstream?.grounded ?? true);
            const length = upstream?.depth ?? 0;
            if (better(feasible, length, selected)) {
              selected = {item: item.id, upstream, cut, grounded: feasible, depth: length, amount: slot.amount};
            }
          }
          if (!selected) continue;
          edges.push(selected);
          grounded &&= selected.grounded;
          if (!branch || selected.depth + 1 > depth) {
            branch = selected;
            depth = selected.depth + 1;
          }
        }
        const option = {index: source.index, item: product.id, edges, branch, depth, grounded};
        if (better(grounded, depth, product.best)) product.best = option;
        if (source.primary) {
          roots[source.index] = option;
        } else {
          if (!otherOutputs.has(source.index)) otherOutputs.set(source.index, new Map());
          otherOutputs.get(source.index).set(product.id, option);
        }
      }
    }
  }

  function plan(index, item) {
    const primary = roots[index];
    const root = item === undefined || item === primary?.item ? primary : otherOutputs.get(index)?.get(item);
    if (!root) return {steps: [], raw: [], links: []};
    // 合并相同生产批次的需求量，包括同一配方的多个产物。
    // 等所有下游步骤都给出用量后，才将所需批次数向上取整。
    const tasks = new Map(), byOption = new Map();
    function taskFor(option) {
      if (byOption.has(option)) return byOption.get(option);
      const key = JSON.stringify([option.index, option.edges.map(edge => [edge.item, edge.cut])]);
      if (!tasks.has(key)) tasks.set(key, {id: tasks.size, option, demand: new Map()});
      const task = tasks.get(key);
      byOption.set(option, task);
      return task;
    }
    const ordered = [];
    const first = taskFor(root);
    postorder(first, new Set(), task => task.option.edges.filter(e => e.upstream).map(e => taskFor(e.upstream)),
      task => ordered.push(task));
    first.demand.set(root.item, 1n);
    const steps = [], links = [], raw = new Map();
    for (const task of ordered.reverse()) {
      const option = task.option;
      const yields = recipes[option.index].yields;
      let batches = 0n;
      for (const [id, amount] of task.demand) {
        const produced = BigInt(yields[id]);
        const needed = (amount + produced - 1n) / produced;
        if (needed > batches) batches = needed;
      }
      const inputs = new Map();
      const incoming = new Map();
      for (const edge of option.edges) {
        const from = edge.upstream ? taskFor(edge.upstream).id : edge.item;
        const amount = batches * edge.amount;
        let byItem = incoming.get(from);
        if (!byItem) incoming.set(from, byItem = new Map());
        byItem.set(edge.item, (byItem.get(edge.item) ?? 0n) + amount);
        inputs.set(edge.item, (inputs.get(edge.item) ?? 0n) + amount);
        if (edge.upstream) {
          const demand = taskFor(edge.upstream).demand;
          demand.set(edge.item, (demand.get(edge.item) ?? 0n) + amount);
        } else {
          const material = raw.get(edge.item) ?? {item: edge.item, amount: 0n};
          material.amount += amount;
          if (edge.cut) material.cycle = true;
          raw.set(edge.item, material);
        }
      }
      for (const [from, amounts] of incoming) {
        links.push({from, to: task.id, amounts: [...amounts].map(([item, amount]) => ({item, amount}))});
      }
      steps.push({id: task.id, index: option.index, item: option.item, batches,
        amount: BigInt(yields[option.item]) * batches,
        inputs: Array.from(inputs, ([item, amount]) => ({item, amount}))});
    }
    return {steps: steps.reverse(), raw: [...raw.values()], links};
  }

  // 同一目标可能有多个配方。为每种主产物选择有起点且最深的合成链，
  // 深度相同时沿用浏览器中的目录顺序。
  const byTarget = new Map();
  for (const root of roots) {
    if (root && better(root.grounded, root.depth, byTarget.get(root.item))) byTarget.set(root.item, root);
  }
  const leaders = Array.from(byTarget.values())
    .sort((a, b) => Number(b.grounded) - Number(a.grounded) || b.depth - a.depth || a.index - b.index)
    .slice(0, 3);
  const longestChains = leaders.map(root => {
    const path = [root.item];
    let run = root;
    while (run?.branch) {
      path.push(run.branch.item);
      run = run.branch.upstream;
    }
    return {index: root.index, item: root.item, depth: root.depth, path: path.reverse()};
  });
  function* candidates() {
    for (const primary of roots) {
      if (!primary) continue;
      for (const item of Object.keys(recipes[primary.index].yields)) {
        const root = item === primary.item ? primary : otherOutputs.get(primary.index).get(item);
        yield {index:root.index, item, depth:root.depth, grounded:root.grounded};
      }
    }
  }
  return {longest: longestChains[0] ?? null, longestChains, candidates, plan};
}
