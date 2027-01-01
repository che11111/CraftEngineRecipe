"use strict";

const graphToolPaths = {
  zoomOut: "M4 12h16",
  zoomIn: "M4 12h16 M12 4v16",
  fit: "M8 3H3v5 M16 3h5v5 M21 16v5h-5 M8 21H3v-5 M8 8h8v8H8z",
  focusTarget: "M12 5a7 7 0 1 1 0 14 7 7 0 1 1 0-14z M12 2v5 M12 17v5 M2 12h5 M17 12h5",
  legend: "M12 2a10 10 0 1 1 0 20 10 10 0 1 1 0-20z M12 11v6 M12 7v.3",
  cut: "M6 3a3 3 0 1 1 0 6 3 3 0 1 1 0-6z M6 15a3 3 0 1 1 0 6 3 3 0 1 1 0-6z M8 8l12 12 M8 16L20 4",
  restore: "M3 4v6h6 M3.5 10a8.5 8.5 0 1 1 1.5 8",
  download: "M12 3v12 M7 10l5 5 5-5 M4 16v4h16v-4",
  copyLink: "M10 14a4 4 0 0 0 5.7 0l3.5-3.5a4 4 0 0 0-5.7-5.7l-2 2 M14 10a4 4 0 0 0-5.7 0l-3.5 3.5a4 4 0 0 0 5.7 5.7l2-2",
  linkCopied: "M4 12l5 5L20 6",
  fullscreen: "M8 3H3v5 M16 3h5v5 M21 16v5h-5 M8 21H3v-5",
  exitFullscreen: "M3 8h5V3 M21 8h-5V3 M21 16h-5v5 M3 16h5v5"
};

function setGraphTool(button, tool, label) {
  button.querySelector("path").setAttribute("d", graphToolPaths[tool]);
  button.setAttribute("aria-label", label);
  button.title = label;
}

function graphToolButton(tool, label, action) {
  const button = el("button");
  button.type = "button";
  const ns = "http://www.w3.org/2000/svg", icon = document.createElementNS(ns, "svg");
  icon.setAttribute("viewBox", "0 0 24 24");
  icon.setAttribute("aria-hidden", "true");
  icon.append(document.createElementNS(ns, "path"));
  button.append(icon);
  setGraphTool(button, tool, label);
  if (action) button.onclick = action;
  return button;
}

function fillGraphLegend(legend, words, productName) {
  for (const [kind, label] of [
    ["ingredient", words.legend.ingredient],
    ["station", words.legend.station],
    ["product", words.legend.product],
    ["station-recipe", words.legend.stationRecipe],
    ["flow", words.legend.flow],
    ["dependency", words.legend.dependency]
  ]) {
    const entry = el("span", undefined, "graph-legend-item");
    const marker = el("i", undefined, "graph-legend-marker");
    marker.dataset.kind = kind;
    marker.setAttribute("aria-hidden", "true");
    entry.append(marker, el("span", label));
    legend.append(entry);
  }
  const colors = el("div", undefined, "graph-legend-colors");
  colors.append(el("span", words.legend.selection));
  for (const [role, label] of [["ingredient", words.ingredient], ["station", words.station],
      ["product", productName]]) {
    const entry = el("span", undefined, "graph-legend-item");
    const swatch = el("i", undefined, "graph-legend-swatch");
    swatch.dataset.relation = role;
    swatch.setAttribute("aria-hidden", "true");
    entry.append(swatch, el("span", label));
    colors.append(entry);
  }
  legend.append(colors);
}

function addGraphLegend(bar, plot, words, productName) {
  const legend = el("div", undefined, "graph-legend");
  legend.id = "graph-legend";
  legend.hidden = true;
  legend.tabIndex = 0;
  legend.setAttribute("role", "group");
  legend.setAttribute("aria-label", words.legend.title);
  const button = graphToolButton("legend", words.legend.title, () => {
    if (!legend.childElementCount) fillGraphLegend(legend, words, productName);
    legend.hidden = !legend.hidden;
    button.setAttribute("aria-expanded", String(!legend.hidden));
  });
  button.setAttribute("aria-controls", legend.id);
  button.setAttribute("aria-expanded", "false");
  function closeOnEscape(event) {
    if (event.key !== "Escape" || legend.hidden) return;
    event.preventDefault();
    event.stopPropagation();
    legend.hidden = true;
    button.setAttribute("aria-expanded", "false");
    button.focus({preventScroll:true});
  }
  button.addEventListener("keydown", closeOnEscape);
  legend.addEventListener("keydown", closeOnEscape);
  bar.append(button);
  plot.prepend(legend);
}
