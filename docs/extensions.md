# CraftEngineRecipe 配方来源扩展

CER 核心负责配方索引、搜索、分类、GUI 和资源包；需要访问其他插件或私有数据模型时，可通过扩展 JAR 提供来源适配器。扩展与核心分开发布，来源插件 API 变化时不需要重新发布整个 CER。

每个扩展的 `extdata/<扩展 ID>/integration.yml` 保存 `mode`、来源选项和分类预设状态，管理页直接读写这些文件。

## 扩展版本约定

扩展采用四段版本号 `<CER 基准版本>.<扩展修订号>`。前三段表示发布时对应的 CER 基准版本，第四段从 `0` 开始，由各扩展独立递增：

| 扩展版本 | 含义 |
| --- | --- |
| `1.2.0.0` | 以 CER `1.2.0` 为基准的扩展第一版 |
| `1.2.0.1` | 同一基准下，该扩展单独更新一次 |
| `1.2.0.2` | 该扩展再次更新 |

例如，农夫乐事扩展可以发布为 `cer-ext-farmersdelight_v1.2.0.1.jar`，其他扩展继续使用 `1.2.0.0`。修订一个扩展不要求同时更新其余扩展或 CER 核心。

这是一项项目发布约定，不属于标准三段式 SemVer，也不强制扩展版本的前三段与正在运行的核心版本完全相同。实际兼容范围由 `extension.yml` 的 `requires-cer` 声明；CER 更新到 `1.2.1` 后，只要原扩展仍兼容且满足声明，就可以继续使用，无需仅为对齐编号重新发布。

森罗物语扩展因增加公共 API 聚合读取、Trail & Tales Delight 因改为询问后启用、农夫乐事扩展因增加森罗高汤锅投影、Slimefun 扩展因改用运行时模型编号并精简内置资源而分别更新为 `1.2.0.1`。核心升级到 `1.2.0-alpha10` 时，这些版本的 `requires-cer: ">=1.2.0-alpha5"` 保持不变。森罗物语扩展从 `1.2.0.4` 起需要 CER `1.2.0-alpha11` 或更高版本。版本命名约定不会自动提高最低核心要求。

从原来的 `1.2.0` 文件迁移时，请用新的 `1.2.0.0` JAR 替换旧文件，每个扩展只保留一个版本，然后完整重启。版本比较将省略的末尾零视为相同，即 `1.2.0` 与 `1.2.0.0` 等价；不要依赖同时保留两份文件来完成这次命名迁移。已有扩展目录不会因替换核心 JAR 而自动更新。

## 安装结构

```text
plugins/CraftEngineRecipe/
├── extensions/
│   ├── cer-ext-craftengine_v<版本>.jar        # 首次运行时由主插件释放
│   ├── cer-ext-craftengine-cultivation_v<版本>.jar
│   ├── cer-ext-craftengine-worldgen_v<版本>.jar   # 可选，自然生成
│   ├── cer-ext-minecraft-worldgen_v<版本>.jar     # 可选，原版自然生成
│   ├── cer-ext-minecraft-fishing_v<版本>.jar       # 可选，原版鱼获
│   ├── cer-ext-minecraft-villager_v<版本>.jar      # 可选，原版村民交易
│   ├── cer-ext-minecraft-cultivation_v<版本>.jar
│   ├── cer-ext-farmersdelight_v<版本>.jar
│   ├── cer-ext-farmersdelightpro_v<版本>.jar
│   ├── cer-ext-trailtalesdelight_v<版本>.jar
│   ├── cer-ext-kaleidoscope_v<版本>.jar
│   ├── cer-ext-customcrops_v<版本>.jar
│   ├── cer-ext-customfishing_v<版本>.jar
│   ├── cer-ext-slimefun_v<版本>.jar
├── extdata/
│   ├── common/
│   │   └── source-directories.yml     # 核心自动维护的配方来源与导出目录对应表
│   ├── farmersdelight/
│   │   ├── integration.yml
│   │   └── lang/
│   └── slimefun/
└── recipes/
    ├── farmersdelight/
    ├── kaleidoscope/
    ├── customcrops/
    ├── customfishing/
    ├── slimefun/
```

`cer-ext-craftengine_v<版本>.jar`、`cer-ext-craftengine-cultivation_v<版本>.jar` 和
`cer-ext-minecraft-cultivation_v<版本>.jar` 打包在主插件 JAR 的
`META-INF/cer-embedded-extensions/` 下。插件仅在首次运行、即创建
`plugins/CraftEngineRecipe/extensions/` 时释放它们。目录已经存在时，即使为空或缺少
其中某个文件，也不会自动补齐或覆盖。

发布文件名包含版本号，格式为 `cer-ext-<来源>_v<版本>.jar`。扩展版本和最低 CER 版本分别由 `extension.yml` 的 `version`、`requires-cer` 声明。加载器会按去除 `_v<版本>` 后的规范文件名分组；同一扩展存在多个 JAR 时，只加载 `version` 最高的一个并忽略其余版本。没有 `version` 时会回退使用文件名中的版本进行选择。`/cer reload all` 会重新扫描扩展目录；新增或删除 JAR 后会重建 Provider 及其依赖状态。替换扩展二进制后仍建议完整重启，因为 Java 不保证旧类立即卸载。

