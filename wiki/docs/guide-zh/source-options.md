---
title: 各来源配置与配方
sidebar_label: 各来源配置与配方
---

先在[插件适配表](./integrations.md)核对依赖和来源 ID，再按[扩展安装与管理](./extensions.md)启用所需来源。下文的 `extdata/` 和 `recipes/` 均位于 `plugins/CraftEngineRecipe/`。首次安装带界面贴图的扩展后，执行 `/ce reload all` 并向玩家分发更新后的资源包。

修改 `integration.yml` 后，先运行 `/cer reload config`，等重载完成再导出。**重新导出会替换该来源的整个配方目录**，请先[备份手工修改](./recipe-data.md)。

## QuickShop-Hikari 箱子商店

执行 `/cer craft`，在「箱子商店」中选择「箱子商店·出售」，也可以从商品的获取方式进入。页面从左到右显示每笔价格、世界与方块坐标、交易物品及数量。商店收购的物品可从该物品的用途查找。

### 筛选挂单

在 `extdata/quickshop_hikari/integration.yml` 中设置筛选条件。每笔挂单必须同时符合所选的**交易方向**和**商店类型**。方向从商店的角度判断。默认只收录无限商店向玩家出售的商品。

```yaml
collect-selling: true         # 商店卖给玩家
collect-buying: false         # 商店向玩家收购
collect-official-shops: true  # QuickShop 标记为无限的商店
collect-player-shops: false   # 其余商店

icons:
  currency: minecraft:sunflower
  location: minecraft:map

workstations:
  official-selling: 箱子商店·出售
  official-buying: 箱子商店·收购
  player-selling: 箱子商店·出售
  player-buying: 箱子商店·收购
```

### 按工作站分组

- `icons.currency` 和 `icons.location` 分别是价格和位置图标，可填写原版或 CraftEngine 物品 ID。
- `workstations` 中的四类挂单可分别填写名称或工作站 ID，默认的出售和收购分别对应 `quickshop_hikari:selling` 和 `quickshop_hikari:buying`。相同目标会合并。若要把玩家商店出售的商品单列为「玩家集市」，保留 `collect-selling: true`，设置 `collect-player-shops: true` 和 `workstations.player-selling: 玩家集市`。
- 调整分组或筛选后，重载配置再执行 `/cer export quickshop_hikari`。只增删商店或改价时，直接执行导出命令。导出会跳过冻结、世界未加载或商品为空的商店。库存和余额以实际交易时为准。

## 生电机器

`cer-ext-redstone-machines` 首次加载时会生成 `extdata/redstone_machines/config.yml`，内含 15 台预设机器。每台机器对应一个工作站。下面只展示刷铁机这一项，在已有的 `machines` 下修改即可。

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

- 机器 ID 可使用小写英文字母、数字、下划线和连字符。将 `enabled` 设为 `false` 可停用单台机器。
- `icon` 是工作站的代表物品，`ui` 是 CraftEngine 图片 ID。`outputs` 按顺序列出 1～4 个不同的物品 ID，依次填入右上角的四个槽位（`6`、`7`、`15`、`16`）。这些物品以无原料的产物进入配方链。
- 预设名称、图标名称和配方标题跟随玩家或 CER Web 选择的语言。可编辑 `extdata/redstone_machines/lang/<语言>.yml` 中的 `station.<机器 ID>`，或像上例一样用 `name` 覆盖指定语言。单独填写一个自定义名称时，所有语言都会使用它。

保存后执行 `/cer export redstone_machines`。如需同步到[网站](./web.md)，等索引刷新后执行 `/cerweb export`。

## 森罗物语工作站

将 KaleidoscopeLib 放入 `plugins/`，配套的 `KaleidoscopeCookeryModule` 和附属模块放入 `plugins/KaleidoscopeLib/modules/`，对应内容包放入 `plugins/CraftEngine/resources/`。安装全套内容包时，建议在 CraftEngine 的 `config.yml` 中为 `block.serverside-blocks` 至少预留 `3072` 个槽位，保留原有方块状态缓存。

