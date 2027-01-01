"use strict";

function itemDataFields(item) {
  const fields = document.createDocumentFragment(), data = item.details, words = ui.itemData;
  function add(label, value) {
    if (value === null || value === undefined || value === "") return;
    fields.append(el("dt", label), el("dd", String(value)));
  }
  function levels(values) {
    return Object.entries(values || {}).map(([id, level]) => id + " ×" + level).join("\n");
  }
  add(words.id, item.id);
  add(words.provider, data.provider);
  add(words.material, data.material);
  add(words.model, data.model);
  add("CustomModelData", data.customModelData);
  if (data.maxDamage) add(words.durability, (data.maxDamage - data.damage) + " / " + data.maxDamage);
  add(words.enchantments, levels(data.enchantments));
  add(words.stored, levels(data.storedEnchantments));
  add(words.potion, data.potion);
  const decodedData = el("dd", words.loadingData, "item-data-decoded");
  fields.append(el("dt", words.decodedData), decodedData);
  return fields;
}

const decodedItemDataPromises = new Map();
function loadDecodedItemData(index, target) {
  if (!target || target.dataset.loaded === "true") return;
  target.textContent = ui.itemData.loadingData;
  const shardSize = db.itemDataShardSize || 512;
  const shard = Math.floor(index / shardSize);
  const cached = window.CER_ITEM_DATA_PARTS?.[shard];
  let loading = decodedItemDataPromises.get(shard);
  if (!loading) {
    loading = cached ? Promise.resolve(cached) : new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = siteResource("data/item-data/part-" + String(shard).padStart(3, "0") + ".js");
      script.onload = () => {
        const part = window.CER_ITEM_DATA_PARTS?.[shard];
        if (part) resolve(part);
        else {
          decodedItemDataPromises.delete(shard);
          reject(new Error("Missing item data"));
        }
      };
      script.onerror = () => {
        decodedItemDataPromises.delete(shard);
        reject(new Error("Could not load item data"));
      };
      document.head.append(script);
    });
    decodedItemDataPromises.set(shard, loading);
  }
  loading.then(items => {
    if (!target.isConnected) return;
    const data = items[index % shardSize];
    if (!data) target.textContent = ui.itemData.unavailable;
    else {
      const pre = el("pre", JSON.stringify(data, null, 2), "item-data-raw");
      target.replaceChildren(pre);
    }
    target.dataset.loaded = "true";
  }).catch(() => {
    if (target.isConnected) target.textContent = ui.itemData.unavailable;
  });
}

const iconDialog = byId("icon-dialog");
const closeIcon = byId("icon-close");
let selectedItemIndex;
const itemDetails = byId("icon-details");
const zoomable = '[data-icon-index], .brand img';
function openItemDialog(index, title, src, id, expanded = false) {
  const enlarged = byId("icon-enlarged");
  enlarged.parentElement.hidden = !src;
  if (src) enlarged.src = src;
  else enlarged.removeAttribute("src");
  enlarged.alt = title;
  byId("icon-name").textContent = title;
  byId("icon-id").textContent = id || "";
  const item = db.items[index];
  selectedItemIndex = Number.isInteger(Number(index)) ? Number(index) : undefined;
  itemDetails.hidden = !item?.details;
  itemDetails.open = Boolean(expanded && item?.details);
  if (!itemDetails.hidden) {
    byId("item-data-heading").textContent = ui.itemData.heading;
    const fields = itemDataFields(item);
    byId("item-data-fields").replaceChildren(fields);
    if (itemDetails.open) {
      loadDecodedItemData(selectedItemIndex, byId("item-data-fields").querySelector(".item-data-decoded"));
    }
  }
  closeIcon.setAttribute("aria-label", ui.navigation.close);
  hideTip();
  iconDialog.showModal();
  iconDialog.scrollTop = 0;
  closeIcon.focus({preventScroll:true});
}

function showItemData(index) {
  const item = db.items[index];
  if (item) openItemDialog(index, itemName(index), item.image, item.id, true);
}

function openIcon(img) {
  const index = img.dataset.iconIndex;
  const station = stationIndex.get(img.closest(".station-tile")?.dataset.station);
  const title = station ? stationName(station.id) : (index !== undefined ? itemName(index) : img.alt);
  openItemDialog(index, title, img.currentSrc || img.src, station?.id || db.items[index]?.id);
  gameSounds.play("click");
}
document.addEventListener("click", event => {
  const img = event.target.closest(zoomable);
  if (!img || img.closest("#viewer") || (event.detail && img.closest(".graph-viewport")?.suppressClick)) return;
  event.preventDefault();
  event.stopPropagation();
  openIcon(img);
}, true);
document.addEventListener("keydown", event => {
  if (iconDialog.open || event.target.closest("#viewer")) return;
  const direct = event.target.matches(zoomable);
  const key = event.key === "Enter" || event.key === " ";
  if (!key || (!direct && !event.altKey)) return;
  const img = direct ? event.target : event.target.querySelector(zoomable);
  if (!img) return;
  event.preventDefault();
  event.stopPropagation();
  openIcon(img);
}, true);
iconDialog.addEventListener("close", () => gameSounds.play("back"));
closeIcon.onclick = () => iconDialog.close();
itemDetails.addEventListener("toggle", () => {
  if (!itemDetails.open) return;
  loadDecodedItemData(selectedItemIndex, byId("item-data-fields").querySelector(".item-data-decoded"));
});
iconDialog.onclick = event => {
  if (event.target === iconDialog) iconDialog.close();
};