扩展声明的 `requires-cer` 不满足当前核心版本时，该 JAR 会进入不支持列表而不会实例化。不同规范文件名的扩展如果声明了相同 Provider ID，仍会被拒绝并记录重复来源 ID 错误。

`cer-ext-craftengine_v<版本>.jar` 和 `cer-ext-craftengine-cultivation_v<版本>.jar` 只按插件名 `CraftEngine` 检查依赖，不匹配主类名称。这样可以兼容 CraftEngine 的不同发行版，只要插件名称、启用状态和版本约束满足即可；其他扩展仍可通过 `main-classes` 或 `package-prefixes` 做更严格的校验。

存在但无效的 `extension.yml`、`workstation-presets.yml` 或 `category-presets.yml` 会使扩展加载失败并显示原因，避免以缺少依赖、资源或预设的空定义继续运行。

每个扩展 JAR 根目录都应包含格式统一的 `extension.yml`，作用类似 Bukkit 的 `plugin.yml`。它声明扩展 ID、多语言名称与描述、扩展作者、支持语言、来源插件依赖和 配方来源管理页按钮图标：

```yaml
schema: 1
id: farmersdelight
version: "1.2.0.1"
requires-cer: ">=1.2.0-alpha5"
names:
  en_US: Farmer's Delight
  zh_CN: 农夫乐事
  zh_TW: 農夫樂事
  ja_JP: Farmer's Delight
  ko_KR: Farmer's Delight
  de_DE: Farmer's Delight
  fr_FR: Farmer's Delight
  es_ES: Farmer's Delight
  ru_RU: Farmer's Delight
descriptions:
  en_US: Imports Farmer's Delight cooking, cutting board, skillet and addon recipes.
  zh_CN: 导入农夫乐事的烹饪、砧板、煎锅和附属配方。
  zh_TW: 匯入農夫樂事的烹飪、砧板、煎鍋與附屬配方。
  ja_JP: Farmer's Delight の調理鍋、まな板、スキレット、アドオンレシピをインポートします。
  ko_KR: Farmer's Delight의 조리, 도마, 프라이팬 및 애드온 레시피를 가져옵니다.
  de_DE: Importiert Kochtopf-, Schneidebrett-, Pfannen- und Addon-Rezepte von Farmer's Delight.
  fr_FR: Importe les recettes de marmite, planche à découper, poêle et modules complémentaires de Farmer's Delight.
  es_ES: Importa recetas de olla, tabla de cortar, sartén y complementos de Farmer's Delight.
  ru_RU: Импортирует рецепты котла, разделочной доски, сковороды и дополнений Farmer's Delight.
author: che1s
supported-languages:
  - en_US
  - zh_CN
  - zh_TW
  - ja_JP
  - ko_KR
  - de_DE
  - fr_FR
  - es_ES
  - ru_RU
language-source: farmersdelight
resource-packs:
  - cer_fd_gui
dependencies:
  plugins:
    - name: FarmersDelight
      actual-names:
        - FarmersDelight
      main-classes:
        - com.huidu.farmersdelight.FarmersDelightPlugin
      version: ">=1.0.3"
      primary: true
integration-button:
  icons:
    - farmersdelight:cooking_pot
    - minecraft:cauldron
```

内置扩展统一提供 `en_US`、`zh_CN`、`zh_TW`、`ja_JP`、`ko_KR`、`de_DE`、`fr_FR`、`es_ES`、`ru_RU`。`names` 和 `descriptions` 必须包含 `supported-languages` 中的每种语言。`language-source` 指定该 JAR 的 `lang/<locale>.yml` 属于哪个集成的文案；核心会把它们复制到服务器的 `extdata/<扩展 ID>/lang/`，之后服主可直接编辑该本地文件。

`dependencies.plugins` 可校验插件名、实际插件名（`actual-names`）、主类、包名前缀、作者和版本；版本约束支持空格分隔的 `>=`、`>`、`<=`、`<`、`=` 组合，例如 `>=26.9.2 <27.0.0`。`actual-names` 用于区分 Paper 的 `provides` 别名，例如 Farmer's Delight 与 Farmersdelight-Plugin-Pro 共用 `FarmersDelight` 别名但实际插件名不同。`primary` 标记的依赖是传给扩展 API 的来源插件。内置扩展只使用精确的 `main-classes`；`package-prefixes` 仍受核心支持，供第三方扩展在需要覆盖多个主类时作为较宽松的包路径校验。

`resource-packs` 列出 JAR 内 `resourcepack/<packId>/` 的资源包。核心会在启动时从中补齐本地资源副本，再合并进 CraftEngineRecipe 的统一资源包。每个扩展维护 `.cer-resource-state.yml` 版本与文件哈希状态：普通重启不会覆盖本地编辑；扩展版本变化时只更新上一版未被服主修改的文件。pack ID 在所有已加载扩展之间必须唯一。扩展 JAR 采用以下结构：

