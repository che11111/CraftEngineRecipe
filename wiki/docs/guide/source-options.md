---
title: Source settings and recipes
sidebar_label: Source settings and recipes
---

Check the dependencies and source ID in [Supported plugins](./integrations.md), then [install and enable the extension](./extensions.md). Paths starting with `extdata/` or `recipes/` are relative to `plugins/CraftEngineRecipe/`. After installing an extension with new interface textures, run `/ce reload all` and distribute the rebuilt pack to players.

After editing `integration.yml`, run `/cer reload config` and wait for it to finish before exporting. **Exporting replaces the source’s entire recipe directory.** [Back up your edits first](./recipe-data.md).

## QuickShop-Hikari chest shops

Run `/cer craft` and choose **Chest Shops → Chest Shops · Selling**, or open a listing from the item’s acquisition methods. From left to right, the page shows the price per trade, the world and block coordinates, and the item and quantity. To find a shop buying an item, check that item’s uses.

### Filter listings

Each listing must match both a **trade direction** and a **shop type** in `extdata/quickshop_hikari/integration.yml`. The direction is from the shop’s perspective. The defaults below include only sales by unlimited shops.

```yaml
collect-selling: true         # The shop sells to players
collect-buying: false         # The shop buys from players
collect-official-shops: true  # QuickShop marks the shop as unlimited
collect-player-shops: false   # All other shops

icons:
  currency: minecraft:sunflower
  location: minecraft:map

workstations:
  official-selling: 箱子商店·出售
  official-buying: 箱子商店·收购
  player-selling: 箱子商店·出售
  player-buying: 箱子商店·收购
```

### Group listings by workstation

- `icons.currency` and `icons.location` set the price and location icons. Both accept vanilla and CraftEngine item IDs.
- Each of the four `workstations` entries accepts a name or a workstation ID. The two bundled names above resolve to the localized stations `quickshop_hikari:selling` and `quickshop_hikari:buying`. Listings with the same target share a station. To list player shop sales separately, keep `collect-selling: true` and set `collect-player-shops: true` and `workstations.player-selling: Player Market`.
- After changing groups or filters, reload the configuration and run `/cer export quickshop_hikari`. If you only added or removed shops or changed prices, just export. CER skips frozen shops, unloaded worlds and empty listings. Stock and balances are checked at trade time.

## Redstone machines

On first load, `cer-ext-redstone-machines` creates `extdata/redstone_machines/config.yml` with 15 presets. Each machine gets a workstation. This example edits the iron farm in the existing `machines` section.

```yaml
machines:
  iron_farm:
    enabled: true
    name: {zh_CN: "主城刷铁机", en_US: "Spawn Iron Farm"}
    icon: minecraft:white_stained_glass
    ui: cer_redstone_machines_gui:recipe_iron_farm
    outputs:
      - minecraft:iron_ingot
      - minecraft:poppy
```

- Machine IDs accept lowercase English letters, digits, underscores and hyphens. Set `enabled` to `false` to disable one machine.
- `icon` identifies the workstation item and `ui` is a CraftEngine image ID. List one to four distinct item IDs under `outputs`. They fill the top-right slots in order (`6`, `7`, `15`, `16`) and appear as outputs with no ingredients in the recipe chain.
- Preset names, icon labels and recipe titles follow the player’s or CER Web’s selected language. Edit `station.<machine-id>` in `extdata/redstone_machines/lang/<locale>.yml`, or override specific languages under `name` as above. A single custom name applies to all languages.

Save the file and run `/cer export redstone_machines`. To update [CER Web](./web.md), wait for the index to refresh and then run `/cerweb export`.

## Kaleidoscope Cookery workstations

Place KaleidoscopeLib in `plugins/`, the matching `KaleidoscopeCookeryModule` and any add-on modules in `plugins/KaleidoscopeLib/modules/`, and their content packs in `plugins/CraftEngine/resources/`. For a full installation, reserve at least `3072` slots under `block.serverside-blocks` in CraftEngine’s `config.yml` and keep the existing block state cache.

After restarting, run `/kaleidoscope modules` and check that `cookery` has loaded. Enable Kaleidoscope Cookery in `/cer manage integrations` and run `/cer export kaleidoscope`. After changing modules or recipes, wait for the modules to load before exporting again.

| Loaded module | Workstations |
| --- | --- |
| Cookery (required) | Wok, stockpot, steamer, cutting board, millstone, shawarma grill, teapot |
| Grilling | Skewering, grill, oil press |
| Tavern | Cocktail shaker, pressing tub, fermentation barrel |
| World Liquor (also requires Tavern) | Freezer |
| Nether | Nether Star Dust |

Cookery workstations use the `cer_kc_gui` interface. The wok and stockpot distinguish fixed quantities from proportional recipes and show ingredient choices for each slot and the base servings. Cooking quality can affect the actual yield.

CER follows each module’s `/ksrecipes` permission by default. Cookery uses `kaleidoscopecookery.recipe.browse`. To grant access in CER independently, make the [category](./categories.md) visible, set `require-browse-permission: false` in `extdata/kaleidoscope/integration.yml`, reload the configuration and export. This setting only affects CER recipes exported by this extension.

## Farmer’s Delight and Pro

Install one edition. CER checks the plugin’s actual name, so Pro needs its own extension even if it provides the `FarmersDelight` alias. Pro checks `getCustomRecipeGroups()` first for custom cooking pot groups.

| Actual plugin name | Extension without version | Interface pack | Recipe directory |
| --- | --- | --- | --- |
| `FarmersDelight` | `cer-ext-farmersdelight` | `cer_fd_gui` | `recipes/farmersdelight/` |
| `Farmersdelight-Plugin-Pro` | `cer-ext-farmersdelightpro` | `cer_fdpro_gui` | `recipes/farmersdelightpro/` |

