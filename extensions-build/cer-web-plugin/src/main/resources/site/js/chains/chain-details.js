"use strict";

function stepImage(index, focusable = false) {
  const icon = image(index, focusable);
  if (icon.tagName === "IMG") icon.loading = "lazy";
  return icon;
}

function chainItem(item, amount, index = itemIds.get(item), focusable = true) {
  const label = el("span", undefined, "chain-item");
  label.title = item;
  if (index !== undefined) label.append(stepImage(index, focusable));
  label.append(el("span", itemName(index) || item));
  if (amount !== undefined) label.append(el("b", "×" + amount));
  return label;
}

function stepPreview(index, onToggle) {
  const recipe = db.recipes[index];
  const preview = el("details", undefined, "step-preview");
  const summary = el("summary");
  const station = stationIndex.get(recipe.station);
  if (station) summary.append(stepImage(station.icon));
  summary.append(el("span", ui.browser.preview));
  const body = el("div", undefined, "preview-body");
  preview.append(summary, body);
  preview.ontoggle = () => {
    if (preview.open) renderRecipePreview(body,index,() => { preview.open = false; });
    else body.replaceChildren();
    onToggle();
  };
  return preview;
}

function craftStepRow(step, onToggle) {
  const recipe = db.recipes[step.index];
  const row = el("li"), head = el("div", undefined, "step-head"), product = el("button");
  product.append(chainItem(step.item, step.amount, variantInRecipe(recipe, "result", step.item), false));
  product.onclick = () => goToRecipe(step.index, false);
  head.append(product, el("small", stationName(recipe.station) + " · " + batchCount(step.batches)));
  const inputs = el("div", undefined, "step-inputs");
  for (const input of step.inputs) {
    inputs.append(chainItem(input.item, input.amount, variantInRecipe(recipe, "ingredient", input.item)));
  }
  row.append(head, inputs, stepPreview(step.index, onToggle));
  return row;
}

function renderChainDetails(content, plan, stationBranches) {
  const words = ui.chain;
  const details = el("div", undefined, "chain-plan-details"), materials = el("div", undefined, "materials");
  const orderHeading = el("div", undefined, "chain-order-heading"), expand = el("button", words.expandAll);
  expand.type = "button";
  expand.id = "expand-previews";
  expand.setAttribute("aria-controls", "chain-content");
  expand.setAttribute("aria-expanded", "false");
  orderHeading.append(el("h3", words.craftOrder), expand);
  details.append(el("h3", words.materials), materials, orderHeading);
  content.append(details);

  let observer, ready = false, frame;
  function updateExpandButton() {
    const expanded = !!details.querySelector(".step-preview") && !details.querySelector(".step-preview:not([open])");
    expand.textContent = expanded ? words.collapseAll : words.expandAll;
    expand.setAttribute("aria-expanded", String(expanded));
  }
  function onToggle() {
    if (!frame) frame = requestAnimationFrame(() => { frame = 0; updateExpandButton(); });
  }
  function populate() {
    if (ready || !details.isConnected) return;
    ready = true;
    observer?.disconnect();
    if (!plan.raw.length) materials.append(el("span", words.noInputs));
    for (const raw of plan.raw) {
      const row = chainItem(raw.item, raw.amount);
      if (raw.cycle) row.append(el("small", words.externalInput));
      materials.append(row);
    }
    const list = el("ol", undefined, "craft-steps");
    for (const step of plan.steps) list.append(craftStepRow(step, onToggle));
    details.append(list);
    if (!stationBranches.length) return;
    const support = el("div", undefined, "station-recipes");
    for (const branch of stationBranches) {
      const entry = el("section", undefined, "station-recipe"), heading = el("div", undefined, "station-recipe-heading");
      heading.append(stepImage(branch.icon), el("strong", stationName(branch.stationId)),
        el("span", itemName(branch.icon) || branch.item));
      entry.append(heading);
      if (branch.plan) {
        const steps = el("ol", undefined, "station-recipe-steps");
        for (const step of branch.plan.steps) steps.append(craftStepRow(step, onToggle));
        entry.append(steps);
      } else entry.append(el("small", words.stationNotFound));
      support.append(entry);
    }
    details.append(el("h3", words.workstations), support);
  }
  expand.onclick = () => {
    populate();
    const open = !!details.querySelector(".step-preview:not([open])");
    for (const preview of details.querySelectorAll(".step-preview")) preview.open = open;
    updateExpandButton();
  };
  if (typeof IntersectionObserver === "function") {
    observer = new IntersectionObserver(entries => {
      if (entries.some(entry => entry.isIntersecting)) populate();
    }, {rootMargin:"160px 0px"});
    observer.observe(details);
  } else populate();
  return () => {
    observer?.disconnect();
    cancelAnimationFrame(frame);
  };
}