```text
cer-ext-farmersdelight_v<版本>.jar
├── extension.yml
├── workstation-presets.yml
├── category-presets.yml
├── lang/
│   ├── en_US.yml
│   ├── zh_CN.yml
│   ├── zh_TW.yml
│   ├── ja_JP.yml
│   ├── ko_KR.yml
│   ├── de_DE.yml
│   ├── fr_FR.yml
│   ├── es_ES.yml
│   └── ru_RU.yml
├── com/che1s/.../*.class
└── resourcepack/
    └── cer_fd_gui/
        ├── pack.yml
        ├── configuration/
        └── resourcepack/assets/
```

Farmer's Delight Pro 使用独立的 `cer-ext-farmersdelightpro_v<版本>.jar`、Provider ID `farmersdelightpro`、资源包 `cer_fdpro_gui` 和配方目录 `recipes/farmersdelightpro/`。它要求实际插件名 `Farmersdelight-Plugin-Pro`，并优先读取 Pro 的 `getCustomRecipeGroups()`；原版扩展要求实际插件名 `FarmersDelight`，因此两个扩展不会互相误识别。不要同时安装原版 Farmer's Delight 与 Pro。

### 森罗物语

`cer-ext-kaleidoscope_v1.2.0.6.jar` 适用于 CER `1.2.0-alpha11` 及以上和 KaleidoscopeLib `1.7.6` 及以上，适配时核对了 `1.7.7` 预发布版。继续使用旧独立插件 `KaleidoscopeCookeryPlugin` 的服务器请保留扩展 `1.2.0.5`。两套方案不能混装。

1. 停服备份后移出旧独立插件和旧版 CER 扩展 JAR，保留原数据目录。将 Lib 放入 `plugins/`，将同版本的 `KaleidoscopeCookeryModule` 和所需附属模块 JAR 放入 `plugins/KaleidoscopeLib/modules/`。
2. 将各模块的旧内容包移出 `plugins/CraftEngine/resources/`，再放入同版本的新包，避免残留的配置重复注册。全量安装时建议在 CraftEngine 的 `config.yml` 中为 `block.serverside-blocks` 至少预留 `3072` 个槽位，保留原方块状态缓存。将新版 CER 扩展放入 `plugins/CraftEngineRecipe/extensions/`，重启后用 `/kaleidoscope modules` 确认 `cookery` 已加载。重新生成并向玩家分发 CraftEngine 资源包。
3. 在 `/cer manage integrations` 启用森罗物语，执行 `/cer export kaleidoscope` 替换 `recipes/kaleidoscope/` 中的旧配方。增减模块或修改配方后，等待森罗物语加载完成再执行同一命令。

厨房的七种工作站使用 `cer_kc_gui` 专用界面。炒锅和高汤锅区分定量与比例配方，显示每格可选食材和基础份数。附属模块按实际启用情况增加以下工作站。

| 模块 | 工作站 |
| --- | --- |
| 厨房（必装） | 炒锅、高汤锅、蒸笼、砧板、石磨、沙威玛烤架、茶壶 |
| 烟火 | 穿串、烧烤架、榨油器 |
| 酒馆 | 雪克杯、压汁桶、发酵桶 |
| 世界名酒（另需酒馆） | 冰柜 |
| 下界 | 下界之星粉末 |

默认沿用各工作站所属模块的 `/ksrecipes` 浏览权限，厨房为 `kaleidoscopecookery.recipe.browse`。若要放开 CER 中的浏览权限，请将森罗分类设为玩家可见，在 `plugins/CraftEngineRecipe/extdata/kaleidoscope/integration.yml` 中设置 `require-browse-permission: false`，依次执行 `/cer reload config` 和 `/cer export kaleidoscope`。该开关仅影响此扩展导出的 CER 配方。

**农夫乐事高汤锅联动**仅适用于旧独立版。迁移至 Lib 后，若此前启用过联动，请再执行 `/cer export farmersdelight` 清除 `recipes/farmersdelight/kaleidoscope-stockpot.yml` 中的旧投影，保留原烹饪锅配方。

在旧独立版中，同时启用 Farmer's Delight、森罗物语及两者的 CER 来源后，`cer-ext-farmersdelight` 默认将 `farmersdelight:cooking_pot` 配方投影到 `kc:stockpot`。投影沿用原料候选、数量、容器、结果与说明，配方 ID 为 `kc:fd-stockpot/farmersdelight/...`，权限为 `kaleidoscopecookery.recipe.browse`。可在 `extdata/farmersdelight/integration.yml` 中设置 `kaleidoscope-stockpot-projection: false` 后重新加载配置并导出。

### Pylon（索塔科技）

`cer-ext-pylon_v1.2.0.9.jar` 需要 CER `1.2.0-alpha15` 或更高版本。请按 Pylon 的依赖要求配套安装 Rebar。Paper 26.3 上已验证 Pylon `0.47.0-26.3` 搭配 Rebar `0.49.0-26.3`，以及 Pylon `0.44.0-26.3` 搭配 Rebar `0.46.0-26.3`。

停服后将 `plugins/CraftEngineRecipe/extensions/` 中的旧 Pylon 扩展替换为新版。若已有导出文件，请先备份 `plugins/CraftEngineRecipe/recipes/pylon/` 中的手工修改。重启并等待 Rebar 加载完成后，执行 `/cer export pylon` 刷新全部配方。仅替换 JAR 会沿用已导出的文件。

