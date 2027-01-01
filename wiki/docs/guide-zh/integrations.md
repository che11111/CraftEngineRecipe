---
title: 插件适配
sidebar_label: 支持的插件
---

import useBaseUrl from '@docusaurus/useBaseUrl';

先按下表找到插件的**来源 ID**，再按[扩展安装与管理](./extensions.md)安装对应 JAR。配方变更后，用 `/cer export <来源 ID>` [重新导出](./recipe-data.md)。CER 负责展示，合成、掉落和交易仍由来源插件处理。

箱子商店的挂单筛选、生电机器的产物配置、森罗物语的模块工作站和其他来源的使用方法，见[各来源配置与配方](./source-options.md)。

## 适配插件与来源 ID

首次安装时使用下表中的默认模式。更新扩展会保留 `integration.yml` 中已有的 `mode`。`ask` 需要管理员在 `/cer manage integrations` 中确认，`enabled` 在依赖满足后即可使用。

| 图标 | 插件与来源 ID | 默认模式 | 展示内容与依赖 |
| :---: | --- | --- | --- |
| <img src={useBaseUrl('/img/compatible-plugin-logos/craftengine.png')} alt="CraftEngine" width="48" /> | [CraftEngine](https://github.com/Xiao-MoMi/craft-engine)<br />`craftengine` | `enabled` | 必需前置。内置扩展要求 CraftEngine 26.9.2 及以上，读取 CE 注册的配方和它提供的原版配方。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/farmersdelight.png')} alt="Farmer's Delight" width="48" /> | [农夫乐事（Farmer's Delight）](https://github.com/IOVEYOUMC0/Farmersdelight-Plugin)<br />`farmersdelight` | `ask` | 烹饪锅、砧板、煎锅与附属配方。需要 FarmersDelight 1.0.3 及以上。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/farmersdelightpro.png')} alt="Farmer's Delight Pro" width="48" /> | [农夫乐事 Pro（Farmer's Delight Pro）](https://github.com/Nodemc-developing/Farmersdelight-Plugin-Pro)<br />`farmersdelightpro` | `ask` | 包含 Pro 专用烹饪锅组。需要 Farmersdelight-Plugin-Pro 1.2.9 及以上，与原版二选一。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/trailtalesdelight.png')} alt="Trail &amp; Tales Delight" width="48" /> | [樱途旅事（Trail & Tales Delight）](https://github.com/che11111/TrailTalesDelight)<br />`trailandtalesdelight` | `ask` | 独立的陶锅配方。需要 TrailTalesDelight 1.0.6 及以上和原版 FarmersDelight 1.0.3 及以上。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/kaleidoscope-cookery.png')} alt="Kaleidoscope Cookery" width="48" /> | [森罗物语（Kaleidoscope Cookery）](https://github.com/Nicoppara/KaleidoscopeCookery_Plugin)<br />`kaleidoscope` | `ask` | 厨房模块的定量、比例配方和附属模块工作站。需要 CER `>=1.2.0-alpha11`、KaleidoscopeLib `>=1.7.6` 及配套的 `KaleidoscopeCookeryModule` 和内容包。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/customcrops.png')} alt="CustomCrops" width="48" /> | [星露谷种植（CustomCrops）](https://github.com/Xiao-MoMi/Custom-Crops)<br />`customcrops` | `ask` | 种植盆、作物、肥料和浇水壶。需要 CustomCrops 3.6.58 及以上。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/customfishing.png')} alt="CustomFishing" width="48" /> | [星露谷钓鱼（CustomFishing）](https://github.com/Xiao-MoMi/Custom-Fishing)<br />`customfishing` | `ask` | 鱼获池、分层条件和权重。支持 CustomFishing 2.3.20 起的 2.x 版本。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/craftorithm.webp')} alt="Craftorithm" width="48" /> | [Craftorithm](https://github.com/YufiriaMazenta/Craftorithm)<br />`craftorithm` | `ask` | 合成、烧炼、锻造、酿造和铁砧等已注册配方。需要 Craftorithm `>=1.16.7.0-0`。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/quickshop-hikari.png')} alt="QuickShop-Hikari" width="48" /> | [箱子商店（QuickShop-Hikari）](https://github.com/QuickShop-Community/QuickShop-Hikari)<br />`quickshop_hikari` | `enabled` | 展示价格、数量和坐标。默认只收录无限商店向玩家出售的商品。需要 QuickShop-Hikari 6.3.0.4 及以上。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/slimefun.png')} alt="Slimefun" width="48" /> | [粘液科技（Slimefun）](https://github.com/Slimefun/Slimefun4)<br />`slimefun` | `ask` | 按配方类型归类物品和配方。标准物品材质需由服主另行提供。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/pylon.png')} alt="Pylon" width="48" /> | [索塔科技（Pylon）](https://github.com/pylonmc/pylon)<br />`pylon` | `ask` | 物品和流体配方。需要 Pylon `>=0.44.0-26.3` 和 Rebar `>=0.46.0-26.3`。 |
| - | [通用机械（Mekanized）](https://github.com/1robie/Mekanized)<br />`mekanized` | `ask` | 机器加工配方。适用于 Minecraft 26.3 和 26.4.1，需要 MachineEngine 0.2.0 及以上和 Mekanized 0.1.0 及以上。 |
| <img src={useBaseUrl('/img/compatible-plugin-logos/woodworkingsaw.png')} alt="WoodworkingSaw" width="48" /> | [WoodworkingSaw](https://github.com/che11111/WoodworkingSaw) | API | 通过 [Recipe API](./api.md) 发布 `transformations.yml` 中的锯台规则，无需单独安装来源扩展。 |

Pylon 和 Mekanized 的当前扩展都要求 CER `1.2.0-alpha15` 及以上。

## 其他来源

| 来源 ID | 安装方式 | 展示内容 |
| --- | --- | --- |
| `craftengine_cultivation` | 随 CER 提供 | CraftEngine 耕地、种植和树木生长，要求 CraftEngine 26.9.2 及以上 |
| `minecraft_cultivation` | 随 CER 提供 | 对应服务端版本的原版耕地和树木生长 |
| `craftengine_worldgen` | 另装，`ask` | CraftEngine 矿脉、野生植物、采集工具与掉落，要求 CraftEngine 26.9.2 及以上 |
| `minecraft_worldgen` | 另装，`enabled` | 已加载世界的原版矿脉、植被、生成条件和掉落 |
| `minecraft_fishing` | 另装，`enabled` | 原版钓鱼战利品表中的鱼获和条件，可独立于 CustomFishing 使用 |
| `minecraft_villager` | 另装，`enabled` | 村民职业、等级、交易和基础报价 |
| `redstone_machines` | 另装，`enabled` | 服主在 `extdata/redstone_machines/config.yml` 中配置的生电机器和产物 |

`craftengine`、`craftengine_cultivation` 和 `craftengine_worldgen` 按插件名 `CraftEngine`、启用状态和版本检查依赖，不限定主类名。`minecraft_cultivation` 的原版栽培数据随扩展提供，无需额外安装数据文件。

## Slimefun 物品材质

如果已经有粘液科技的配方，但图标显示为普通物品，请检查材质包。将适用于本服的材质包放入 `plugins/CraftEngine/merge/Slimefun.zip`。在 `plugins/CraftEngine/config.yml` 的现有列表中追加下方路径，保留原有资源包。

```yaml
resource-pack:
  merge-external-zip-files:
    - 'CraftEngine/merge/Slimefun.zip'
```

执行 `/ce reload all` 重新生成并分发资源包。缺少 ZIP 时扩展会提示警告，配方仍可导入。

## Minecraft 版本限制

- QuickShop-Hikari 和原版村民交易（`minecraft_villager`）扩展支持 1.21.7–1.21.11、26.1、26.1.2、26.2、26.3 和 26.4.1。使用 1.21 系列时，最低为 1.21.7。
- 原版自然生成和原版钓鱼扩展支持 1.21.11、26.3 和 26.4.1。

还需核对 [CER 主插件的运行要求](./requirements.md)，选择主插件和扩展都支持的版本。

更多设备配方和管理界面见[界面图库](../gallery-zh.md)。
