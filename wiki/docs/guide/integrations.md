---
title: Plugin Integrations
sidebar_label: Supported plugins
---

import useBaseUrl from '@docusaurus/useBaseUrl';

Find your plugin’s **source ID** below, then [install the corresponding extension](./extensions.md). After changing recipes, [refresh the source](./recipe-data.md) with `/cer export <source-id>`. CER displays the results. The source plugin handles crafting, drops and transactions.

See [Source settings and recipes](./source-options.md) for shop filters, redstone machine outputs, Kaleidoscope Cookery workstations and details for other sources.

## Plugins and source IDs

The default mode applies on first installation. Updates preserve the existing `mode` in `integration.yml`. Confirm sources marked `ask` in `/cer manage integrations`. Sources marked `enabled` are available once their dependencies are ready.

| Logo | Plugin and source ID | Default | Content and dependencies |
| :---: | --- | --- | --- |
| <img src={useBaseUrl('/img/compatible-plugin-logos/craftengine.png')} alt="CraftEngine" width="48" /> | [CraftEngine](https://github.com/Xiao-MoMi/craft-engine)<br />`craftengine` | `enabled` | Required. The bundled source needs CraftEngine 26.9.2 or later and reads both custom and vanilla recipes exposed by CraftEngine. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/farmersdelight.png')} alt="Farmer's Delight" width="48" /> | [Farmer's Delight](https://github.com/IOVEYOUMC0/Farmersdelight-Plugin)<br />`farmersdelight` | `ask` | Cooking pot, cutting board, skillet and add-on recipes. Requires FarmersDelight 1.0.3 or later. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/farmersdelightpro.png')} alt="Farmer's Delight Pro" width="48" /> | [Farmer's Delight Pro](https://github.com/Nodemc-developing/Farmersdelight-Plugin-Pro)<br />`farmersdelightpro` | `ask` | Includes custom cooking-pot groups. Requires Farmersdelight-Plugin-Pro 1.2.9 or later. Choose either the original or Pro edition. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/trailtalesdelight.png')} alt="Trail &amp; Tales Delight" width="48" /> | [Trail & Tales Delight](https://github.com/che11111/TrailTalesDelight)<br />`trailandtalesdelight` | `ask` | Pottery cooking pot recipes. Requires TrailTalesDelight 1.0.6 or later and the original FarmersDelight 1.0.3 or later. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/kaleidoscope-cookery.png')} alt="Kaleidoscope Cookery" width="48" /> | [Kaleidoscope Cookery](https://github.com/Nicoppara/KaleidoscopeCookery_Plugin)<br />`kaleidoscope` | `ask` | Fixed and proportional recipes for the Cookery module and workstations from add-ons. Requires CER `>=1.2.0-alpha11`, KaleidoscopeLib `>=1.7.6`, the matching `KaleidoscopeCookeryModule` and its content packs. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/customcrops.png')} alt="CustomCrops" width="48" /> | [CustomCrops](https://github.com/Xiao-MoMi/Custom-Crops)<br />`customcrops` | `ask` | Pots, crops, fertilizers and watering cans. Requires CustomCrops 3.6.58 or later. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/customfishing.png')} alt="CustomFishing" width="48" /> | [CustomFishing](https://github.com/Xiao-MoMi/Custom-Fishing)<br />`customfishing` | `ask` | Loot pools, nested conditions and weights. Supports CustomFishing 2.x starting with 2.3.20. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/craftorithm.webp')} alt="Craftorithm" width="48" /> | [Craftorithm](https://github.com/YufiriaMazenta/Craftorithm)<br />`craftorithm` | `ask` | Registered crafting, smelting, smithing, brewing and anvil recipes. Requires Craftorithm `>=1.16.7.0-0`. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/quickshop-hikari.png')} alt="QuickShop-Hikari" width="48" /> | [QuickShop-Hikari](https://github.com/QuickShop-Community/QuickShop-Hikari)<br />`quickshop_hikari` | `enabled` | Prices, quantities and coordinates. By default, only items sold by unlimited shops appear. Requires QuickShop-Hikari 6.3.0.4 or later. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/slimefun.png')} alt="Slimefun" width="48" /> | [Slimefun](https://github.com/Slimefun/Slimefun4)<br />`slimefun` | `ask` | Items and recipes grouped by recipe type. Supply the standard item textures separately. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/pylon.png')} alt="Pylon" width="48" /> | [Pylon](https://github.com/pylonmc/pylon)<br />`pylon` | `ask` | Item and fluid recipes. Requires Pylon `>=0.44.0-26.3` and Rebar `>=0.46.0-26.3`. |
| - | [Mekanized](https://github.com/1robie/Mekanized)<br />`mekanized` | `ask` | Machine processing recipes on Minecraft 26.3 and 26.4.1. Requires MachineEngine 0.2.0 or later and Mekanized 0.1.0 or later. |
| <img src={useBaseUrl('/img/compatible-plugin-logos/woodworkingsaw.png')} alt="WoodworkingSaw" width="48" /> | [WoodworkingSaw](https://github.com/che11111/WoodworkingSaw) | API | Publishes saw-table rules from `transformations.yml` through the [Recipe API](./api.md). No separate source extension is needed. |

The current Pylon and Mekanized extensions both require CER `1.2.0-alpha15` or later.

## Other sources

| Source ID | Installation | Content |
| --- | --- | --- |
| `craftengine_cultivation` | Bundled | CraftEngine farmland, planting and tree growth. Requires CraftEngine 26.9.2 or later. |
| `minecraft_cultivation` | Bundled | Vanilla farmland and tree growth for your Minecraft version |
| `craftengine_worldgen` | Optional, `ask` | CraftEngine ores, wild plants, harvest tools and drops. Requires CraftEngine 26.9.2 or later. |
| `minecraft_worldgen` | Optional, `enabled` | Vanilla ores, vegetation, placement conditions and drops in loaded worlds |
| `minecraft_fishing` | Optional, `enabled` | Catches and conditions from vanilla fishing loot tables. Works independently of CustomFishing. |
| `minecraft_villager` | Optional, `enabled` | Villager professions, levels, trades and base prices |
| `redstone_machines` | Optional, `enabled` | Farms, machines and outputs defined in `extdata/redstone_machines/config.yml` |

The `craftengine`, `craftengine_cultivation` and `craftengine_worldgen` sources check the plugin name `CraftEngine`, its enabled state and version. They accept different main class names. The `minecraft_cultivation` extension includes its own vanilla cultivation data.

## Slimefun item textures

If Slimefun recipes appear with vanilla icons, check the resource pack. Place the pack for your server at `plugins/CraftEngine/merge/Slimefun.zip`. Append the path below to the existing list in `plugins/CraftEngine/config.yml` and keep your other packs.

```yaml
resource-pack:
  merge-external-zip-files:
    - 'CraftEngine/merge/Slimefun.zip'
```

Run `/ce reload all` to rebuild and distribute the pack. If the ZIP is missing, the extension logs a warning and continues importing recipes.

## Minecraft version limits

- The QuickShop-Hikari and vanilla villager trade (`minecraft_villager`) extensions list 1.21.7–1.21.11, 26.1, 26.1.2, 26.2, 26.3 and 26.4.1. For the 1.21 series, the minimum is 1.21.7.
- The vanilla world generation and fishing extensions support 1.21.11, 26.3 and 26.4.1.

Check the [CER server requirements](./requirements.md) as well. Choose a version supported by both the main plugin and the extension.

See the [screenshot gallery](../gallery.md) for device recipes and management screens.