新版支持冷凝分离器的三路产物，展示砂轮各产物的随机概率。冶炼炉等纯流体配方按同一倍率换算为整数毫桶，页面说明中标明倍率。

### 其他扩展

`cer-ext-slimefun` 读取 Slimefun 的 `getEnabledSlimefunItems()`，并通过公开的 `getId()`、`getRecipeType()`、`getRecipe()` 与 `getRecipeOutput()` 生成展示配方。配方按 `RecipeType.getKey()` 分组，每个类型生成一个 `recipes/slimefun/<类型>.yml`；`slimefun:null`、空输入和空产物的条目会跳过。

配方页按工作台布局选择 `cer_slimefun_gui:recipe_gui_3x3` 或 `recipe_gui_6x6`。普通 3×3 页面使用槽位 `9-10/18-19` 的 2×2 工作台区、中央输入区和右侧产物；6×6 页面展示全部 36 个输入位置，产物位于第六行第八列（槽位 52）。奇点构造机把原配方数组里重复的 64 个堆合并成一个输入图标，并在详情中列出总需求。实际 RecipeType 使用到的图标会从 `assets/sf_rebuild/items` 自动生成配方页专用模型并支持点击查询它自身的配方；目录仍显示普通 1×1 图标。

扩展不再内置完整 Slimefun 材质包。它首先保留经过序列化的 Slimefun `ItemStack` 中的 `item_model` 或 `custom_model_data`，缺失时再从服务器的 `plugins/Slimefun/item-models.yml` 读取物品编号，并通过 `ItemTextureService` 兜底。`cer_slimefun_gui` 只包含 CER 配方背景和少量专用回退图标。

标准 Slimefun 物品材质由服主单独提供，固定放在：

```text
plugins/CraftEngine/merge/Slimefun.zip
```

同时必须加入 `plugins/CraftEngine/config.yml`：

```yaml
resource-pack:
  merge-external-zip-files:
    - "CraftEngine/merge/Slimefun.zip"
```

扩展会检查文件是否存在以及是否已经配置合并；缺失时只警告并继续导入配方，不会阻止 Slimefun 适配启用。该扩展只发布只读配方页，不注册或改变 Slimefun 的实际合成逻辑。

`cer-ext-customfishing` 通过反射读取 CustomFishing 2.3 的 `LootManager`，并结合 `loot-conditions.yml` 的嵌套 `conditions`、`list` 与 `sub-groups` 展开具体鱼获。`group_for_each` 会按鱼获的多个 group 共同过滤，全部鱼获池合并到单一的 `customfishing:fishing` 工作站。每个条目记录鱼获池、条件分支、鱼获类型、分组和权重。物品型鱼获以 CustomFishing 实际生成的物品栈确定身份。普通钻石与原版配方共用 `cer-item:minecraft/minecraft:diamond`，实际带有 CraftEngine 身份的鱼获使用 CE ID，带有其他自定义组件的鱼获保留 CustomFishing ID。实体和方块事件保留各自的 CustomFishing ID。该扩展不会注册新的鱼获、奖励或合成行为，实际结果仍由 CustomFishing 根据群系、时间、鱼竿、鱼饵和动态权重决定。

「原版·鱼获」（`minecraft-fishing`）读取服务端生效的 `minecraft:gameplay/fishing` 钓鱼战利品表。在「原版工作站」中点钓鱼竿即可查看鱼、垃圾和宝藏的获取条件。扩展自带与 CustomFishing 相同的钓鱼页面，也可以单独安装。更新钓鱼数据包并加载后，可用 `/cer export minecraft_fishing` 刷新已导出的条目。

「原版村民交易」扩展以 `minecraft-villager` 模块构建，Provider ID 为 `minecraft_villager`。此来源使用 `extdata/minecraft_villager/` 保存集成设置和语言文件。配方目录、配方 ID 和工作站 ID 使用 `villager_trades` 标识。升级核心后执行 `/cer export minecraft_villager` 更新现有交易数据。安装新 JAR 时请移除旧的 `cer-ext-villager-trades` JAR，文件位于 `plugins/CraftEngineRecipe/extensions/`。

CraftEngine 地物扩展（`craftengine_worldgen`）使用 `recipe_world.png` 显示当前生效的 CE 地物。在 `/cer manage integrations` 中启用后，玩家可以依次打开「按工作站」→「原版工作站」→「原版·地物」，也可以从掉落物的获取方式或采集工具的用途进入。悬停地形图可查看生成条件。右侧依次为生成的方块、采集工具和该条件下的掉落物；剪刀或精准采集会改变掉落时，按采集条件分页。

首版读取 CE 放置地物中的自定义方块，支持矿脉和野生植物等声明式生成规则。掉落表中的数量、概率和时运加成会显示在对应物品上；无法解析的掉落规则会在页面中提示。修改 CE 配置并重载后可用 `/cer export craftengine_worldgen` 刷新导出。两个地物扩展均随包提供 `cer_minecraft_worldgen_gui:recipe_world` 背景，客户端加载更新后的 CE 资源包即可看到地图背景。

