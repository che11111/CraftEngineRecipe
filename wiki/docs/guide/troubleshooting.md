---
title: Troubleshooting
sidebar_label: Troubleshooting
---

Run `/cer debug status` as an administrator. Check that data is ready and recipe loading has finished. If startup or indexing is still in progress, let it finish. If CER stays unavailable, look for the first loading error in the console.

## Menus, permissions, and resource packs

| Symptom | What to check |
| --- | --- |
| Only admins see a category | Check visibility, permissions, and hiding rules in `/cer manage applied`. Admins bypass some restrictions, so test with a regular account |
| A new item pack is missing | Confirm that CraftEngine loaded the pack. Find the namespace in `/cer manage unapplied`, right-click to set player visibility, save, then middle-click to apply. For manual edits, use the `tree` list in `navigation/categories.yml`. See [Categories](./categories.md) |
| A category appears but an item is missing | [Search](./search.md) by full item ID. Check hiding rules, `hide-items-without-recipes`, and player permissions. If only translated searches fail, check the pack's translations and `search.languages` in `config.yml` |
| Textures are missing or menus are misaligned | Check enabled styles in `/cer manage menu-packs` and the files in `plugins/CraftEngine/resources/CraftEngineRecipe/subpacks/`. Run `/ce reload all` and have players download the new pack. After an upgrade, check customized files using [Updating](./updating.md) |
| `/cer` works but `Shift+F` does nothing | The shortcut is off by default. Check `hotkey.enabled` in `config.yml`, the player's personal settings, and the client's swap-hands key |
| `/cerweb` is missing | Confirm that the separate `cer-ext-web_v<version>.jar` plugin is in `plugins/` and loaded successfully. Exports require admin permission. See [CER Web](./web.md) |

## Missing sources or recipes

Run `/cer debug sources` to see each source's version, mode, dependency status, recipe file count, and reported problems.

- **Missing or incompatible source** — Check the JARs in `plugins/CraftEngineRecipe/extensions/` and the startup log. Verify `requires-cer` and the source plugin's actual name and version. CER skips bundled installation if an empty extension directory already exists. See [Installing extensions](./extensions.md).
- **Mode set to `ask` or `disabled`** — Enable the source in game with `/cer manage integrations`. If you edited `extdata/<source-id>/integration.yml` manually, run `/cer reload config` first.
- **Outdated data from an enabled source** — Wait for the source plugin to finish loading, then run `/cer export <source>`. Back up edits first because exporting replaces the source directory. If you only changed local YAML, wait for automatic reloading or run `/cer reload recipe`. For parsing errors, fix the file and line shown in the console and try again. See [Recipe Data](./recipe-data.md).
- **Recipes still missing** — Run `/cer debug integrity` to check for duplicate IDs and problems with result or usage indexes. Check whether the recipe has its own browsing permission.

### Plugin-specific checks

- Farmer's Delight Pro requires `cer-ext-farmersdelightpro` and a plugin whose actual name is `Farmersdelight-Plugin-Pro`, version 1.2.9 or later. Install only one edition of Farmer's Delight.
- **Missing Kaleidoscope Cookery recipes** — Run `/kaleidoscope modules` to confirm that `cookery` is loaded, then run `/cer export kaleidoscope`.
- **Players can see the Cookery category but no recipes** — Check that they have `kaleidoscopecookery.recipe.browse`. To allow browsing in CER independently, set `require-browse-permission` to `false` in `extdata/kaleidoscope/integration.yml`, then run `/cer reload config` followed by `/cer export kaleidoscope`.

## Collect diagnostics

Run diagnostic commands from the console or in game. Players need `craftenginerecipe.admin`, which operators have by default.

| Goal | Action |
| --- | --- |
| Investigate lag | Run `/cer debug performance reset`, reproduce the issue, then use `/cer debug performance` to inspect CER timings and available TPS/MSPT |
| Inspect individual recipes | Run `/cer debug recipes` to export diagnostic JSON. Keep the original files for restoring recipes |
| Summarize the problem | Run `/cer debug report` for a JSON report covering status, sources, integrity, performance, and selected settings |

Find reports in `plugins/CraftEngineRecipe/debug/`. When reporting an issue, include reproduction steps, server, Java, CraftEngine, CER and extension versions, and the complete relevant error. Check logs and reports for sensitive information and redact it before sharing.
