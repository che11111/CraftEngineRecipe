<p align="center">
  <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/CraftEngineRecipe.png" alt="CraftEngineRecipe Logo" width="128">
</p>

<h1 align="center">CraftEngineRecipe</h1>

<p align="center">An item and recipe browser for CraftEngine, with category browsing, pinyin search, and recipe-usage lookup. CER is not only a recipe book; it can also serve as a complete catalog of CraftEngine items.</p>

> Version 1.2.0-alpha5 may still be unstable. Please use a version published in Releases first.


<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21--1.21.11%20%2F%2026.1.2%20%2F%2026.2%20%2F%2026.3-3fb950" alt="Minecraft 1.21-1.21.11 / 26.1.2 / 26.2 / 26.3">
  <a href="https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/requirements/"><img src="https://img.shields.io/badge/CraftEngine-API_26.8.1%20%2F%20Extensions_26.9.2+-5865F2" alt="CraftEngine 26.8.1 compile-time API; bundled source extensions require 26.9.2+"></a>
  <img src="https://img.shields.io/badge/Java-21%20%2F%2025-orange" alt="Java 21 / 25">
  <img src="https://img.shields.io/badge/Paper-supported-blue" alt="Paper supported">
  <a href="https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/requirements/#folia-support"><img src="https://img.shields.io/badge/Folia-experimental-blueviolet" alt="Experimental Folia support; see the Wiki for details"></a>
</p>

<p align="center">
  <a href="https://github.com/che11111/CraftEngineRecipe/blob/main/README-zh.md">简体中文</a> · <a href="https://che11111.github.io/CraftEngineRecipe-wiki/docs/intro/">User Wiki</a> · <a href="#quick-start">Quick Start</a> · <a href="https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/troubleshooting/">FAQ</a>
</p>

## Demo

<table>
  <tr>
    <td align="center"><strong>Menu Showcase</strong><br><small>Item-type layouts and various workstation layouts</small></td>
    <td align="center"><strong>Feature Showcase</strong><br><small>Held-item recipes, targeted-block recipes, and search</small></td>
  </tr>
  <tr>
    <td align="center">
      <img src="https://github.com/che11111/CraftEngineRecipe/blob/main/img/Menu_Display.gif?raw=true" alt="Menu Showcase: item-type layouts and various workstation layouts" width="100%">
    </td>
    <td align="center">
      <img src="https://github.com/che11111/CraftEngineRecipe/blob/main/img/Feature_Display.gif?raw=true" alt="Feature Showcase: held-item recipes, targeted-block recipes, and search" width="100%">
    </td>
  </tr>
</table>

## Menu Interface Styles

CER includes five main menu texture styles. Players can switch between the styles enabled on the server.

<table>
  <thead>
    <tr>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/menu-styles/menu-style-cute.png" alt="CER Cute Style Interface" width="100%">
        <br><small>CER Cute Style Interface</small>
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/menu-styles/menu-style-rough.png" alt="CER Rough Style Interface" width="100%">
        <br><small>CER Rough Style Interface</small>
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/menu-styles/menu-style-vanilla.png" alt="CER Vanilla Style Interface" width="100%">
        <br><small>CER Vanilla Style Interface</small>
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/menu-styles/menu-style-map.png" alt="CER Map Style Interface" width="100%">
        <br><small>CER Map Style Interface</small>
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/menu-styles/menu-style-wood.png" alt="CER Wood Style Interface" width="100%">
        <br><small>CER Wood Style Interface</small>
      </td>
    </tr>
  </thead>
</table>

The `CER Cute Style Interface` is the default page.

## Special Integration Textures