「原版自然生成」（`minecraft_worldgen`）可单独安装，也可与 CraftEngine 地物扩展同时使用。两者共用以草方块为图标的「原版·地物」工作站（`minecraft_worldgen:natural_generation`）。每条配方保留其来源和原有地址。当前适配 Minecraft 1.21.11、26.3 和 26.4.1。将扩展 JAR 放入 `plugins/CraftEngineRecipe/extensions/` 并启动服务端，扩展默认启用。使用更新后的 CE 客户端资源包，打开「按工作站」→「原版工作站」→「原版·地物」可查看生成条件、工具与采集掉落。

扩展从已加载世界的生成器、生物群系和地物注册表建立索引，支持矿脉、单方块地物和花草斑块。战利品表和谓词从服务端生效的数据包读取。更改世界生成数据包并重启加载新规则后，可用 `/cer export minecraft_worldgen` 刷新已有图鉴。地表、结构和插件自定义区块生成器目前在覆盖范围之外。

保留 `cer_fd_gui` 等现有 pack ID，是因为生成的配方和菜单背景已经引用这些命名空间。JAR 内的 `resourcepack/` 不会自动发送给客户端，必须由核心提取并合并；直接塞进扩展 JAR 并不会让客户端加载贴图。

物品 ID 使用标准 `namespace:path` 格式，优先推荐扩展自己资源包中的代表性物品，再列出原版备用物品。上面的农夫乐事示例会优先显示烹饪锅；扩展物品不存在或无法构建时，自动回退到原版炼药锅。依赖不满足的已加载扩展不会创建来源，并会显示在 `/cer manage` 的右键不支持列表中。

三个基础来源分别是：

```text
craftengine              -> 当前服务器生效的 CraftEngine 与原版配方
craftengine_cultivation  -> CraftEngine 耕地、种植与树木生长
minecraft_cultivation    -> 当前 MC 版本的原版耕地与树木生长
```

两个栽培扩展共用以橡木树苗为图标的「原版·树木」工作站（`minecraft:tree_growth`）和 `cer_vanilla_gui:recipe_tree` 页面。左侧显示树苗数量，中间轮换可以种植的土壤，右侧显示长成时可能生成的方块。树形决定实际数量。原版按树种、单株或 2×2 种植显示；CraftEngine 按已注册树苗的生长目标读取可解析的树木特征。

三个基础扩展默认启用，不进入适配询问。`cer-ext-minecraft-cultivation` 直接内置当前维护的原版耕地数据，构建时不再读取服务端 `lib/*.jar`，也不在运行时安装版本目录。原版配方由 CraftEngine 运行时提供。

缺少扩展 JAR 或缺少它要求的来源插件时，核心和其他扩展继续正常工作。扩展加载失败、API 版本不兼容、重复来源 ID 或主类不匹配都会写入控制台日志。

只包含静态展示数据时不需要编写扩展，直接把 YAML 放入 `recipes/<namespace>/` 更简单。

## 生电机器产物

将 `cer-ext-redstone-machines_v1.2.0.1.jar` 放入 `plugins/CraftEngineRecipe/extensions/`，执行 `/cer reload all` 加载扩展，并用 `/ce reload all` 加载配套的工作站图片。首次加载会生成 `plugins/CraftEngineRecipe/extdata/redstone_machines/config.yml`。

在 `machines` 下，每个条目提供工作站的 `name`、代表物品 `icon`、CraftEngine 图片 ID `ui` 和一至四个 `outputs`。产物按列表顺序放入图中右上角的四个格子，并作为零原料来源进入配方链。将某台机器的 `enabled` 设为 `false`，即可从来源中停用它。修改配置后执行 `/cer export redstone_machines` 重新生成配方。使用 CERWeb 的服务器可以通过 `/cerweb export` 刷新网站。

15 台预设机器的名称、图标名称和配方标题会跟随玩家或 CERWeb 的界面语言。服主可以编辑 `extdata/redstone_machines/lang/<locale>.yml` 中的 `station.<机器 ID>`，或在单台机器的 `name` 中按语言填写名称，例如 `name: {zh_CN: "主城刷铁机", en_US: "Spawn Iron Farm"}`。已有配置里自行填写的单个名称适用于所有语言。

## Craftorithm 配方

将 Craftorithm 主插件放入 `plugins/`，将 `cer-ext-craftorithm_v1.2.0.0.jar` 放入 `plugins/CraftEngineRecipe/extensions/`。安装后重启服务器，CER 首次启用此来源时会在 `plugins/CraftEngineRecipe/recipes/craftorithm/` 生成配方。修改 Craftorithm 配方后，先等待 Craftorithm 重载完成，再运行 `/cer export craftorithm` 刷新 CER 配方与索引。扩展面向 CER 1.2.0-alpha11 及以上和 Craftorithm 1.16.7.0 的配方接口。

扩展从 Craftorithm 的运行时注册表读取已启用的配方，支持有序和无序合成、熔炉、高炉、烟熏炉、营火、切石、锻造升级和纹饰、酿造及铁砧。材料标签和物品组会展开为候选，铁砧配方会显示各项用量和经验等级。锻造纹饰的实际产物取决于投入的盔甲与材料。配方页展示注册时的材料和基础产物，执行时的世界条件、脚本和产物处理器由 Craftorithm 处理。

