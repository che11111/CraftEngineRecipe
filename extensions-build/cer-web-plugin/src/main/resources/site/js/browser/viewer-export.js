"use strict";

// 按原版面板的 176 像素宽度输出整数倍 PNG，与浏览器缩放和设备像素比无关。
const recipePngWidth = 176, recipePngScale = 12;

function captureRecipeForPng() {
  const recipe = db.recipes[active], panel = byId("viewer").querySelector(".gui");
  if (!recipe || !panel) throw Error("No active recipe");
  const bounds = panel.getBoundingClientRect();
  if (!bounds.width) throw Error("Recipe panel is hidden");
  const unit = recipePngWidth / bounds.width;
  const folded = document.documentElement.dataset.foldInventory === "true" && recipe.gui.foldedFile;
  const panelStyle = getComputedStyle(panel);

  function box(element) {
    const rect = element.getBoundingClientRect();
    return {x:(rect.left - bounds.left) * unit, y:(rect.top - bounds.top) * unit,
      width:rect.width * unit, height:rect.height * unit};
  }
  function label(element) {
    const style = getComputedStyle(element);
    return {...box(element), value:element.textContent, color:style.color,
      font:style.fontWeight + " " + (parseFloat(style.fontSize) * unit) + "px " + style.fontFamily};
  }

  // 在任何异步加载之前保存用户实际看到的这一帧，包含用途查询固定的材料和正在轮换的材料。
  const slots = Array.from(panel.querySelectorAll(".slot"), node => {
    const img = node.querySelector("img"), placeholder = node.querySelector(".placeholder"), amount = node.querySelector(".amount");
    const itemIndex = img ? Number(img.dataset.iconIndex) : null;
    const rect = box(node);
    return {x:Math.round(rect.x), y:Math.round(rect.y), width:Math.round(rect.width), height:Math.round(rect.height),
      path:db.items[itemIndex]?.image, marker:placeholder?.textContent ?? (Array.from(itemName(itemIndex))[0] || "?"),
      amount:amount && label(amount)};
  });
  const output = (outputName(active) || recipe.id).replace(/[<>:"/\\|?*\u0000-\u001f]/g,"_")
    .trim().slice(0,90).replace(/[. ]+$/,"") || "CER";
  return {background:folded ? recipe.gui.foldedFile : recipe.gui.file,
    height:folded ? recipe.gui.foldedHeight : recipe.gui.height, title:label(panel.querySelector(".gui-title")), slots,
    placeholderColor:panelStyle.getPropertyValue("--muted").trim(), placeholderFill:panelStyle.getPropertyValue("--field").trim(),
    placeholderFont:"400 " + (14 * unit) + "px " + panelStyle.getPropertyValue("--mono"),
    filename:output + (recipe.pages.length > 1 ? "-" + (page + 1) : "") + ".png"};
}

async function loadRecipePngTexture(path) {
  const img = new Image();
  // file:// 的相邻 PNG 会污染画布，改用随离线站点导出的同一张贴图。
  img.src = location.protocol === "file:" ? await graphIconData(path) : new URL(path, document.baseURI).href;
  await img.decode();
  return img;
}

function drawRecipePngText(ctx, label, amount = false) {
  if (!label.value) return;
  ctx.save();
  ctx.font = label.font;
  ctx.textBaseline = "alphabetic";
  ctx.textAlign = amount ? "right" : "left";
  const metrics = ctx.measureText(label.value);
  const ascent = metrics.fontBoundingBoxAscent ?? metrics.actualBoundingBoxAscent;
  const descent = metrics.fontBoundingBoxDescent ?? metrics.actualBoundingBoxDescent;
  const x = amount ? label.x + label.width : label.x;
  const baseline = label.y + (label.height - ascent - descent) / 2 + ascent;
  if (amount) {
    ctx.fillStyle = "#3f3f3f";
    ctx.fillText(label.value, x + 1, baseline + 1);
  } else {
    ctx.beginPath(); ctx.rect(label.x, label.y, label.width, label.height); ctx.clip();
  }
  ctx.fillStyle = label.color; ctx.fillText(label.value, x, baseline);
  ctx.restore();
}

async function currentRecipePng() {
  const view = captureRecipeForPng();
  const paths = new Set([view.background, ...view.slots.map(slot => slot.path).filter(Boolean)]);
  const images = new Map();
  await Promise.all(Array.from(paths, async path => {
    try { images.set(path, await loadRecipePngTexture(path)); }
    catch (error) { if (path === view.background) throw error; }
  }));
  // 主字体按 unicode-range 分段加载，要等待本次标题与数量真正使用的字形。
  if (document.fonts) {
    const labels = [view.title, ...view.slots.map(slot => slot.amount).filter(Boolean)];
    await Promise.all(labels.map(label => document.fonts.load(label.font, label.value)));
  }

  const canvas = document.createElement("canvas");
  canvas.width = recipePngWidth * recipePngScale; canvas.height = view.height * recipePngScale;
  const ctx = canvas.getContext("2d");
  ctx.scale(recipePngScale, recipePngScale); ctx.imageSmoothingEnabled = false;
  ctx.drawImage(images.get(view.background), 0, 0, recipePngWidth, view.height);
  drawRecipePngText(ctx, view.title);
  for (const slot of view.slots) {
    const icon = images.get(slot.path);
    if (icon) {
      const fit = Math.min(slot.width / icon.naturalWidth, slot.height / icon.naturalHeight);
      const w = icon.naturalWidth * fit, h = icon.naturalHeight * fit;
      ctx.drawImage(icon, slot.x + (slot.width - w)/2, slot.y + (slot.height - h)/2, w, h);
    } else {
      ctx.fillStyle = view.placeholderFill; ctx.fillRect(slot.x, slot.y, slot.width, slot.height);
      ctx.fillStyle = view.placeholderColor; ctx.font = view.placeholderFont; ctx.textAlign = "center";
      ctx.textBaseline = "middle"; ctx.fillText(slot.marker, slot.x + slot.width/2, slot.y + slot.height/2);
    }
    if (slot.amount) drawRecipePngText(ctx, slot.amount, true);
  }
  const blob = await new Promise((resolve,reject) => canvas.toBlob(result =>
    result ? resolve(result) : reject(Error("PNG encoding failed")), "image/png"));
  return {blob, filename:view.filename};
}