Only a selection is shown here. For more CER interface textures, visit the [Interface Gallery](https://che11111.github.io/CraftEngineRecipe-wiki/docs/gallery/).

<table>
  <thead>
    <tr>
      <th width="20%" align="center">Farmer's Delight · Skillet</th>
      <th width="20%" align="center">CustomCrops · Planter</th>
      <th width="20%" align="center">Kaleidoscope Cookery · Shawarma Grill</th>
      <th width="20%" align="center">Kaleidoscope Cookery · Millstone</th>
      <th width="20%" align="center">Kaleidoscope Cookery · Teapot</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/integration-textures/farmers-delight-skillet.png" alt="Farmer's Delight skillet recipe interface" width="100%">
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/integration-textures/custom-crops-planter.png" alt="CustomCrops planter recipe interface" width="100%">
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/integration-textures/kaleidoscope-shawarma-grill.png" alt="Kaleidoscope Cookery shawarma grill recipe interface" width="100%">
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/integration-textures/kaleidoscope-millstone.png" alt="Kaleidoscope Cookery millstone recipe interface" width="100%">
      </td>
      <td width="20%" align="center">
        <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/integration-textures/kaleidoscope-teapot.png" alt="Kaleidoscope Cookery teapot recipe interface" width="100%">
      </td>
    </tr>
  </tbody>
</table>

## Features

- **Ready to use**: automatically installs CraftEngine resources and multiple menu styles, with item-type and workstation browsing.
- **Two-way recipe lookup**: left-click to see how an item is crafted, and right-click to see which recipes use it; supports main-hand, targeted-block, search, and inventory-craftable queries.
- **Fast search**: search by item ID, name, translation key, Chinese pinyin, or pinyin initials.
- **In-game management**: use `/cer manage` to edit categories, visibility permissions, hiding rules, ordering, workstation order, custom buttons, and menu-pack availability, including blank style previews and moving entries between applied and unapplied configurations.
- **Unified recipe index**: vanilla, CraftEngine, and supported integration recipes can be exported under `recipes/` and browsed together, with automatic reload after file edits; other plugins can also connect through the CER Recipe API.
- **Optional recipe extensions**: Farmer's Delight, Trail & Tales Delight, Kaleidoscope Cookery, CustomCrops, and private source adapters ship as separate JARs under `plugins/CraftEngineRecipe/extensions/`, so the core plugin does not need to be rebuilt. Manage their enabled state through `/cer manage integrations`.
- **Main configuration management**: open `config.yml` from `/cer manage` to edit data sources, search limits, hotkeys, and reload behavior.
- **Automatic and per-player localization**: CER ships English, Simplified Chinese, Traditional Chinese, Japanese, Korean, German, French, Spanish, and Russian. The server language is detected automatically, and players can choose any of the nine languages in Personalization.
- **Personalization and resume**: players can choose a menu style, landing page, and reopen behavior; preferences and browsing sessions are stored together in `player-preferences.db`.

## Specially Integrated Plugins or Content

| Logo | Plugin or content | CER integration |
| :---: | --- | --- |
| <a href="https://github.com/Xiao-MoMi/craft-engine"><img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/compatible-plugin-logos/craftengine.png" alt="CraftEngine" width="64"></a> | [CraftEngine](https://github.com/Xiao-MoMi/craft-engine) | The core item and recipe source for CER. It reads available CraftEngine recipe types and provides item, result, and usage indexes; required dependency. |
| <a href="https://github.com/IOVEYOUMC0/Farmersdelight-Plugin"><img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/compatible-plugin-logos/farmersdelight.png" alt="Farmer's Delight" width="72"></a> | [Farmer's Delight](https://github.com/IOVEYOUMC0/Farmersdelight-Plugin) | Imports cooking-pot, cutting-board, skillet, and special recipes, and supports automatic export to CER recipe files. The skillet page uses the dedicated `cer_fd_gui` texture. When Kaleidoscope Cookery is also enabled, cooking-pot recipes are projected into the stockpot as separate entries. |
| <a href="https://github.com/Nicoppara/KaleidoscopeCookery_Plugin"><img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/compatible-plugin-logos/kaleidoscope-cookery.png" alt="Kaleidoscope Cookery" width="64"></a> | [Kaleidoscope Cookery](https://github.com/Nicoppara/KaleidoscopeCookery_Plugin) | Imports recipes for the wok, chopping board, millstone, shawarma grill, stockpot, steamer, teapot, and other appliances. Each appliance page uses its corresponding dedicated `cer_kc_gui` texture. |
| <a href="https://github.com/Xiao-MoMi/Custom-Crops"><img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/compatible-plugin-logos/customcrops.png" alt="CustomCrops" width="64"></a> | [CustomCrops](https://github.com/Xiao-MoMi/Custom-Crops) | Generates planter crop pages with information such as seeds, products, seasons, water, fertilizer, sprinklers, greenhouses, and scarecrows. Planter pages use the dedicated `cer_ccrops_gui` texture. |
| <a href="https://github.com/che11111/WoodworkingSaw"><img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/compatible-plugin-logos/woodworkingsaw.png" alt="WoodworkingSaw" width="64"></a> | [WoodworkingSaw](https://github.com/che11111/WoodworkingSaw) | Publishes `transformations.yml` transformation rules directly to recipe pages through the CER Recipe API. CER provides the shared `cer_api_gui` interface textures for API recipes. |


> CER provides dedicated recipe interface textures for the skillet, Kaleidoscope Cookery appliances, CustomCrops planter pages, and API recipes.

## Requirements

Paper **1.21–1.21.11** uses Java **21**; Paper / Folia **26.1.2 / 26.2 / 26.3** uses Java **25**. A server-compatible installation of **CraftEngine** is also required.

The core is compiled against CraftEngine **26.8.1** API. The bundled `craftengine` and `craftengine-cultivation` source extensions require CraftEngine **26.9.2 or newer**. If you only use the core and manually configured recipes, you can continue using the compatible 26.8.1 API; upgrade to 26.9.2+ when you need the bundled CraftEngine source exporters.

## Common Commands

### Player Commands

| Command | Purpose |
| --- | --- |
| `/cer` | Open the main menu; `Shift+F` can be enabled in config |
| `/cer craft` | Open the workstation browser directly |
| `/cer items` | Open the item-type browser directly |
| `/cer search` | Search for items |
| `/cer hand` | View the crafting recipe for the vanilla or CraftEngine item in your main hand, respecting configured category restrictions |
| `/cer target` | View the crafting recipe for the vanilla or CraftEngine block under your crosshair, respecting configured category restrictions |
| `/cer open <UI pack>` | Open the menu using the specified enabled UI style |

### Administrator Commands

| Command | Purpose |
| --- | --- |
| `/cer manage` | Open the management home page |
| `/cer manage applied` | Manage applied category namespaces |
| `/cer manage unapplied` | Review, edit, and apply entries from `categories-unapplied.yml` |
| `/cer manage work-station` | Manage workstation order and presentation |
| `/cer manage integrations` | Enable or disable integrations and category presets |
| `/cer manage menu-packs` | Open the menu-pack management interface to enable, disable, and preview installed packs |
| `/cer manage menu-packs enable <pack\|all>` | Enable one style or every `cer_menu_*` |
| `/cer manage menu-packs disable <pack>` | Disable a non-default style |
| `/cer manage menu-packs default <pack>` | Set the default style used by `/cer` and Shift+F |
| `/cer reload all` | Fully reload CER and perform source re-exports allowed by the configuration |
| `/cer reload config` | Reload plugin settings, language, menus, and extensions without rebuilding the recipe index |
| `/cer reload recipe` | Rescan `recipes/` and rebuild the recipe-file index |
| `/cer export <source-id\|all>` | Re-read a specific extension source and replace its data under `recipes/`; for example, `minecraft_cultivation` or `all` |
| `/cer debug recipes` | Save every recipe currently registered on the server to a local JSON diagnostic file |
| `/cer debug status` | Show environment, data version, memory, extensions, and recipe-source status |
| `/cer debug sources` | Show each extension source's version, mode, JAR/files, and failure state |
| `/cer debug integrity` | Check duplicate recipe IDs, result/usage catalog references, and source failures |
| `/cer debug performance` | Show plugin operation timings, menu session/click counts, and server TPS/MSPT |
| `/cer debug performance reset` | Reset the plugin timing window before reproducing a problem |
| `/cer debug report` | Export a consolidated diagnostic JSON report under the plugin `debug/` folder |

The in-game configuration editor determines the required reload scope automatically: ordinary plugin settings use a config-only reload, while recipe-source or recipe-book enablement changes additionally rebuild only the recipe index.

Source enablement is stored in `integrations.yml` under `integrations.<source-id>.mode`, and the management interface displays and modifies that same state. Legacy `config.yml` switches `sources.craftengine`, `sources.minecraft-cultivation`, and `sources.craftengine-cultivation` migrate automatically on upgrade; existing explicit choices in `integrations.yml` are preserved.

Debug commands can also be run from the console. The administrator permission is `craftenginerecipe.admin`, which OPs have by default.

## Configuration Guide

[Category Management](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/categories/) · [Commands and Interactions](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/commands/) · [Recipe Browsing and Search](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/search/) · [Menu Customization](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/menus/) · [Plugin Integrations](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/integrations/) · [Extension Development](https://github.com/che11111/CraftEngineRecipe/blob/main/docs/extensions.md) · [Recipe API](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/api/) · [Troubleshooting](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/troubleshooting/) · [Updating](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/updating/) · [Changelog](https://che11111.github.io/CraftEngineRecipe-wiki/docs/guide/changelog/)


## Building

Run:

```bash
./build.sh
```

The script builds all four Minecraft targets and the independent extensions, and outputs:

```text
dist/CraftEngineRecipe-<version>-mc<target>.jar
dist/extensions/cer-ext-*.jar
```

For a single target, select one Maven profile: `mc-1.21-1.21.11`, `mc-26.1`, `mc-26.2`, or `mc-26.3`.

## Extension Installation

Extensions follow the project convention `<CER base version>.<extension revision>`: `1.2.0.0` is the first release based on CER `1.2.0`, and `1.2.0.1` is an independent update to that extension. Each extension increments its fourth part independently; other extensions can keep their current versions.

- **Bundled source extensions**: `cer-ext-craftengine_v<version>.jar`, `cer-ext-craftengine-cultivation_v<version>.jar`, and `cer-ext-minecraft-cultivation_v<version>.jar` are embedded in the core JAR. They are installed automatically only when `plugins/CraftEngineRecipe/extensions/` is created for the first time. Vanilla cultivation data is bundled in the extension and no longer requires extraction from server `lib/*.jar` files; vanilla recipes and names in all nine languages are exported by the CraftEngine source.

## Quick Start

1. Install compatible versions of CraftEngine and CraftEngineRecipe. Place the core JAR under `plugins/`. On the first run, CER creates `plugins/CraftEngineRecipe/extensions/` and installs its three bundled versioned extensions. Place any required optional extensions in that directory, then fully stop and start the server. Do not use `/reload` or plugin-manager hot reloading.

2. As an administrator, run `/cer manage integrations` to enable CER's special integrations for other plugins or resource packs (for example, Farmer's Delight and Kaleidoscope Cookery; see the integration list in this README).

3. As an administrator, run `/cer manage` to adjust categories, ordering, and hiding rules in game. (CER uses a whitelist model: recipes become visible only after an administrator configures them on this page.)

4. Players can run `/cer` to open item categories. Administrators can opt in to the `Shift+F` shortcut in config. Players can also use `/cer items`, `/cer craft`, or `/cer search` to open a specific page directly.

## Configuration Layout

```text
plugins/CraftEngineRecipe/
├── extensions/                        # Created on the first run; never repaired automatically once it exists
│   ├── cer-ext-craftengine_v<version>.jar        # Installed by the core JAR on first run
│   ├── cer-ext-craftengine-cultivation_v<version>.jar
│   ├── cer-ext-minecraft-cultivation_v<version>.jar    # Installed by the core JAR on first run
│   ├── cer-ext-farmersdelight_v<version>.jar
│   ├── cer-ext-farmersdelightpro_v<version>.jar
│   ├── cer-ext-trailtalesdelight_v<version>.jar
│   ├── cer-ext-kaleidoscope_v<version>.jar
│   ├── cer-ext-customcrops_v<version>.jar
│   └── cer-ext-private-alchemy_v<version>.jar
├── extensions-data/                   # Extension data, source-directory ownership, and version markers
├── config.yml                         # Main settings: menus, search, hotkeys, updates, and browser defaults
├── resources/cer_menu_*/lang/         # Per-menu-pack text overrides for all nine languages
├── integrations.yml                   # CER special integrations, export policies, and category presets
├── player-preferences.db              # SQLite: player personalization and browsing sessions
├── navigation/                        # Active menu configuration
│   ├── categories.yml                 # Applied categories, permissions, hiding rules, and buttons
│   ├── categories-unapplied.yml       # Detected categories and buttons not yet applied
│   └── workstations.yml               # Workstation order and page-specific custom buttons
├── example/                           # Example templates; not loaded as live configuration
│   ├── navigation/
│   │   └── categories-example.yml     # Syntax example for categories.yml
│   └── recipes/
│       └── recipes-example.yml        # Custom recipe file format example
├── lang/                              # Language files
│   └── integrations/
│       ├── craftengine/{<locale>}.yml           # CraftEngine workstation names
│       ├── farmersdelight/{<locale>}.yml        # Farmer's Delight titles, conditions, and recipe notes
│       ├── kaleidoscope/{<locale>}.yml          # Kaleidoscope appliance, processing, and quality text
│       ├── customcrops/{<locale>}.yml           # CustomCrops planter, season, environment, and fertilizer text
│       ├── cultivation/{<locale>}.yml           # Cultivation stations, seeds, substrates, and planting notes
│       ├── minecraft/{<locale>}.yml             # Vanilla workstation display names
│       └── private_alchemy/{<locale>}.yml       # Private source template text
├── recipes/                           # Custom and exported recipes loaded by CER
└── resources/                         # Local copies of core and extension resources merged into CraftEngine packs
```

Each managed resource directory contains `.cer-resource-state.yml`, recording its owner JAR version and file hashes. Normal restarts preserve local edits; upgrades only replace files that still match the previous bundled version and remove obsolete files after confirming they were not modified. The resulting `CraftEngine/resources/CraftEngineRecipe/subpacks/` contains both the core menu packs and extension-declared dedicated texture packs.

Language files declared through an extension's `language-source` are installed under `lang/integrations/<language-source>/<locale>.yml`; extensions sharing the same language source share that on-disk text. Runtime always reads the on-disk copy. Upgrades only add missing keys without overwriting edits made by players or server owners. Extension-generated titles, notes, conditions, and parameterized text are resolved using the opening player's language.

Each `cer_menu_*` menu pack uses complete layout files under `menu/` to declare the pages it handles. File names are arbitrary; CER reads only each file's `pages` declaration and performs no inheritance or merging:

```text
cer_menu_cute/
├── pack.yml                           # CraftEngine resource-pack metadata
├── menu/
│   ├── browse.yml                     # Item-category and workstation browser layouts
│   └── utility.yml                    # Management, unapplied, and craftable-page layouts
├── configuration/gui.yml              # Title-image font height, baseline, and texture reference
└── resourcepack/
    └── assets/cer_cute/textures/font/gui/cer_main.png  # Menu title texture
```

The supported language IDs are `en_US`, `zh_CN`, `zh_TW`, `ja_JP`, `ko_KR`, `de_DE`, `fr_FR`, `es_ES`, and `ru_RU`. The plugin interface, dialogs, status messages, menu labels, vanilla item names, and resource-pack-backed names follow each player's selected language. CraftEngine item names are resolved from the item definition's translation key in the corresponding CraftEngine locale data. Bundled vanilla recipe files are language-neutral: workstation titles are localized at runtime from stable IDs, and official client translations for all nine languages are bundled.

Item names fall back in this order: player language, English, then a readable name derived from the item ID. Raw `item.*` and `block.*` translation keys are never shown directly to players. Vanilla recipe names are read from the CraftEngine-generated resource pack in all nine supported languages; vanilla cultivation data remains version-specific.

## Usage Statistics

[View usage statistics on bStats](https://bstats.org/plugin/bukkit/CraftEngineRecipe/34772).

[![bStats](https://bstats.org/signatures/bukkit/CraftEngineRecipe.svg)](https://bstats.org/plugin/bukkit/CraftEngineRecipe/34772)

## License

The source code of this project is open source under the **GNU General Public License v3.0 (GPL-3.0)**.

Texture files in this project are licensed separately: they are authorized **only for use by the CraftEngineRecipe (CER) plugin**. Without explicit permission, other plugins may not copy, modify, distribute, or reuse the texture files from this project.

## Sponsorship and Support

If this project helps you, you can support development through Ko-fi or Afdian. Sponsors can request plugin installation, configuration, and troubleshooting assistance.

<p align="center">
  <a href='https://ko-fi.com/J5C529ZWWL' target='_blank'><img height='36' style='border:0px;height:36px;' src='https://storage.ko-fi.com/cdn/kofi6.png?v=6' border='0' alt='Buy Me a Coffee at ko-fi.com' /></a>
  <a href='https://afdian.com/a/sss000' target='_blank'><img height='36' style='border:0px;height:36px;' src='https://img.shields.io/badge/Afdian-Support-946CE6?style=for-the-badge&logo=afdian&logoColor=white' border='0' alt='Support on Afdian' /></a>
</p>

## Credits

Thank you to HuiDu_OwO for creating the GUI textures for the `cer_menu_cute` layout free of charge.

Thank you to SnowCutieOwO for creating the GUI textures for the `cer_menu_map` and `cer_menu_wood` layouts.

Thank you to nsoer for providing CEGUI-1.0.0.jar and authorizing the use of portions of the `cer_menu_rough` texture assets.

Thank you to ChatGPT Astra for its help, and especially to DeepSeek, whose outage on October 15 resulted in a CNY 160 credit for me.