## QuickShop-Hikari 箱子商店

将 `cer-ext-quickshop-hikari_v1.2.0.3.jar` 放入 `plugins/CraftEngineRecipe/extensions/` 并重启。首次接入后执行 `/ce reload all` 并向玩家分发新资源包。玩家从 CER 的「按工作站」进入「箱子商店工作站」→「箱子商店·出售」，也可以从商品的获取方式打开商店页。页面从左到右显示每笔价格、世界与方块坐标、交易物品及数量。

`plugins/CraftEngineRecipe/extdata/quickshop_hikari/integration.yml` 中的四个开关按商店的交易方向和类型共同筛选挂单。

```yaml
collect-selling: true         # 商店卖给玩家
collect-buying: false         # 商店向玩家收购
collect-official-shops: true  # QuickShop 标记为无限的商店
collect-player-shops: false   # 其余商店

icons:
  currency: minecraft:sunflower  # 金币图标
  location: minecraft:map        # 位置图标

workstations:
  official-selling: 箱子商店·出售
  official-buying: 箱子商店·收购
  player-selling: 箱子商店·出售
  player-buying: 箱子商店·收购
```

四类挂单分别指定工作站。相同名称会合并到同一工作站，也可以填写 CER 工作站 ID。比如将 `player-selling` 改为「玩家集市」并开启 `collect-player-shops`，玩家出售的商品就会单独列出。升级后执行一次 `/cer export quickshop_hikari`，已有挂单会按新分组重新导出。

导出时跳过冻结的商店，按挂单记录每笔价格和数量。库存、余额以到店交易时为准。商店增删或改价后执行 `/cer export quickshop_hikari` 刷新目录。金币和位置图标均支持原版或 CraftEngine 物品 ID。修改配置后先执行 `/cer reload config`，等配置重载完成，再执行导出命令。

## 扩展 API

扩展编译时依赖 CER 主 JAR，但不要把 CER API 类、Paper 或 CraftEngine 重新打包进扩展。

```text
dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider
dev.che1s.craftenginerecipe.api.extension.RecipeSource
dev.che1s.craftenginerecipe.api.extension.SourceContext
dev.che1s.craftenginerecipe.api.extension.SourceText
```

最小实现：

```java
public final class MyRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return "my_private_source";
    }

    @Override
    public String requiredPluginName() {
        return "MyPrivatePlugin";
    }

    @Override
    public String requiredPluginMainClass() {
        return "com.example.privateplugin.PrivatePlugin";
    }

    @Override
    public String outputDirectory() {
        return "my_private_source";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new MyRecipeSource(context);
    }
}
```

`outputDirectory()` 声明扩展独占的 `recipes/<目录>/`。它必须在插件启动前就能确定，默认等于 provider ID；声明为带版本目录时，源码仍应返回相同值。核心会持久化目录所有权，因此即使扩展 JAR 被移除或来源被禁用，也不会把旧的导出文件误当成普通手写配方继续加载。两个 provider 不能声明同一输出目录。

`RecipeSource` 只在 `ready()` 返回 `true` 后采集快照：

```java
public final class MyRecipeSource implements RecipeSource {
    @Override
    public String id() {
        return "my_private_source";
    }

    @Override
    public boolean ready() {
        return true;
    }

    @Override
    public long revision() {
        return 1L;
    }

    @Override
    public List<DisplayRecipe> capture() {
        return List.of(/* normalized CER recipe models */);
    }
}
```

`ready()`、`revision()` 和 `capture()` 始终在 Paper/Folia 的全局区域线程同步调用。`revision()` 在同一次采集期间应保持稳定；`capture()` 必须等到完整只读列表准备好后再返回，不能先返回后继续在异步线程修改列表。需要稍后回到全局线程执行任务时，使用 `context.runOnGlobalThread(...)`。

核心通过 `SourceContext` 提供来源插件、当前 Minecraft 版本、自身 JAR、`extdata/<provider-id>/`、语言文本、物品名称、CraftEngine 资源包翻译、配置只读选项和受支持的配方文档加载器。扩展不应引用 `CraftEngineRecipePlugin` 等核心内部类，也不应修改 CER 内部索引、自行打开菜单或注册实际合成逻辑。

CraftEngine 物品的显示名优先使用 `ItemDefinition.translationKey()`，再从当前玩家的 CraftEngine 资源包和 `configuration/lang/<locale>.yml` 合并翻译中查找。只有翻译键缺失时才回退到 `ItemNameProcessor`、`CustomNameProcessor` 或物品 ID。

扩展自己声明工作台导航顺序和标题表现，核心不包含 FarmersDelight、Kaleidoscope、CustomCrops、CustomFishing、Slimefun 或某一语言专用的空格、粗体规则。两个文件职责分离：

- `workstation-presets.yml`：`navigation/workstations.yml` 的工作台顺序、动态工作台前缀归属和标题表现。
- `category-presets.yml`：`navigation/categories.yml` 的完整分类预设。

`workstation-presets.yml` 使用 schema 2：

