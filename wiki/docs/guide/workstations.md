---
title: Workstation Management
sidebar_label: Workstations
---

Workstations group recipes by how items are made. Run `/cer craft` or `/cer table`, then select a folder and workstation to browse its outputs.

- **Left-click an output** to see how this workstation makes it. Recipes at the same station that produce the same item share one icon.
- **Right-click an output** to see recipes that use it as an ingredient, including recipes at other workstations.
- Use [global search](./search.md) to look across all visible items.

## Organize folders in game

Admins can open workstation management with `/cer manage work-station`. The aliases `/cer manage workstation` and `/cer manage workstations` also work.

| Target | Controls |
| --- | --- |
| Workstation | Shift + left-click to move earlier or Shift + right-click to move later. Press the swap-offhand key (usually `F`) to select or create a folder and confirm the move |
| Folder | Left-click to open. Press the swap-offhand key to move the entire folder and its contents. Shift + left/right-click also reorders top-level folders |
| Custom button | Right-click to edit. Shift + left/right-click reorders it within the same folder |

## Change the order in YAML

`plugins/CraftEngineRecipe/navigation/workstations.yml` controls navigation. List stations, folders and [custom buttons](./menus.md) in display order under `tree`. Folders support `icon`, `name` and `lore`. Nest folders under `children`.

The example groups the furnace, blast furnace and smoker under Furnaces in the vanilla folder. Move these entries within your existing file, keeping other stations and any `cer-managed-by` markers written by CER. Run `/cer reload config` after editing.

```yaml
tree:
  - folder: minecraft
    icon: minecraft:crafting_table
    name:
      zh_CN: 原版工作站
      en_US: Vanilla Workstations
    children:
      - id: minecraft:crafting
      - folder: furnaces
        icon: minecraft:furnace
        name:
          zh_CN: 炉具
          en_US: Furnaces
        children:
          - id: minecraft:smelting
          - id: minecraft:blasting
          - id: minecraft:smoking
```

Use the [workstation ID](./addresses.md#station-id) specified in the recipe. For example, the furnace icon is `minecraft:furnace` and the smelting station ID is `minecraft:smelting`. Keep the IDs CER generates for extension stations. Each station definition supplies its own icon and name. List each station once, as only the first entry for an ID is kept.

## Discovery and visibility

When the recipe index refreshes, CER adds newly discovered workstations while preserving the existing order. Without an explicit folder, vanilla stations go under `minecraft`. Extension stations use their extension's suggested folder when available and otherwise go under `other`. Removing a station from the file while its source remains active can cause it to reappear.

If a station appears in management but players cannot find it, check both the source and the player's access.

1. Run `/cer debug sources` to verify that the [source extension](./extensions.md) is enabled and its recipes have loaded. To add a new station and recipe, define `Workstation` in a [custom recipe](./custom-recipes.md). A navigation ID alone cannot create a recipe.
2. Test with a regular player account and check the output's [category permissions and hiding rules](./categories.md) as well as recipe permissions. Extension stations generally need at least one recipe visible to that player. The eight built-in vanilla stations keep their entries even when they have no visible outputs.
