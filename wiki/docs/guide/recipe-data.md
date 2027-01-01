---
title: Exporting and Refreshing Recipes
sidebar_label: Recipe Data
---

**Changed recipes in a source plugin?** Wait for that plugin to load the changes and run `/cer export <source-id>`. **Edited CER recipe YAML?** Wait for automatic reload or run `/cer reload recipe`. CER administration commands require `craftenginerecipe.admin`. Paths below are relative to `plugins/CraftEngineRecipe/`.

:::warning[Re-exporting replaces the entire source directory]
For example, `/cer export farmersdelight` replaces `recipes/farmersdelight/`, including any files you added or edited there. Automatic re-exports do the same. Back up changes first and keep [handwritten recipes](./custom-recipes.md) in a separate directory such as `recipes/my_pack/`.
:::

## Choose a refresh method

| Change | Action |
| --- | --- |
| Updated data in a source plugin | Once the source is ready, run `/cer export <source-id>` to export it and refresh the index. |
| Edited `config.yml` or `extdata/<source-id>/integration.yml` | Run `/cer reload config` first. If you changed export options, wait for the reload to finish and export that source. |
| Edited YAML under `recipes/` | Run `/cer reload recipe` to reread files, rebuild the index and retry sources without any recipe files if configured. |
| Updated multiple sources | `/cer export all` tries every loaded extension source. Disabled sources, missing dependencies and sources still loading can result in individual failures. |
| Need a full reload | `/cer reload all` reloads settings, extensions, categories and recipes. Some sources may re-export according to their settings. |
| Want to refresh the public website | Once the index updates, run `/cerweb export` with the separate [CER Web](./web.md) plugin. See its guide for permissions. |

For example, after changing which shops to include, run `/cer reload config`. Once it finishes, run `/cer export quickshop_hikari`. If only a shop’s prices changed, the second command is enough.

## Find the source ID and output directory

Type `/cer export` followed by a space and press Tab for loaded source IDs, or see the [integration list](./integrations.md). The extension filename and recipe folder can differ from the ID. The settings path always uses `extdata/<source-id>/integration.yml`.

| Extension name without `cer-ext-` or version | Command | Output directory |
| --- | --- | --- |
| `craftengine` | `/cer export craftengine` | `recipes/craftengine/` |
| `craftengine-cultivation` | `/cer export craftengine_cultivation` | `recipes/craftengine-cultivation/` |
| `craftengine-worldgen` | `/cer export craftengine_worldgen` | `recipes/craftengine_worldgen/` |
| `craftorithm` | `/cer export craftorithm` | `recipes/craftorithm/` |
| `customcrops` | `/cer export customcrops` | `recipes/customcrops/` |
| `customfishing` | `/cer export customfishing` | `recipes/customfishing/` |
| `farmersdelight` | `/cer export farmersdelight` | `recipes/farmersdelight/` |
| `farmersdelightpro` | `/cer export farmersdelightpro` | `recipes/farmersdelightpro/` |
| `kaleidoscope` | `/cer export kaleidoscope` | `recipes/kaleidoscope/` |
| `mekanized` | `/cer export mekanized` | `recipes/mekanized/` |
| `minecraft-cultivation` | `/cer export minecraft_cultivation` | `recipes/minecraft-cultivation/` |
| `minecraft-fishing` | `/cer export minecraft_fishing` | `recipes/minecraft_fishing/` |
| `minecraft-villager` | `/cer export minecraft_villager` | `recipes/villager_trades/` |
| `minecraft-worldgen` | `/cer export minecraft_worldgen` | `recipes/minecraft_worldgen/` |
| `pylon` | `/cer export pylon` | `recipes/pylon/` |
| `quickshop-hikari` | `/cer export quickshop_hikari` | `recipes/quickshop_hikari/` |
| `redstone-machines` | `/cer export redstone_machines` | `recipes/redstone_machines/` |
| `slimefun` | `/cer export slimefun` | `recipes/slimefun/` |
| `trailtalesdelight` | `/cer export trailandtalesdelight` | `recipes/trailandtalesdelight/` |

CER tracks these mappings in `extdata/common/source-directories.yml`. When an extension is disabled or removed, CER skips recipes in its directories. Plugins that register recipes directly through the [Recipe API](./api.md) manage their own updates.

## Automatic exports and file watching

Configure automatic exports in each source’s `integration.yml`. The bundled `craftengine` source uses these defaults. Other sources may differ.

```yaml
mode: enabled
export-missing: true
reexport-on-reload: false
reexport-craftengine-on-ce-reload: true
```

- `export-missing` runs when the source directory has no recognized recipe files. Removing a single file while others remain does not trigger this export.
- `reexport-on-reload` controls whether CER collects fresh data from this source during a full reload. Startup gives priority to existing files.
- `reexport-craftengine-on-ce-reload` controls whether CER collects fresh data after a CraftEngine reload. For manual updates of existing exports, set both `reexport-` options to `false`.

### CraftEngine cultivation data

For the Farmer’s Delight, Kaleidoscope Cookery and CustomCrops namespaces, enable the corresponding source and set both `cultivation` and `export-missing` to `true` to include cultivation data. For other CraftEngine namespaces, `sources.export-missing` in `config.yml` also controls collection of this data. After editing these settings, run `/cer reload config` and then `/cer export craftengine_cultivation`.

### File watching and export format

The `recipes` section in `config.yml` controls file watching and the format of future exports. These are the defaults.

```yaml
recipes:
  auto-reload: true
  poll-interval: 20
  split-export: false
```

CER recursively checks `.yml` and `.yaml` files under `recipes/` and reloads after observing the same change twice. The allowed `poll-interval` range is 10–200 ticks. The watcher only tracks CER recipe files.

To split the files, set `split-export` to `true`, reload the settings and export the source again. New exports use `data/`, `layouts/` and, when translations exist, `lang/`. CER can read the original and [split formats](./layouts.md) side by side.

## Verify the result

Check the source, file and recipe counts along with any reported failures. Run `/cer debug sources` to inspect each source’s mode, version and files. If a source is unavailable or data collection fails, the existing files remain. Check [dependencies and source status](./extensions.md), wait for data to become available and retry only the affected sources.