```yaml
schema: 2
folder:
  id: farmersdelight
  icons:
    - farmersdelight:cooking_pot
    - minecraft:cauldron
  name:
    zh_CN: 农夫乐事
    en_US: Farmer's Delight
    zh_TW: 農夫樂事
    ja_JP: ファーマーズ・ディライト
    ko_KR: 파머스 딜라이트
    de_DE: Farmer’s Delight
    fr_FR: Farmer’s Delight
    es_ES: Farmer’s Delight
    ru_RU: Радость фермера
  lore:
    zh_CN:
      - 浏览农夫乐事系列工作站
    en_US:
      - Browse Farmer's Delight workstations
    zh_TW:
      - 瀏覽農夫樂事系列工作站
    ja_JP:
      - ファーマーズ・ディライトの作業台を表示
    ko_KR:
      - 파머스 딜라이트 작업대 둘러보기
    de_DE:
      - Farmer’s-Delight-Arbeitsstationen anzeigen
    fr_FR:
      - Voir les ateliers de Farmer’s Delight
    es_ES:
      - Ver estaciones de Farmer’s Delight
    ru_RU:
      - Показать рабочие станции Farmer’s Delight
navigation:
  - id: "farmersdelight:cooking_pot"
  - id: "farmersdelight:cutting_board"
presentation:
  station-prefixes:
    - "farmersdelight:"
  styles:
    default:
      remove-spaces: false
      bold: false
    en_US:
      remove-spaces: true
      bold: false
    zh_CN:
      bold: true
    zh_TW:
      bold: true
```

`folder.id` 是稳定的目录 ID，不是显示名称。多个附属使用相同 ID 时，它们的工作站进入同一个目录。图标、名称和 lore 会作为该目录的默认展示信息；`workstations.yml` 树节点中手动填写的 `icon`、`name`、`lore` 优先。多语言字段接受任意语言代码，并按玩家语言选择，缺少对应语言时回退到英语或首个已配置文本。若多个扩展共享目录时，只需由一个预设提供目录名称和 lore，其余预设沿用该默认值；图标候选会合并。若确有多个预设都提供名称或 lore，使用扩展加载顺序中首个非空值。

`icons` 按顺序尝试第一个可用物品。工作站预设要求 `schema: 2`。目录使用 `folder.id`，候选图标写入 `folder.icons`。

`navigation` 中缺失的工作台会按扩展声明顺序补入 `navigation/workstations.yml`，不会移动服主已经调整的条目。核心会选择匹配工作站 ID 的最长 `station-prefixes`，再按查看者 locale 选择 `styles`。标题文字仍来自扩展 JAR 的 `lang/<locale>.yml`，因此扩展完整拥有名称、空格和粗体策略。缺少 `workstation-presets.yml` 时使用不压缩、不加粗且不接管动态工作台的安全默认值。

`category-presets.yml` 示例：

```yaml
schema: 1
presets:
  - id: farmersdelight
    authors:
      - HuiDu_OwO
    visibility: player
    hidden-categories:
      - farmersdelight:gui
      - farmersdelight:item_display
```

扩展预设应用到服务器文件后会写入稳定的所有权标记。实际发布 JAR 带版本后缀，但
`cer-managed-by` 会去掉 `_v<版本>`，避免升级后误删分类和工作站配置：

```yaml
# navigation/categories.yml
- id: farmersdelight
  visibility: player
  cer-managed-by: cer-ext-farmersdelight.jar

# navigation/workstations.yml
- id: farmersdelight:cooking_pot
  cer-managed-by: cer-ext-farmersdelight.jar
```

当对应 JAR 被移除、无法加载，或来源在自己的 `integration.yml` 中被禁用时，核心会从两个导航文件中删除该 JAR 写入的条目。没有 `cer-managed-by` 的本地条目、按钮和服主手工配置永不自动删除。动态发现的工作台会按最长 `station-prefixes` 认领；显式 `navigation` 条目优先。旧版没有标记、但 ID 能对应到当前已启用扩展预设的条目会补上所有权标记，不改写服主已经编辑的其他字段。

扩展定义是默认值，本地 `integration.yml` 中同 ID 的 `presets` 项可以覆盖它。只包含 `id` 和 `mode` 的本地项视为运行时状态，不会覆盖 JAR 内的完整定义。

## JAR Manifest

```text
Implementation-Version: 1.2.0.1
CraftEngineRecipe-Provider-Class: com.example.MyRecipeSourceProvider
CraftEngineRecipe-Api-Version: 1
CraftEngineRecipe-Minecraft: 1.21.7,1.21.8,1.21.9,1.21.10,1.21.11,26.1,26.2,26.3,26.4.1
```

`CraftEngineRecipe-Minecraft` 可以是 `*` 或逗号分隔的兼容版本列表，例如 `1.21.7,1.21.8,1.21.9,1.21.10,1.21.11,26.1,26.2,26.3,26.4.1`。

## 启用与权限

可选扩展发现后显示在 `/cer manage integrations`，默认模式为 `ask`。四个基础扩展默认 `enabled`，不显示询问。启用后首次导出到来源声明的输出目录；之后的启动、查询和文件自动重载只读取导出文件；执行 `/cer export <provider-id>` 可重新采集来源。

私有集成仍使用同一套管理员权限 `craftenginerecipe.admin`。扩展代码是在服务器进程内运行的受信任代码；不要从不可信来源下载 JAR。

