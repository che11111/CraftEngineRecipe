---
title: Recipe Browsing and Search
sidebar_label: Search and Lookup
---

Left-click an item to see how to make it. Right-click to see recipes that use it. Multiple recipes rotate automatically. Left-click outside a recipe window to go back, right-click outside to return directly to the original browser view, or press Esc to close the menu. Browsing recipes never consumes materials or crafts items.

## Find an item

| What you know | What to do |
| --- | --- |
| Name or ID | Run `/cer search` or left-click the search button |
| Item in main hand | Run `/cer hand` or left-click the query button |
| Block in view | Aim at a block within 6 blocks and run `/cer target` or right-click the query button |
| Item in offhand | Hold the [CER recipe book](./menus.md) in your main hand. By default, left-click shows recipes for the offhand item and right-click shows its uses |
| Production method | Run `/cer craft` to browse outputs by [workstation](./workstations.md) |

Search covers all visible items. The search button on a workstation page also opens global search. See the [screenshot gallery](../gallery.md) for an example results page.

Try a full ID such as `minecraft:crafting_table`, an ID path such as `crafting_table`, an item name or a translation key. Exact ID matches come first. If a Chinese name is indexed, you can also use pinyin or initials. For example, try `gongzuotai` or `gzt` for 工作台.

## Craftable view

Right-click the search button to see what you can make with the materials you have. Right-click again to leave. CER counts items in your inventory, hotbar and offhand and checks quantities and alternative ingredients against visible recipes. An output appears if you have enough materials for at least one recipe. The source plugin may enforce additional requirements when you craft the item.

## Search settings

Admins can adjust search in `plugins/CraftEngineRecipe/config.yml`. This example gives Simplified Chinese priority over English.

```yaml
search:
  max-length: 32
  max-results: 200
  languages:
    - zh_cn
    - en_us
```

- `max-length` limits input length. The default is 32 and the range is 1 to 64.
- `max-results` limits the number of results. The default is 200 and the range is 1 to 1000.
- `languages` sets translation priority when reading CraftEngine's generated resource pack. Earlier languages take priority and later ones fill in missing keys. Players choose their interface language separately.

Run `/cer reload config` when changing only the input or result limits. After changing translation priority or updating translations, make sure CraftEngine has generated the latest pack and run `/cer reload all` to rebuild the index.

## When a recipe is missing

1. Search by full item ID. The main-hand and targeted-block commands look for production recipes. Right-click an ingredient in the list if it only has uses.
2. Check the applied status, permissions and hiding rules in [Category Management](./categories.md). Setting `category-entry: false` hides the category entry while retaining recipe lookup. Setting `hide-items-without-recipes: true` filters out items with no production recipes or uses.
3. Admins can run `/cer debug sources` to check source health. If an existing export is stale, follow the [export and refresh instructions](./recipe-data.md) to refresh that source.
