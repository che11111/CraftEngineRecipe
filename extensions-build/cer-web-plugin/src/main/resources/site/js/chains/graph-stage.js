"use strict";

// Keep the complete graph in memory. Mount cards and curves in a buffered area around the camera.
function graphStage(stage, svg, createCard) {
  let graph, ordered, virtual, coverage, viewport, overview;
  function reset(next) {
    if (graph) {
      for (const node of ordered) node.card = null;
      for (const edge of graph.links) edge.line = null;
    }
    graph = next;
    ordered = [...graph.nodes.values()];
    virtual = ordered.length > 100;
    coverage = viewport = null;
    overview = false;
    stage.replaceChildren(svg);
    svg.replaceChildren();
    for (const [i, node] of ordered.entries()) {
      node.tabOrder = i;
      node.edges = [];
    }
    for (const edge of graph.links) {
      edge.from.edges.push(edge);
      edge.to.edges.push(edge);
      updateCurve(edge);
    }
    if (!virtual) render(null, false);
  }
  function updateCurve(edge) {
    const x1 = edge.from.x + graph.width, x2 = edge.to.x;
    const y1 = edge.from.y + graph.height / 2, y2 = edge.to.y + graph.height / 2;
    const bend = Math.max(22, Math.abs(x2 - x1) / 2);
    const c1 = x1 + bend, c2 = x2 - bend;
    edge.path = "M"+x1+","+y1+" C"+c1+","+y1+" "+c2+","+y2+" "+x2+","+y2;
    // A cubic stays inside its control-point bounds, even after dragging its endpoints past each other.
    edge.left = Math.min(x1, c2, x2);
    edge.right = Math.max(x1, c1, x2);
    edge.top = Math.min(y1,y2);
    edge.bottom = Math.max(y1,y2);
    edge.line?.setAttribute("d", edge.path);
  }
  function position(node) {
    node.card.style.transform = "translate(" + node.x + "px," + node.y + "px)";
  }
  function move(node) {
    if (node.card) position(node);
    for (const edge of node.edges) updateCurve(edge);
    coverage = null;
  }
  function render(area, compact) {
    for (const edge of graph.links) {
      if (area && (edge.left > area.right || edge.right < area.left || edge.top > area.bottom || edge.bottom < area.top)) {
        if (edge.line) { edge.line.remove(); edge.line = null; }
      } else if (!edge.line) {
        const line = document.createElementNS(svg.namespaceURI, "path");
        line.classList.toggle("station-link", edge.kind === "station");
        line.setAttribute("d", edge.path);
        if (edge.relation) line.dataset.relation = edge.relation;
        edge.line = line;
        svg.append(line);
      }
    }
    for (const node of ordered) {
      if (area && node.card !== document.activeElement && (node.x > area.right || node.x + graph.width < area.left
          || node.y > area.bottom || node.y + graph.height < area.top)) {
        if (node.card) { node.card.remove(); node.card = null; }
      } else if (!node.card) {
        // At overview scale labels are only a few pixels high. Keep the hit target and accessible name.
        const card = createCard(node, compact);
        card.setAttribute("aria-pressed", String(graph.selected === node));
        if (node.relation) card.dataset.relation = node.relation;
        if (virtual) card.tabIndex = -1;
        node.card = card;
        position(node);
        stage.append(card);
      } else if (compact !== overview) {
        node.card.toggleAttribute("data-overview", compact);
        if (compact) node.card.textContent = node.card.getAttribute("aria-label");
        else node.card.replaceChildren(...createCard(node, false).childNodes);
      }
    }
    overview = compact;
  }
  function update(x, y, scale, width, height) {
    if (!virtual || !width || !height) return;
    viewport = {x, y, scale, width, height};
    const left = -x / scale, top = -y / scale, right = (width-x)/scale, bottom = (height-y)/scale;
    const compact = graph.height * scale < 10;
    if (coverage && overview === compact && left >= coverage.left && right <= coverage.right
        && top >= coverage.top && bottom <= coverage.bottom
        && right-left >= (coverage.right-coverage.left)/3 && bottom-top >= (coverage.bottom-coverage.top)/3) return;
    const padX = width / scale / 4, padY = height / scale / 4;
    coverage = {left:left-padX, right:right+padX, top:top-padY, bottom:bottom+padY};
    render(coverage, compact);
  }
  // The exporter snapshots bounds, styles and labels synchronously before reading icons asynchronously.
  function withAll(snapshot) {
    if (!virtual) return snapshot();
    render(null, false);
    try { return snapshot(); }
    finally {
      coverage = null;
      if (viewport) update(viewport.x, viewport.y, viewport.scale, viewport.width, viewport.height);
    }
  }
  function tab(event, focus) {
    if (!virtual || event.key !== "Tab" || event.defaultPrevented || event.ctrlKey || event.altKey || event.metaKey) return;
    const node = event.target.graphNode;
    const next = ordered[(node?.tabOrder ?? -1) + (event.shiftKey ? -1 : 1)];
    if (!next) return;
    event.preventDefault();
    focus(next);
    next.card.focus({preventScroll:true});
  }
  return {reset, move, update, withAll, tab};
}
