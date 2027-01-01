"use strict";

let offlineIconsLoading;
function offlineGraphIcons() {
  if (!offlineIconsLoading) {
    offlineIconsLoading = new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = siteResource("data/graph-icons.js");
      script.onload = () => { script.remove(); resolve(window.CER_GRAPH_ICONS); };
      script.onerror = () => { script.remove(); offlineIconsLoading = null; reject(Error("graph-icons.js")); };
      document.head.append(script);
    });
  }
  return offlineIconsLoading;
}

async function graphIconData(path) {
  if (location.protocol === "file:") {
    const bytes = (await offlineGraphIcons())[path];
    if (!bytes) throw Error(path);
    return "data:image/png;base64," + bytes;
  }
  const response = await fetch(path);
  if (!response.ok) throw Error(path + " (" + response.status + ")");
  const blob = await response.blob();
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(blob);
  });
}

function graphImageBounds(graph) {
  let left = Infinity, top = Infinity, right = -Infinity, bottom = -Infinity;
  function include(x, y, w, h) {
    left = Math.min(left, x); top = Math.min(top, y);
    right = Math.max(right, x + w); bottom = Math.max(bottom, y + h);
  }
  for (const n of graph.nodes.values()) include(n.x, n.y, graph.width, graph.height);
  for (const edge of graph.links) {
    const b = edge.line.getBBox();
    include(b.x, b.y, b.width, b.height);
  }
  return {x: Math.floor(left) - 20, y: Math.floor(top) - 54,
    width: Math.ceil(right - left) + 42, height: Math.ceil(bottom - top) + 76};
}

async function graphImageSvg(graph, bounds, scale) {
  const ns = "http://www.w3.org/2000/svg";
  function element(tag, attributes, parent) {
    const child = document.createElementNS(ns, tag);
    for (const [key, value] of Object.entries(attributes)) child.setAttribute(key, value);
    if (parent) parent.append(child);
    return child;
  }
  const {x, y, width, height} = bounds;
  const svg = element("svg", {viewBox:[x,y,width,height].join(" "), width:width*scale, height:height*scale,
    "font-family":"system-ui, sans-serif"});
  const style = getComputedStyle(graph.root.card);
  const ink = style.color;
  const muted = getComputedStyle(graph.root.card.querySelector("small")).color;
  const bg = getComputedStyle(graph.root.card.closest(".graph-viewport")).backgroundColor;
  element("rect", {x,y,width,height,fill:bg}, svg);
  const caption = ui.graph.heading + " · " + graph.root.card.getAttribute("aria-label");
  const measure = document.createElement("canvas").getContext("2d");
  function label(parent, value, x, y, size, weight, color, available) {
    const t = element("text", {x,y,fill:color,"font-size":size,"font-weight":weight},parent);
    t.textContent = value;
    measure.font = weight + " " + size + "px system-ui, sans-serif";
    if (measure.measureText(value).width > available) {
      t.setAttribute("textLength",available);
      t.setAttribute("lengthAdjust","spacingAndGlyphs");
    }
  }
  label(svg,caption,x+20,y+28,18,600,ink,width-40);
  for (const {line:edge} of graph.links) {
    const paint = getComputedStyle(edge);
    element("path", {d:edge.getAttribute("d"), stroke:paint.stroke, opacity:paint.opacity,
      "stroke-width":paint.strokeWidth, "stroke-dasharray":paint.strokeDasharray, fill:"none"}, svg);
  }
  // 先记录选中状态和坐标，再异步读取贴图，避免用户在下载期间切换节点导致颜色错位。
  const images = new Map();
  for (const n of graph.nodes.values()) {
    const group = element("g",{transform:"translate("+n.x+" "+n.y+")"},svg);
    const cardStyle = getComputedStyle(n.card);
    const radius = Math.min(graph.height / 2, parseFloat(cardStyle.borderTopLeftRadius));
    if (n.card.getAttribute("aria-pressed") === "true") {
      element("rect", {x:-3,y:-3,width:graph.width+6,height:graph.height+6,
        rx:radius+3, fill:"none", stroke:cardStyle.borderColor, "stroke-width":2}, group);
    }
    const border = element("rect",{width:graph.width,height:graph.height,
      rx:radius, fill:cardStyle.backgroundColor, stroke:cardStyle.borderColor,
      "stroke-width":cardStyle.borderTopWidth},group);
    if (cardStyle.borderStyle === "dashed" || cardStyle.borderStyle === "dotted") {
      border.setAttribute("stroke-dasharray", cardStyle.borderStyle === "dotted" ? "2 3" : "5 3");
    }
    const path = db.items[n.icon]?.image;
    if (path) {
      const img = element("image",{x:8,y:(graph.height-34)/2,width:34,height:34,"image-rendering":"pixelated"},group);
      if (!images.has(path)) images.set(path, []);
      images.get(path).push(img);
    }
    const available = graph.width - 57;
    label(group,n.card.getAttribute("aria-label"),49,25,14,600,ink,available);
    label(group,n.card.querySelector("small").textContent,49,43,11,400,muted,available);
  }
  await Promise.all(Array.from(images, async ([path, elements]) => {
    const icon = await graphIconData(path);
    for (const img of elements) img.setAttributeNS("http://www.w3.org/1999/xlink","xlink:href",icon);
  }));
  return new Blob([new XMLSerializer().serializeToString(svg)],{type:"image/svg+xml;charset=utf-8"});
}

async function rasterizeGraph(svg, width, height) {
  const url = URL.createObjectURL(svg);
  try {
    const img = new Image();
    img.src = url;
    await img.decode();
    const canvas = document.createElement("canvas");
    canvas.width = width; canvas.height = height;
    canvas.getContext("2d").drawImage(img,0,0,width,height);
    return await new Promise(resolve => canvas.toBlob(resolve,"image/png"));
  } finally { URL.revokeObjectURL(url); }
}

async function downloadChainImage(graph, button) {
  if (button.disabled) return;
  button.disabled = true;
  button.setAttribute("aria-busy","true");
  try {
    const filename = graph.root.card.getAttribute("aria-label").replace(/[^\p{L}\p{N}._ -]/gu,"_").trim() || ui.graph.heading;
    const bounds = graphImageBounds(graph);
    // 保留小字号文字和所有分支。遇到特别大的布局时，使用矢量图避开 GPU 尺寸限制，
    // 独立的查看器也可以自由缩放。
    const scale = Math.min(3, Math.floor(8192 / Math.max(bounds.width,bounds.height)),
      Math.floor(Math.sqrt(24000000 / (bounds.width * bounds.height))));
    const svg = await graphImageSvg(graph,bounds,Math.max(1,scale));
    let blob = svg;
    if (scale >= 2) {
      try { blob = await rasterizeGraph(svg,bounds.width*scale,bounds.height*scale) || svg; } catch { /* SVG 已包含所需的全部资源。 */ }
    }
    downloadImageBlob(blob, filename.slice(0,90) + "-CER." + (blob === svg ? "svg" : "png"));
  } catch (error) {
    console.error("CER graph image export",error);
    alert(ui.graph.downloadFailed + "\n" + error.message);
  } finally {
    button.disabled = false;
    button.removeAttribute("aria-busy");
  }
}
