<p align="center">
  <img src="https://raw.githubusercontent.com/che11111/CraftEngineRecipe/main/img/CraftEngineRecipe.png" alt="CraftEngineRecipe Logo" width="128">
</p>
<h1 align="center">CraftEngineRecipe</h1>

<p align="center">An item and recipe browser for CraftEngine, with category browsing, pinyin search, and recipe-usage lookup. CER is not only a recipe book; it can also serve as a complete catalog of CraftEngine items.</p>

> Version 1.2.0-alpha6 may still be unstable. Please use a version published in Releases first.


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
- **Optional recipe extensions**: Farmer's Delight, Trail & Tales Delight, Kaleidoscope Cookery, CustomCrops, Slimefun, and private source adapters ship as separate JARs under `plugins/CraftEngineRecipe/extensions/`, so the core plugin does not need to be rebuilt. Manage their enabled state through `/cer manage integrations`.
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


## Usage Statistics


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
