"use strict";

// 平移整张图、拖动单个卡片，并以指针或双指中心为缩放中心。
function graphViewport(view, stage, getGraph, redraw, onMove, updateStage) {
  let x = 0, y = 0, scale = 1;
  const pointers = new Map();
  let drag, pinch;
  const point = e => {
    const rect = view.getBoundingClientRect();
    return {x:e.clientX - rect.left, y:e.clientY - rect.top};
  };
  const mid = (a, b) => ({x:(a.x + b.x) / 2, y:(a.y + b.y) / 2});
  const distance = (a, b) => Math.hypot(a.x - b.x, a.y - b.y);
  let frame = 0, movedNode;
  function draw() {
    if (frame) cancelAnimationFrame(frame);
    frame = 0;
    if (movedNode) { redraw(movedNode); movedNode = null; }
    onMove();
    const width = view.clientWidth, height = view.clientHeight;
    stage.style.transform = "translate(" + x + "px," + y + "px) scale(" + scale + ")";
    updateStage(x, y, scale, width, height);
  }
  function scheduleDraw() {
    if (!frame) frame = requestAnimationFrame(draw);
  }
  function fitScale(graph) {
    let left = Infinity, top = Infinity, right = -Infinity, bottom = -Infinity;
    for (const n of graph.nodes.values()) {
      left = Math.min(left, n.x); top = Math.min(top, n.y);
      right = Math.max(right, n.x + graph.width); bottom = Math.max(bottom, n.y + graph.height);
    }
    const ratio = Math.min((view.clientWidth - 24) / (right - left), (view.clientHeight - 24) / (bottom - top), 1.1);
    return {left, top, right, bottom, ratio};
  }
  let minimum = 0.05;
  function fit(initial = false) {
    const graph = getGraph();
    if (!graph.root || view.clientWidth <= 24 || view.clientHeight <= 24) return;
    const b = fitScale(graph);
    minimum = Math.min(0.2, b.ratio);
    scale = initial ? Math.max(0.82, b.ratio) : b.ratio;
    if (initial && scale > b.ratio) {
      x = view.clientWidth - 18 - (graph.root.x + graph.width) * scale;
      y = view.clientHeight / 2 - (graph.root.y + graph.height / 2) * scale;
    } else {
      x = (view.clientWidth - (b.right + b.left) * scale) / 2;
      y = (view.clientHeight - (b.top + b.bottom) * scale) / 2;
    }
    draw();
  }
  function zoom(factor, target = {x:view.clientWidth/2, y:view.clientHeight/2}) {
    const next = Math.max(minimum, Math.min(3, scale * factor));
    x = target.x - (target.x - x) * next / scale;
    y = target.y - (target.y - y) * next / scale;
    scale = next;
    scheduleDraw();
  }
  view.addEventListener("wheel", e => {
    e.preventDefault();
    zoom(Math.exp(-Math.max(-240, Math.min(240, e.deltaY * (e.deltaMode === 1 ? 16 : 1))) * 0.003), point(e));
  }, {passive:false});
  view.onpointerdown = e => {
    if (e.button !== 0 || pointers.size >= 2) return;
    view.suppressClick = false;
    const p = point(e);
    pointers.set(e.pointerId, p);
    if (pointers.size === 2) {
      const [a, b] = [...pointers.values()];
      pinch = {mid:mid(a,b), distance:distance(a,b)};
      drag = null;
      for (const id of pointers.keys()) view.setPointerCapture(id);
      view.suppressClick = true;
    } else {
      drag = {start:p, last:p, node:e.target.closest(".graph-node")?.graphNode, moved:false};
    }
  };
  view.onpointermove = e => {
    if (!pointers.has(e.pointerId)) return;
    const p = point(e);
    pointers.set(e.pointerId, p);
    if (pinch && pointers.size === 2) {
      const [a,b] = [...pointers.values()], center = mid(a,b), dist = distance(a,b);
      zoom(dist / Math.max(1, pinch.distance), pinch.mid);
      x += center.x - pinch.mid.x; y += center.y - pinch.mid.y;
      pinch = {mid:center, distance:dist};
    } else if (drag) {
      if (!drag.moved && distance(p, drag.start) < 5) return;
      view.setPointerCapture(e.pointerId);
      drag.moved = view.suppressClick = true;
      const dx = p.x - drag.last.x, dy = p.y - drag.last.y;
      if (drag.node) {
        drag.node.x += dx / scale; drag.node.y += dy / scale;
        movedNode = drag.node;
      } else { x += dx; y += dy; }
      drag.last = p;
    }
    scheduleDraw();
  };
  function end(e) {
    pointers.delete(e.pointerId);
    drag = pinch = null;
    if (pointers.size) {
      const last = pointers.values().next().value;
      drag = {start:last, last, moved:true};
    }
  }
  view.onpointerup = end;
  view.onpointercancel = end;
  view.onpointerleave = e => { if (!view.hasPointerCapture(e.pointerId)) end(e); };
  view.addEventListener("click", e => {
    if (!view.suppressClick || e.detail === 0) return;
    e.preventDefault(); e.stopPropagation();
  }, true);
  view.onkeydown = e => {
    if (e.key === "+" || e.key === "=") zoom(1.25);
    else if (e.key === "-") zoom(0.8);
    else if (e.key === "0") fit();
    else if (e.key.startsWith("Arrow")) {
      const delta = {ArrowLeft:[60,0], ArrowRight:[-60,0], ArrowUp:[0,60], ArrowDown:[0,-60]}[e.key];
      x += delta[0]; y += delta[1]; draw();
    } else return;
    e.preventDefault();
  };
  view.addEventListener("focusin", e => {
    const n = e.target.graphNode;
    if (!n || !e.target.matches(":focus-visible")) return;
    const graph = getGraph();
    x = Math.max(6 - n.x * scale, Math.min(x, view.clientWidth - 6 - (n.x + graph.width) * scale));
    y = Math.max(6 - n.y * scale, Math.min(y, view.clientHeight - 6 - (n.y + graph.height) * scale));
    draw();
  });
  function focus(n) {
    const graph = getGraph();
    scale = Math.max(0.85, scale);
    x = view.clientWidth / 2 - (n.x + graph.width / 2) * scale;
    y = view.clientHeight / 2 - (n.y + graph.height / 2) * scale;
    draw();
  }
  return {fit, zoom, focus, dispose() { cancelAnimationFrame(frame); }};
}