## 构建内建扩展

```bash
./build.sh
```

完整构建会生成：

```text
dist/CraftEngineRecipe-<版本>-mc1.21-1.21.11.jar
dist/CraftEngineRecipe-<版本>-mc26.1.jar
dist/CraftEngineRecipe-<版本>-mc26.2.jar
dist/CraftEngineRecipe-<版本>-mc26.3.jar
dist/CraftEngineRecipe-<版本>-mc26.4.1.jar
dist/extensions/cer-ext-craftengine_v<版本>.jar
dist/extensions/cer-ext-craftengine-cultivation_v<版本>.jar
dist/extensions/cer-ext-minecraft-cultivation_v<版本>.jar
dist/extensions/cer-ext-farmersdelight_v<版本>.jar
dist/extensions/cer-ext-farmersdelightpro_v<版本>.jar
dist/extensions/cer-ext-trailtalesdelight_v<版本>.jar
dist/extensions/cer-ext-kaleidoscope_v<版本>.jar
dist/extensions/cer-ext-customcrops_v<版本>.jar
dist/extensions/cer-ext-customfishing_v<版本>.jar
dist/extensions/cer-ext-minecraft-fishing_v<版本>.jar
dist/extensions/cer-ext-slimefun_v<版本>.jar
```

单独开发扩展时，先安装核心 API，再构建扩展 reactor：

```bash
mvn install
mvn -f extensions-build/pom.xml clean package
```

每个子模块在自己的 `pom.xml` 中显式声明扩展版本。单独发布修订时，同时更新该模块的 `<version>` 和 `src/main/resources/extension.yml` 的 `version`；JAR 文件名与 Manifest 的 `Implementation-Version` 会根据模块的 `project.version` 自动生成。共享父 POM `extensions-build/pom.xml` 的 `1.2.0` 是构建配置版本，无需随单个扩展的修订递增。

每个内建扩展都在自己的 Maven 模块中拥有完整源码和资源，不再从核心的 `target/classes` 或 `src/main/resources` 复制文件：

```text
extensions-build/farmersdelight/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/dev/che1s/craftenginerecipe/integration/farmersdelight/
    │   │   ├── FarmersDelightRecipeSource.java
    │   │   └── FarmersDelightRecipeSourceProvider.java
    │   └── resources/
    │       ├── extension.yml
    │       ├── workstation-presets.yml
    │       ├── category-presets.yml
    │       ├── lang/
    │       │   └── <nine locale files>
    │       └── resourcepack/
    │           └── cer_fd_gui/
    └── test/java/...
```

原版耕地数据直接位于 `extensions-build/minecraft-cultivation/src/main/resources/cultivation/vanilla.json`，并随扩展 JAR 一起构建。原版配方和名称由 CraftEngine 运行时及生成资源包提供，不再发布独立的 Minecraft 配方扩展。

内置九语言文件可由 `scripts/generate-language-files.py` 重新生成。该脚本会保护 MiniMessage 标签、命名参数、颜色代码和首尾空格；提交前应运行 `LanguageBundleCoverageTest` 检查所有语言的键集合与占位符是否一致。

## 分离配方文件

管理员可以在同一个 `recipes/` 下同时使用原有混合文档和分离文档。将 `config.yml` 的 `recipes.split-export` 设为 `true` 后，下次重新导出来源会在其配方目录生成 `data/`、`layouts/` 和有可用译文的 `lang/`。重导出会替换该来源目录，手写配方可放在独立目录。`false` 使用原有的导出格式。

例如，把以下三个文件放在 `recipes/my_pack/` 的子目录。符号对应行内的确切位置，每行九格，多个原料可各自使用不同符号。标题支持每种语言各自的 MiniMessage 和 CraftEngine 图片标记。

`layouts/press.yml`

```yaml
recipe-layouts:
  "cer-layout:my_pack/press/1":
    title: {en_US: "Press", zh_CN: "压机"}
    layout: ["T A B   R"]
    icons:
      T: {usage: button, button: workstation}
      A: {usage: ingredient}
      B: {usage: decoration}
      R: {usage: result}
```

`data/press.yml`

```yaml
layout-ref: "cer-layout:my_pack/press/1"
workstation: {id: "my_pack:press", icon: "cer-item:minecraft/minecraft:anvil"}
recipes:
  my_pack:pressed_iron:
    icons:
      A: {display: "cer-item:minecraft/minecraft:iron_ingot", amount: 9}
      B: {display: "cer-item:minecraft/minecraft:slime_ball", query-recipe: true}
      R: "cer-item:minecraft/minecraft:iron_block"
```

`lang/zh_CN.yml`

```yaml
item-language: zh_CN
items:
  "cer-item:minecraft/minecraft:iron_block":
    name: "压制铁块"
    lore: ["由压机压制"]
```

语言文件使用完整 CER 物品 ID。额外语言可增加同结构的文件。可选的 `scope` 对应数据文件的 `language-scope`，使同一物品在不同来源使用不同文案。导出时会按工作站使用独立作用域，配方专用的名称或说明可保留在各槽位。

CER 在 `extdata/common/source-directories.yml` 中记录导出目录的归属。扩展停用或卸载后，归属记录仍用于识别它导出的配方。
