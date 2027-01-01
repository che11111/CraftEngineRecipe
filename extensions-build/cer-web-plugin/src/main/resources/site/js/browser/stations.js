"use strict";

let selectedStationFolder;
let stationRoot;

// 核心已经排好工作站顺序。遍历到目录的第一个叶子时插入该目录，
// 与游戏中把有序列表投影到当前目录层级的方式一致。
function stationDirectory() {
  const counts = new Map();
  for (const recipe of db.recipes) counts.set(recipe.station, (counts.get(recipe.station) || 0) + 1);
  const root = {path:"", children:[]}, folders = new Map([["", root]]);
  for (const station of db.stations) {
    let parent = root;
    const segments = station.folder.split("/").filter(Boolean);
    segments.forEach(segment => {
      const path = parent.path ? parent.path + "/" + segment : segment;
      if (!folders.has(path)) {
        const folder = {path, segment, count:0, children:[]};
        parent.children.push(folder);
        folders.set(path, folder);
      }
      parent = folders.get(path);
      parent.count++;
    });
    parent.children.push({station, count:counts.get(station.id) || 0});
  }
  return root;
}

function stationTile(entry) {
  const station = entry.station;
  const button = el("button", undefined, "station-tile");
  button.dataset.station = station.id;
  const name = stationName(station.id);
  const parts = name.match(/^(.+?)\s*[·・]\s*(.+)$/u);
  const caption = el("span", undefined, "station-caption");
  if (parts) caption.append(el("span", parts[1].trim(), "station-source"));
  caption.append(el("span", parts ? parts[2].trim() : name, "station-name"));
  button.title = name;
  button.setAttribute("aria-label", name + " · " + recipeCount(entry.count));
  button.append(image(station.icon), caption, el("small", String(entry.count)));
  button.setAttribute("aria-pressed", String(stationFilter === station.id));
  button.onclick = () => {
    stationFilter = stationFilter === station.id ? "" : station.id;
    states.length = 0; lookup = null;
    renderStations(); refresh(false);
  };
  return button;
}

function stationFolderButton(entry, selected, onClick) {
  const label = labels.folders[entry.path] || entry.segment;
  const button = el("button", label, "folder");
  button.append(el("small", String(entry.count)));
  button.dataset.folder = entry.path;
  button.setAttribute("aria-controls", "station");
  button.setAttribute("aria-current", String(selected));
  button.onclick = () => {
    onClick();
    renderStations();
    Array.from(byId("station-groups").querySelectorAll(".folder"))
      .find(group => group.dataset.folder === entry.path)?.focus();
  };
  return button;
}

function renderStations() {
  const list = byId("station"), groups = byId("station-groups"), all = byId("all-stations");
  if (!stationRoot) {
    stationRoot = stationDirectory();
    selectedStationFolder = stationRoot.children.find(entry => !entry.station)?.path || "";
  }
  byId("station-directory-heading").textContent = ui.stations.directories;
  byId("station-heading").textContent = ui.stations.heading;
  const current = stationIndex.get(stationFilter);
  all.textContent = current ? ui.stations.all + " · " + stationName(current.id) + " ×" : ui.stations.all;
  all.onclick = () => { stationFilter = ""; lookup = null; states.length = 0; renderStations(); refresh(false); };
  list.replaceChildren(); groups.replaceChildren();
  if (stationSidebarActive()) {
    const level = el("div", undefined, "station-level");
    list.append(level);
    function renderFolders(parent, depth = 0) {
      for (const entry of parent.children) {
        if (entry.station) {
          if (parent.path === selectedStationFolder) level.append(stationTile(entry));
          continue;
        }
        const button = stationFolderButton(entry, selectedStationFolder === entry.path,
          () => { selectedStationFolder = entry.path; });
        button.style.setProperty("--folder-depth", String(depth));
        groups.append(button);
        renderFolders(entry, depth + 1);
      }
    }
    if (stationRoot.children.some(entry => entry.station)) {
      groups.append(stationFolderButton({path:"", segment:ui.stations.uncategorized, count:stationRoot.children.filter(entry => entry.station).length},
        selectedStationFolder === "", () => { selectedStationFolder = ""; }));
    }
    renderFolders(stationRoot);
  } else {
    function renderLevel(parent, container) {
      let opened;
      for (const entry of parent.children) {
        if (entry.station) {
          container.append(stationTile(entry));
          continue;
        }
        const open = selectedStationFolder === entry.path || selectedStationFolder.startsWith(entry.path + "/");
        const button = stationFolderButton(entry, selectedStationFolder === entry.path,
          () => { selectedStationFolder = open ? parent.path : entry.path; });
        button.setAttribute("aria-expanded", String(open));
        container.append(button);
        if (open) opened = entry;
      }
      if (opened) {
        const level = el("div", undefined, "station-level");
        list.append(level);
        renderLevel(opened, level);
      }
    }
    renderLevel(stationRoot, groups);
  }
  list.hidden = !list.childElementCount;
}