## Pylon

Install a Rebar version compatible with Pylon. Paper 26.3 testing covered Pylon `0.47.0-26.3` with Rebar `0.49.0-26.3` and Pylon `0.44.0-26.3` with Rebar `0.46.0-26.3`. After an update, wait for Rebar to load, confirm that Pylon is enabled and run `/cer export pylon` to refresh `recipes/pylon/`. Replacing the JAR alone leaves existing exports in use.

The condensation separator can show three outputs. The grindstone lists the chance of each output. For fluid-only recipes with fractional amounts, such as smeltery recipes, CER scales all inputs and outputs together to show whole millibuckets (mB). The recipe notes show the multiplier.

## Craftorithm

Once enabled, CER reads the runtime registry for shaped and shapeless crafting, furnace, blast furnace, smoker, campfire, stonecutting, smithing upgrades and trims, brewing and anvil recipes. After editing recipes, wait for Craftorithm to reload, then run `/cer export craftorithm` to refresh `recipes/craftorithm/`.

Material tags and item groups expand into ingredient choices. Anvil recipes show quantities and level costs. Trim results depend on the armor and material used. CER displays registered ingredients and base outputs. Craftorithm applies world conditions, scripts and output processing during crafting.

## Slimefun

CER gets the enabled items from `getEnabledSlimefunItems()`. It reads each item’s ID, recipe type and ingredients via `getId()`, `getRecipeType()` and `getRecipe()`, then groups entries by `RecipeType.getKey()`. By default each type exports to `recipes/slimefun/<type>.yml`. CER first checks `getRecipeOutput()` and falls back to the registered item itself. CER skips `slimefun:null`, empty inputs and entries with no usable output. Players need `slimefun.command.guide` to browse.

- Standard 3×3 pages use `cer_slimefun_gui:recipe_gui_3x3`. The workstation model occupies a 2×2 area on the left (slots `9`, `10`, `18` and `19`), with ingredients in the center and the output on the right.
- Large recipes use `cer_slimefun_gui:recipe_gui_6x6`, with 36 input positions and the output in row six, column eight (slot `52`). The Singularity Constructor combines repeated stacks and lists the total amount required.
- CER can generate workstation models for recipe pages from `assets/sf_rebuild/items/` inside `Slimefun.zip`. Click the workstation to look up its own recipe. The directory keeps 1×1 icons. CER preserves an item stack’s `item_model` or `custom_model_data`. If both are missing, it checks `plugins/Slimefun/item-models.yml`, then `ItemTextureService`. [Configure the resource pack](./integrations.md) to supply standard item textures.

## Fishing

**Vanilla fishing** works independently. Select the fishing rod under Vanilla Workstations (`minecraft_fishing:fishing`) to see conditions for fish, junk and treasure in the active `minecraft:gameplay/fishing` loot table. After loading a new fishing data pack, run `/cer export minecraft_fishing`.

**CustomFishing** groups all pools under `customfishing:fishing`. CER combines the runtime `LootManager` with `conditions`, `list` and `sub-groups` from `loot-conditions.yml`. All groups joined with `&` in `group_for_each` must match. Each page lists the pool, conditions, catch type, groups and weights. CustomFishing determines the actual result using the biome, time, rod, bait and dynamic weights.

The generated item stack determines a catch’s [item ID](./addresses.md#item-id). A plain diamond shares `cer-item:minecraft/minecraft:diamond` with vanilla recipes. CraftEngine items retain their CE IDs. Items with other custom data, entities and block events retain their CustomFishing IDs.

## World generation and harvest drops

Install `craftengine_worldgen` and `minecraft_worldgen` independently or together. Both use the grass block in Vanilla Workstations (`minecraft_worldgen:natural_generation`) and supply the `cer_minecraft_worldgen_gui:recipe_world` background. Each recipe retains its own source and ID.

You can also open the page from a drop’s acquisition methods or a tool’s uses. Hover over the map for placement conditions. The right side shows the generated block, harvesting tool and drops. When shears or Silk Touch affect drops, each condition has a separate page. Item tooltips show available quantities, chances, Fortune bonuses and warnings about unresolved rules.

- **CraftEngine** reads active placement rules for custom blocks such as ore veins and wild plants. After reloading CE, run `/cer export craftengine_worldgen`.
- **Vanilla** reads generators, biomes and registered features from loaded worlds, plus loot tables and predicates from active data packs. It covers ores, single blocks and flower and grass patches. Surface rules, structures and custom plugin chunk generators are outside its scope. After changing world generation data packs, restart to load the rules and run `/cer export minecraft_worldgen`.

## Trees and villager trades

**Trees** use the oak sapling in Vanilla Workstations (`minecraft:tree_growth`). Both `minecraft_cultivation` and `craftengine_cultivation` use the `cer_vanilla_gui:recipe_tree` page. It shows the sapling count on the left, cycles through suitable soils in the center and lists possible blocks on the right. Counts vary by tree shape. Vanilla distinguishes tree species and single or 2×2 planting. CraftEngine reads the tree features it can resolve from registered sapling growth targets.

**Villager trades** use `cer-ext-minecraft-villager`. Remove any old `cer-ext-villager-trades` JAR from the extensions directory when replacing it. Settings and languages live in `extdata/minecraft_villager/`. Run `/cer export minecraft_villager` to refresh `recipes/villager_trades/`. The workstation ID is `villager_trades:trading`, and recipe IDs also use the `villager_trades` namespace.