重启后用 `/kaleidoscope modules` 确认 `cookery` 已加载。在 `/cer manage integrations` 启用森罗物语，执行 `/cer export kaleidoscope`。增减模块或改动配方后，等模块就绪再导出。

| 已加载模块 | 工作站 |
| --- | --- |
| 厨房（必装） | 炒锅、高汤锅、蒸笼、砧板、石磨、沙威玛烤架、茶壶 |
| 烟火 | 穿串、烧烤架、榨油器 |
| 酒馆 | 雪克杯、压汁桶、发酵桶 |
| 世界名酒（另需酒馆） | 冰柜 |
| 下界 | 下界之星粉末 |

厨房工作站使用 `cer_kc_gui` 界面。炒锅和高汤锅区分定量和比例配方，显示每格的可选食材与基础份数。实际份数可能随烹饪品质变化。

默认沿用各模块的 `/ksrecipes` 浏览权限，厨房为 `kaleidoscopecookery.recipe.browse`。要单独开放 CER 中的浏览权限，先将[分类](./categories.md)设为玩家可见，再在 `extdata/kaleidoscope/integration.yml` 中设置 `require-browse-permission: false`，重载配置并导出。这个选项只影响该扩展导出的 CER 配方。

## 农夫乐事与 Pro

两种版本只安装一种。CER 按插件实际名称区分两者，即使 Pro 提供了 `FarmersDelight` 别名，也要使用 Pro 扩展。Pro 优先读取 `getCustomRecipeGroups()` 中的自定义烹饪锅组。

| 插件实际名称 | 扩展名（省略版本） | 界面资源包 | 配方目录 |
| --- | --- | --- | --- |
| `FarmersDelight` | `cer-ext-farmersdelight` | `cer_fd_gui` | `recipes/farmersdelight/` |
| `Farmersdelight-Plugin-Pro` | `cer-ext-farmersdelightpro` | `cer_fdpro_gui` | `recipes/farmersdelightpro/` |

## Pylon 索塔科技

按 Pylon 的依赖要求搭配 Rebar。Paper 26.3 上验证过两组版本，分别是 Pylon `0.47.0-26.3` 配 Rebar `0.49.0-26.3`，以及 Pylon `0.44.0-26.3` 配 Rebar `0.46.0-26.3`。更新扩展后，等 Rebar 加载完成，确认 Pylon 已启用，再用 `/cer export pylon` 刷新 `recipes/pylon/`。仅更换 JAR 会沿用已有导出。

冷凝分离器页面可列出三路产物，砂轮页面标注各产物的随机概率。冶炼炉等纯流体配方出现小数时，CER 会按同一倍率换算输入和输出，以整数毫桶（mB）显示，并在说明中标注倍率。

## Craftorithm 合成与加工

启用后，CER 从运行时注册表读取有序和无序合成、熔炉、高炉、烟熏炉、营火、切石、锻造升级和纹饰、酿造、铁砧配方。修改配方后等 Craftorithm 完成重载，再用 `/cer export craftorithm` 刷新 `recipes/craftorithm/`。

材料标签和物品组会展开为候选。铁砧页面列出各项用量和经验等级。锻造纹饰的实际产物取决于投入的盔甲与材料。CER 展示注册时的材料与基础产物，世界条件、脚本和产物处理器由 Craftorithm 在加工时执行。

## 粘液科技 Slimefun

CER 从 `getEnabledSlimefunItems()` 取得已启用物品，用 `getId()`、`getRecipeType()` 和 `getRecipe()` 读取物品 ID、配方类型和原料，再按 `RecipeType.getKey()` 分组。默认导出到 `recipes/slimefun/<类型>.yml`。导出时优先读取 `getRecipeOutput()`，缺失时尝试用注册物品本身作为产物。CER 会跳过 `slimefun:null`、无输入或无法取得有效产物的条目。玩家浏览需有 `slimefun.command.guide` 权限。

