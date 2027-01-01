---
title: The Four CER IDs
sidebar_label: The Four CER IDs
description: Follow a copper press recipe to learn how item IDs, recipe IDs, layout IDs and workstation IDs work. Copy addresses, reuse a layout and map item aliases.
---

In the [press recipe](#example), 9 copper ingots make 1 copper block. To find **all ways to get a copper block**, look up its item ID. To edit **just the press recipe**, find its recipe ID. To change **where the slots appear**, follow the layout ID. To group **all recipes for the press**, use the workstation ID.

<div className="cer-id-table">

| ID | Full address | Where to use it |
| --- | --- | --- |
| [Item ID](#item-id) | `cer-item:minecraft/minecraft:copper_block` | `Display.Material`, `/cer openrecipe` |
| [Recipe ID](#recipe-id) | `cer-recipe:recipes/demo:press/copper_block` | A key under `Recipes` |
| [Layout ID](#layout-id) | `cer-layout:recipes/demo/press` | A key under `recipe-layouts` and its `layout-ref` |
| [Workstation ID](#station-id) | `cer-station:recipes/demo:press` | `Workstation.id` |

</div>

CER calls the full ID, including its type and source, an **address**. In `cer-recipe:recipes/demo:press/copper_block`, the prefix `cer-recipe:` identifies a recipe, `recipes` is the source, and everything after the first `/` is the local ID, `demo:press/copper_block`. Here `demo` is the namespace. Preserve the case, colons and remaining path when copying an ID.

**Where can I find these IDs?** In [CER Web](./web.md), check the item list, recipe page and workstation directory for their respective addresses. For a shared layout, open the recipe file in the [export directory](./recipe-data.md) and match `layout-ref` to its definition under `recipe-layouts`.

## Item ID {/* #item-id */}

`cer-item:<provider>/<item-id>` identifies an ingredient, a result or the item used as a workstation icon. The provider and item namespace can differ. For example, CraftEngine provides `cer-item:craftengine/orchard:apple` in the `orchard` namespace.

As an administrator, hold an item in your main hand and run `/cer itemid` in game. Use the chat buttons to copy its address, copy a command that opens its recipes or view them immediately. You can also use the full address in a [custom recipe](./custom-recipes.md) or an `ApiItem` in the [Java API](./api.md).

To show the online player Alex how to make a copper block, run this command in game or from the console. The last argument accepts only a `cer-item:` address. The player sees recipes they have permission to view. Both commands require `craftenginerecipe.admin`.

```text
/cer openrecipe Alex cer-item:minecraft/minecraft:copper_block
```

Some item paths identify a specific variant. For textured heads and potions, copy the address from the item in your hand.

<div className="cer-id-table">

| Item | Full address |
| --- | --- |
| Plain player head | `cer-item:minecraft/minecraft:player_head` |
| Player head with a Mojang skin texture | `cer-item:minecraft/minecraft:player_head/texture/<texture-hash>` |
| Extended splash potion of swiftness | `cer-item:minecraft/minecraft:splash_potion/potion/minecraft/long_swiftness` |
| Book containing only Sharpness V | `cer-item:minecraft/minecraft:enchanted_book/minecraft/sharpness/5` |

</div>

## Recipe ID {/* #recipe-id */}

`cer-recipe:<source>/<recipe-id>` identifies one way to obtain an item. A crafting table and a press can both produce a copper block. Each recipe has its own ID and both results share one item ID. Likewise, the CustomFishing recipe `cer-recipe:customfishing/customfishing:lava_loots/overworld_loots/diamond` records a catch that yields `cer-item:minecraft/minecraft:diamond`.

- In a handwritten file, the key `demo:press/copper_block` under `Recipes` belongs to the `recipes` source by default. Moving the file to `recipes/id_demo/` leaves that source unchanged.
- In an [extension’s export directory](./recipe-data.md), the registered extension owns the recipes. The source in an explicit address must match that owner.
- A local recipe ID in YAML takes the form `namespace:path` and must be unique within its source. Different sources can reuse a local ID. If you see `duplicate recipe id`, look for the full address in the log and compare the recipe keys in the two files.
- When using the [Java API](./api.md), supply the source as the second argument to `register`. Pass just the local path, such as `transform/minecraft/oak_planks`, as the first argument to `ApiRecipe`.

## Layout ID {/* #layout-id */}

`cer-layout:<source>/<layout-id>` identifies a reusable page design. Define it once under `recipe-layouts` and copy the exact key into `layout-ref`. Editing the shared layout affects every recipe that references it.

Characters in `Layout` mark slots. Values such as `3x3-1x1` in `options.default-layout` select a built-in template. Automatic placement works without a shared layout ID. See [recipe layouts](./layouts.md).

## Workstation ID {/* #station-id */}

`cer-station:<source>/<workstation-id>` groups recipes under a [workstation](./workstations.md). In this example `workstation.id` identifies the press, `icon` supplies an anvil item for lookups, and an optional `display-icon` can change the image on the recipe page. Keep the workstation ID when replacing the icon to retain the grouping.

Several sources can use one station. For example, vanilla and CraftEngine world generation recipes share `cer-station:minecraft_worldgen/minecraft_worldgen:natural_generation` while keeping their own recipe sources. When editing navigation, keep the workstation IDs CER generated.

## Use all four IDs in one recipe {/* #example */}

Save these two files under `plugins/CraftEngineRecipe/recipes/id_demo/`. They add a display page only. First, define the press layout in `layout.yml`. The workstation button goes in `T`, the ingredient in `A` and the result in `B`.

```yaml
recipe-layouts:
  'cer-layout:recipes/demo/press':
    layout: ['         ', ' T A   B ', '         ']
    icons:
      T: {usage: button, button: workstation}
      A: {usage: ingredient}
      B: {usage: result}
```

In `copper.yml`, reference the layout, specify the workstation and recipe, and assign items to `A` and `B`.

```yaml
layout-ref: 'cer-layout:recipes/demo/press'
workstation:
  id: 'cer-station:recipes/demo:press'
  name: 'Press'
  icon: 'cer-item:minecraft/minecraft:anvil'
recipes:
  'cer-recipe:recipes/demo:press/copper_block':
    icons:
      A: {display: 'cer-item:minecraft/minecraft:copper_ingot', amount: 9}
      B: 'cer-item:minecraft/minecraft:copper_block'
```

Run `/cer reload recipe`. Look up recipes for the copper block or right-click a copper ingot to see its uses. Both should lead to the press page. For another metal, add a new key under `recipes` and fill in new items for `A` and `B`. Reuse the same layout and workstation.

## Item snapshots and aliases {/* #aliases */}

CER compares item data recorded by different sources. When a registered ID and a snapshot UUID represent identical data, CER prefers the registered ID. For example, a dough snapshot from another extension can share recipes and uses with `cer-item:pylon/pylon:dough`. Both addresses work for lookups. An item known only by its snapshot keeps that address.

When CustomFishing exports old loot addresses that need mapping, it generates `recipes/customfishing/item-aliases.yml`. Those addresses remain usable in recipes and `/cer openrecipe`. Keep your own aliases in `plugins/CraftEngineRecipe/recipes/item-aliases.yml`, outside the directory that an export replaces.

```yaml
item-aliases:
  'cer-item:legacy/legacy:fruit/apple': 'cer-item:craftengine/orchard:red_apple'
  'cer-item:legacy/legacy:fruit/*': 'cer-item:craftengine/orchard:*'
```

Here `apple` matches the exact rule and resolves to `orchard:red_apple`. The wildcard maps `pear` to `orchard:pear`.

- A `*` in the provider matches only within that field. A `*` in the item ID can span multiple path segments. Each `*` in the destination receives a match in order. A fixed destination maps every match to one item.
- Exact matches take priority. Among wildcard rules, the one with more fixed characters wins. Overlapping rules of equal priority must point to the same fixed item.
- Aliases can form chains ending at a valid item. CER checks for cycles.
