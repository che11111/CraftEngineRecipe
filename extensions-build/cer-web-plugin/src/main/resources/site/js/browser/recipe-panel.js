"use strict";

// 主配方视图和合成步骤展开图共用导出的配方布局。
function recipePanel(index, pageIndex, info, changePage, close, primary = false) {
  const r = db.recipes[index];
  const gui = el("div",undefined,"gui");
  // 已发布站点的样式表可位于单独的资源目录，贴图路径始终相对于 index.html。
  const texture = file => 'url(' + JSON.stringify(new URL(file, document.baseURI).href) + ')';
  gui.style.setProperty("--panel-height",r.gui.height);
  gui.style.setProperty("--panel-image",texture(r.gui.file));
  if (r.gui.foldedFile) {
    gui.style.setProperty("--folded-height",r.gui.foldedHeight);
    gui.style.setProperty("--folded-image",texture(r.gui.foldedFile));
  }
  // 百分比以可见面板高度为基准，在不支持容器单位的 WebKit 上也同样适用。
  const panelY = pixels => "calc(" + (pixels * 100) + "% / var(--visible-height))";
  const title = el("span",labels.titles[index],"gui-title");
  title.style.left = (r.gui.textX/176*100)+"%"; title.style.top = panelY(6);
  gui.append(title);
  function slotItem(slot) {
    if (primary && lookup?.mode === "uses") {
      const match = slot.items.find(i => db.items[i].id === lookup.id);
      if (match !== undefined) return match;
    }
    return slot.items[cycle%slot.items.length];
  }
  // 部分浏览器把 click 作为 MouseEvent 发送，需从 pointerdown 区分鼠标和触屏。
  let pointerType;
  gui.onpointerdown = event => { pointerType = event.pointerType; };
  for (const slot of r.pages[pageIndex]) {
    if (!slot.items.length) continue;
    const node = el("button",undefined,"slot");
    node.style.left = (slot.x/176*100)+"%"; node.style.top = panelY(slot.y);
    node.style.width = (slot.size/176*100)+"%"; node.style.height = panelY(slot.size);
    const buttonText = {previous: ui.navigation.previous, next: ui.navigation.next, back: ui.navigation.back};
    node.dataset.role = slot.role;
    const infoButton = db.items[slot.items[0]].id === "cer-item:cer/info";
    if (infoButton) buttonText.info = ui.browser.recipeInfo;
    const name = buttonText[slot.role] ?? (slot.role === "station" ? stationName(r.station) : undefined);
    const lore = infoButton ? labels.notes[index] : undefined;
    const content = () => description(slotItem(slot), name, lore);
    bindTooltip(node, content);
    let displayedItem;
    const renderIcon = () => {
      const i = slotItem(slot);
      if (i === displayedItem) return;
      displayedItem = i;
      node.dataset.item = db.items[i].id;
      node.setAttribute("aria-label", name || itemName(i));
      node.replaceChildren(image(i));
      if (slot.amount>1) node.append(el("span",String(slot.amount),"amount"));
      if (tipOwner === node) { tip.replaceChildren(content()); positionTip(); }
    };
    renderIcon();
    if (slot.items.length > 1) {
      node.classList.add("cycling-slot");
      node.redraw = renderIcon;
    }
    node.onclick = event => {
      if (slot.role === "back") close();
      else if (slot.role === "previous") changePage(-1);
      else if (slot.role === "next") changePage(1);
      else {
        const i = slotItem(slot), id = slot.target || db.items[i].id;
        const mouse = (event.pointerType || (event.detail && pointerType)) === "mouse";
        const queryRecipe = mouse && slot.recipe;
        if (queryRecipe && follow(id, "outputs", "click")) return;
        const actions = el("div", undefined, "item-actions");
        for (const [enabled,mode,caption] of [[slot.recipe && !queryRecipe,"outputs",ui.browser.showRecipes],[slot.usage,"uses",ui.browser.showUses]]) {
          if (enabled && db.recipes.some(recipe => recipe[mode].includes(id))) {
            const link = el("button",caption);
            link.dataset.sound = "query";
            link.onclick = () => follow(id,mode,"click");
            actions.append(link);
          }
        }
        if (db.items[i].details && slot.role !== "info") {
          const details = el("button",ui.itemData.heading);
          details.setAttribute("aria-haspopup","dialog");
          details.onclick = () => showItemData(i);
          actions.append(details);
        }
        if (!mouse) gameSounds.play("click");
        hideTip();
        const card = el("div", undefined, "item-description");
        card.append(content());
        info.replaceChildren(card);
        if (actions.childElementCount) info.append(actions);
        if (slot.role === "info" && !lore && labels.notes[index].length)
          info.append(el("p", labels.notes[index].join("\n")));
      }
    };
    node.oncontextmenu = e => {
      e.preventDefault();
      if (slot.usage) follow(slot.target || db.items[slotItem(slot)].id,"uses","click");
    };
    gui.append(node);
  }
  return gui;
}