- 普通 3×3 页面使用 `cer_slimefun_gui:recipe_gui_3x3`。左侧的工作台模型占 2×2 区域（槽位 `9`、`10`、`18`、`19`），中央显示原料，右侧显示产物。
- 大型配方使用 `cer_slimefun_gui:recipe_gui_6x6`，可显示 36 个输入位置，产物在第六行第八列（槽位 `52`）。奇点构造机会合并重复原料，详情列出总需求。
- 配方页可从 `Slimefun.zip` 的 `assets/sf_rebuild/items/` 生成专用工作台模型，点击可查询工作台本身的配方。目录仍用 1×1 图标。对于物品模型，CER 优先沿用物品栈的 `item_model` 或 `custom_model_data`，缺失时依次查询 `plugins/Slimefun/item-models.yml` 和 `ItemTextureService`。标准物品贴图需单独[配置资源包](./integrations.md)。

## 鱼获

**原版钓鱼**可单独安装。在原版工作站中选择钓鱼竿（`minecraft_fishing:fishing`），查看生效的 `minecraft:gameplay/fishing` 战利品表中鱼、垃圾和宝藏的获取条件。加载新的钓鱼数据包后执行 `/cer export minecraft_fishing`。

**CustomFishing** 将所有鱼获池归入 `customfishing:fishing`。CER 结合运行时 `LootManager` 和 `loot-conditions.yml` 的 `conditions`、`list`、`sub-groups` 展开分支。`group_for_each` 中用 `&` 连接的分组必须全部匹配。页面列出鱼获池、条件、类型、分组和权重。群系、时间、鱼竿、鱼饵和动态权重仍由 CustomFishing 决定。

物品型鱼获按实际生成的物品栈确定[物品 ID](./addresses.md#item-id)。普通钻石与原版配方共用 `cer-item:minecraft/minecraft:diamond`，带 CraftEngine 身份的鱼获沿用 CE ID，带其他自定义数据的物品、实体和方块事件保留 CustomFishing ID。

## 地物与采集掉落

`craftengine_worldgen` 和 `minecraft_worldgen` 可以单独使用，也可以共用原版工作站中的草方块入口「原版·地物」（`minecraft_worldgen:natural_generation`）。配方保留各自来源和 ID。两个扩展均提供 `cer_minecraft_worldgen_gui:recipe_world` 背景。

从掉落物的获取方式或采集工具的用途也能打开页面。悬停地图查看生成条件，右侧依次显示生成的方块、采集工具和掉落物。剪刀或精准采集改变掉落时，页面按条件分开，物品说明标出可解析的数量、概率、时运加成及未解析规则提示。

- **CraftEngine** 读取已生效的自定义方块放置规则，如矿脉和野生植物。重载 CE 配置后执行 `/cer export craftengine_worldgen`。
- **原版** 读取已加载世界的生成器、群系、地物注册表以及当前数据包中的战利品表和谓词。支持矿脉、单方块地物和花草斑块，暂不覆盖地表规则、结构或插件自定义区块生成器。修改生成数据包并重启加载新规则后执行 `/cer export minecraft_worldgen`。

## 树木与村民交易

**树木**使用原版工作站中的橡木树苗入口（`minecraft:tree_growth`）。`minecraft_cultivation` 和 `craftengine_cultivation` 共用 `cer_vanilla_gui:recipe_tree` 页面，左侧显示树苗数量，中间轮换适用土壤，右侧是可能长成的方块，数量随树形变化。原版区分树种、单株和 2×2 种植。CraftEngine 从已注册树苗的生长目标读取可解析的树木特征。

**村民交易**使用 `cer-ext-minecraft-villager`，如有旧的 `cer-ext-villager-trades`，替换时请将其移出扩展目录。设置和语言文件位于 `extdata/minecraft_villager/`。用 `/cer export minecraft_villager` 刷新 `recipes/villager_trades/`。工作站 ID 是 `villager_trades:trading`，配方 ID 也使用 `villager_trades` 命名空间。
