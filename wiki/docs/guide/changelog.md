---
title: Changelog
sidebar_label: Changelog
---

## 1.2.0-alpha17 development branch

This section groups changes since alpha5 by feature. Extensions have independent versions. See [Releases](https://github.com/che11111/CraftEngineRecipe/releases) for published builds and files.

- [CER Web](./web.md) provides a public recipe browser with visibility settings, crafting chains, a recipe exhibition, image downloads and static hosting.
- [Source extensions](./extensions.md) now store settings in `extdata/<source-id>/integration.yml`. The [integration table](./integrations.md) covers fishing, villager trades, world generation, machines and shops.
- [Categories](./categories.md) and [workstations](./workstations.md) use `tree` for nested folders. Manage menu packs with `/cer manage menu-packs`.
- Use `/cer itemid` and `/cer openrecipe` to copy an [item address](./addresses.md) and open recipes for a player.
- [Custom recipes](./custom-recipes.md) and the [Recipe API](./api.md) support seven automatic layouts. Exports can store recipe data, layouts and translations separately.
- The build matrix includes Minecraft 26.4.1. Check the [requirements](./requirements.md) and [back up your installation](./updating.md) before upgrading.

Older entries below describe historical behavior. See the [command reference](./commands.md) for current syntax.

## 1.2.0-alpha5

- Reorganized commands into `/cer reload all|config|recipe` and added management commands for categories, workstations, integrations and menus.
- The in-game config editor now reloads only plugin settings or additionally refreshes the recipe index based on the changed values, avoiding full reloads for ordinary settings.
- Added the `menu-packs` management page with availability glint, left-click toggles, blank right-click previews, and a reminder to run `/ce reload all` manually after changes.
- Added `/cer debug status|sources|integrity|report`, recent 1/5-minute P50/P95/P99 timings, reload-phase timings, and source-health diagnostics.
- Integration management lore now shows the complete extension JAR filename and declared version.

## 1.2.0-alpha4

- Added the CER recipe book item and its independent `cer_recipe_book` CraftEngine subpack.
- Added `/cer getbook` and `/cer givebook <player>`. Recipe-book gestures dispatch player-configured actions for recipe, usage, search, target lookup, and Personalization.
- Added per-player recipe-book bindings and a Restore Default Preferences button. Targeted-block usage and opening Personalization start unbound.
- Administrators can enable the recipe book and its optional CraftEngine crafting recipe, and edit its localized name and lore.
- Expanded localization to nine player-selectable languages, including Spanish (`es_ES`); menu, dialog, message, workstation, and resolved item names follow the player language.
- Moved built-in CraftEngine, CraftEngine cultivation, and vanilla cultivation sources into versioned extensions. The first run extracts them into `extensions/`, and `/cer reload all` rescans extension JAR changes.
- Vanilla cultivation data is now bundled directly; vanilla recipe and nine-language name data comes from the CraftEngine source.
- Integrated versioned extension dependencies, duplicate-version selection, per-extension resource packs, and localized extension metadata.
- Reorganized admin configuration into Data & Performance, General Settings, and Recipe Book Settings.
- Added a dedicated `cer-ext-farmersdelightpro` source with its own provider ID, resource pack, registry directory, dependency fingerprint, and custom cooking-pot-group import for Farmersdelight-Plugin-Pro.

## 1.1.0

- Added `/cer manage` for in-game category, hiding, sorting, workstation, and button management.
- Added `/cer manage integrations` and full Farmer's Delight, Kaleidoscope Cookery, and CustomCrops recipe/cultivation imports.
- Added a unified `recipes/` index with automatic YAML reload and custom display-recipe support.
- Added the CER Recipe API for third-party recipe sources.
- Added multiple menu packs, player personalization, saved sessions, and menu style management.
- Added craftable-from-inventory search, cultivation pages, and expanded workstation browsing.
- Added `/cer export` and `/cer debug recipes|performance`.
- YAML recipe parsing and file scans now run asynchronously; unchanged files are reused and the global thread only handles Bukkit conversion and final publication.

## 1.0.17

- Added notifications for official GitHub releases. Enabled by default; can be disabled via `check-for-updates`.
- Added a crafting station category page, allowing recipes to be browsed by crafting table, furnace, blast furnace, smoker, campfire, stonecutter, smithing table, and brewing stand.
- Added buttons for querying the item in the main hand, querying the block under the crosshair, and viewing usage instructions. Crosshair queries can also be performed using `/cer target`.
- Added support for `/cer hand` and `/cer target` to look up crafting recipes for vanilla and CraftEngine items.

## 1.0.16

- Main-hand and crosshair queries now play separate success or failure sounds without overlapping with regular click, menu-open, or menu-close sounds.
- Reused `sounds.query-failure` when reaching the boundaries of category tabs or item lists, or when clicking an item with no available recipe to open. The failure sound plays only once per action.
- Fixed sound definitions such as `UI_BUTTON_CLICK-1-2` that include volume and pitch parameters. Standardized menu toggle sounds using `sounds.open-menu` and `sounds.close-menu`.
- Fixed an issue where multiple sounds could overlap during pagination. Separate sound settings are available for category switching, item pagination, and returning to the previous page.
- The crafting station category page now follows the category tab layout, supports pagination, and respects permission and hiding rules.
- Updated button icons, default title styles, and color schemes, with corresponding updates to Chinese and English text.
- Missing configuration entries are now automatically added to existing `config.yml` files and built-in Chinese and English language files, while preserving existing settings.
- Resource pack language loading and search index construction are now handled asynchronously. Item names are loaded in batches to reduce processing spikes during startup.
- Added search support for item IDs, names, translation keys, Chinese Pinyin, and Pinyin initials. Resource pack language files are now read to support searching by translated item names.

## 1.0.14

- Added experimental Folia support. The temporary OP button action is disabled when running on Folia.

## 1.0.8

- Added support for custom category ordering, visibility permissions, and hiding rules. Set `hidden-items` to `'*'` to hide all direct items within a category, or use `hidden-categories` to hide categories along with their category buttons.
- Added custom buttons with support for actions such as playing sounds, closing menus, applying delays, and executing player or console commands.
- Added Chinese and English language files, allowing titles, buttons, tooltips, and notification messages to be customized.
- Added built-in background and button assets, which are automatically installed into CraftEngine on first startup. Once the installation marker is in place, assets will not be reinstalled if the resource directory is renamed. Local copies are only used to fill in missing files and will not overwrite existing files.
