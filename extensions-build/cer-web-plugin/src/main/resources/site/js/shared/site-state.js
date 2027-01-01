"use strict";

window.CER_LANG ??= Object.create(null);
const db = window.CER;
const byId = id => document.getElementById(id);
// 本地导出和内置服务沿用原目录结构，FTP 发布的网页由入口页记录各个不可变文件的位置。
const publishedResources = JSON.parse(byId("cer-published-resources")?.textContent ?? "null");
const resourceRoot = new URL("../../", document.currentScript.src);
function siteResource(path) {
  if (!publishedResources) return new URL(path, resourceRoot).href;
  const object = publishedResources[path];
  if (!object) throw Error(path);
  return new URL(object, document.baseURI).href;
}
const size = 24;
const itemIds = new Map();
const itemAliases = new Map(Object.entries(db.itemAliases));
db.items.forEach((item,index) => {
  if (!itemIds.has(item.id)) itemIds.set(item.id,index);
});
db.recipes.forEach(recipe => {
  recipe.pages ??= [];
  recipe.gui ??= null;
});
const recipePartLoads = new Map();
function ensureRecipeData(index) {
  const recipe = db.recipes[index];
  if (!recipe || recipe.detailsLoaded) return Promise.resolve(recipe);
  const station = recipe.station;
  const path = db.recipeParts?.[station];
  if (!path) {
    recipe.detailsLoaded = true;
    return Promise.resolve(recipe);
  }
  let loading = recipePartLoads.get(station);
  if (!loading) {
    loading = new Promise((resolve, reject) => {
      const script = el("script");
      script.src = siteResource(path);
      script.onload = () => {
        const part = window.CER_RECIPE_PARTS?.[station];
        if (!part) {
          recipePartLoads.delete(station);
          reject(new Error(path));
          return;
        }
        for (const [recipeIndex, data] of Object.entries(part)) {
          Object.assign(db.recipes[Number(recipeIndex)], data, {detailsLoaded:true});
        }
        resolve(recipe);
      };
      script.onerror = () => {
        recipePartLoads.delete(station);
        reject(new Error(path));
      };
      document.head.append(script);
    });
    recipePartLoads.set(station, loading);
  }
  return loading;
}
function catalogItemAddress(address) {
  return itemAliases.get(address) ?? address;
}
const states = [];
let locale, labels, ui, filtered = [], active = -1, page = 0, listPage = 0, lookup = null, cycle = 0;
let stationFilter = "";
let chainIndex;
function recipeChains() {
  if (!chainIndex) chainIndex = buildRecipeChains(db.recipes);
  return chainIndex;
}
const stationIndex = new Map(db.stations.map(s => [s.id, s]));
const recipeAddressMatches = (recipe, address) => address != null && recipe.address === address;
const slug = text => String(text || "").toLocaleLowerCase().normalize("NFKC");
function el(tag, text, cls) {
  const e = document.createElement(tag);
  if (text !== undefined) e.textContent = text;
  if (cls) e.className = cls;
  return e;
}

function downloadImageBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.hidden = true;
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 60000);
}
