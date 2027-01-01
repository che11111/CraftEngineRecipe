# 自定义展示配方

CER 从 `plugins/CraftEngineRecipe/recipes/` 递归读取 `.yml` / `.yaml`。文件修改并保存后会在约一秒内自动加载，不需要执行 `/cer reload all`。YAML 有错误时会保留上一份有效数据，并在控制台指出文件和字段路径。

配方文件采用与 TrMenu 菜单相近的 `Title`、`Layout`、`Icons`、`Display` 结构。一个文件可以放同一合成器的多个配方；`Recipes` 下的每个菜单是一页配方。配方文件只负责展示，不会注册实际合成行为。加载时，CER 按文件中的声明读取槽位、物品和说明。

升级以前手写的菜单时，将图标下的 `Ingredient`、`Result`、`Decoration` 改成对应的 `Usage`，原标记内的 `Amount`、`Choices`、`Role`、`Note` 移到与 `Usage` 同级。旧物品地址需改成 `cer-item:<来源>/<物品 ID>`。引用其他来源的布局时，定义和引用都写完整的 `cer-layout:<来源>/<布局 ID>`。

```yaml
Title: '<gold>农夫乐事 · 烹饪锅'
Layout:
  - '         '
  - ' a  c  b '
  - '    T    '
  - '    I    '
Icons:
  c:
    Display:
      Material: minecraft:hopper
      Name: '<gray>纯装饰'
    Usage: decoration
  T:
    Display:
      Material: farmersdelight:cooking_pot
    Usage: button
    Button: workstation
  I:
    Usage: button
    Button: information
    Information:
      - '<gray>烹饪时间：10 秒'

Workstation:
  id: farmersdelight:cooking_pot
  name: '<gold>烹饪锅'
  icon:
    Material: farmersdelight:cooking_pot

Recipes:
  farmersdelight:cooking_pot/soup:
    Icons:
      a:
        Usage: ingredient
        Amount: 2
        Choices:
          - Display:
              Material: minecraft:carrot
          - Display:
              Material: minecraft:potato
      b:
        Usage: result
        Amount: 3
        Note: '<gray>热食'
        Display:
          Material: farmersdelight:stew
          Name: '<green>蔬菜炖汤'
```

## 菜单字段

- `Title` 写在文件顶层或单个配方内，可使用 MiniMessage。列表形式也可使用，CER 取第一帧。
- `Layout` 是 `1`～`6` 行、每行恰好 `9` 个字符。布局字符只负责定位；空格和未绑定图标的 `#` 是透明空槽，`A/B/T/I/P/R/N/C/#` 等字符本身不再具有任何 CER 专用含义。
- 其他字符由同一层级的 `Icons` 引用。一个内容字符只能出现一次，避免同一需求在多个槽位重复。
- 顶层 `Icons`、`Layout`、`Workstation` 会被 `Recipes` 中的菜单继承，配方可以覆盖 `Title`、`Layout`、`Icons`。
- 每个图标必须用 `Usage` 标记语义：`ingredient`、`result`、`decoration` 或 `button`。
- `Usage: button` 的图标再用 `Button: workstation / information / previous / next / back` 指定动作。
- `Display.Material` 可以是 `minecraft:carrot`、CraftEngine 物品 ID，或 Bukkit 材质名，例如 `gray stained glass pane`。
- `Display.Name`、`Display.Lore` 支持 MiniMessage。`Display.Data` 可以是纸版本物品序列化后的 Base64 或 YAML 二进制，用于保留第三方插件提供的精确 ItemStack。

`Options.Page` 可以选择展示窗口：

```yaml
Options:
  Page: crafting
```

支持 `chest`、`crafting`、`smelting`、`blasting`、`smoking`、`campfire`、`stonecutting`、`smithing`、`brewing`、`anvil`。铁砧页的基础物品、追加材料、产物分别使用 20、22、24 槽。默认或 `chest` 使用 CER 箱子布局；其他值复用对应的原版工作台、熔炉等页面。原版客户端 JAR 导出的 CER YAML 使用该字段指定页面类型。

### 通用箱子配方页

省略 `Layout` 和固定 `Slot` 时，CER 按独立原料与产物的数量选择默认贴图。同一槽的候选物品和堆叠各占一格。也可以在菜单或共享布局的 `Options.Default-Layout` 填 `auto`，或指定 `3x3-1x1`、`1x1-3x3`、`2x2-2x2`、`3x3-3x3`、`4x4-4x2`、`6x6-1x1`、`6x6-2x4`。指定布局容量不足时，CER 提示并临时选择可用的默认页；超出最大单页容量的内容可翻页查看。

程序导出的自定义图案可使用 `Options.Content-Slots` 保存原有的自动分配区域。每行九个字符，`◀` 是原料槽，`▶` 是产物槽，空格和 `#` 留白，其他字符供两类内容共用。固定图标仍由 `Layout` 或图标的 `Slot` 定位。导出大量条目时，单字符图标名用完后继续使用 `item-63` 等编号。

## 原料与产物

`Usage: ingredient` 标记原料，`Usage: result` 标记产物。数量使用 `Amount`；原料还可使用 `Role`（`TOOL`、`CONTAINER`、`FUEL`、`INFO`）和 `Choices`。

`Usage: decoration` 标记展示用物品。CER 将其名称和 ID 加入搜索。物品的用途索引来自真实原料和工作站关系。

每个槽位都可独立设置 `Query-Recipe`（左键查看如何制作）和 `Query-Usage`（右键查看用途）。原料、产物、工作站默认两项开启，装饰默认两项关闭。要让装饰图标打开物品的制作配方，可以这样写：

```yaml
Icons:
  A:
    Usage: decoration
    Display:
      Material: "cer-item:slimefun/slimefun:enhanced_crafting_table"
    Query-Recipe: true
    Query-Usage: false
```

工作站按钮也接受这两个开关。工作站的 `icon` 定义查询目标，`display-icon` 定义配方页的图像。Slimefun 放大的 2×2 工作站共享一套点击行为。结构化配方中的 `workstation`、`ingredients`、`results` 和 `decorations` 条目可以使用小写 `query-recipe` 和 `query-usage`。

CER 的公开物品地址采用 `cer-item:<物品来源>/<来源中的完整物品 ID>`。例如奶奶的拐杖是 `cer-item:slimefun/slimefun:grandmas_walking_stick`，普通原版头颅是 `cer-item:minecraft/minecraft:player_head`，带 Mojang 皮肤纹理的原版头颅可使用 `cer-item:minecraft/minecraft:player_head/texture/<纹理哈希>`。管理员可使用 `/cer itemid` 复制手持物品的完整地址。

普通、喷溅和滞留药水可按瓶型及其基础药水类型精确查询。例如延长版迅捷喷溅药水的地址为 `cer-item:minecraft/minecraft:splash_potion/potion/minecraft/long_swiftness`，可以直接用于 `Display.Material` 或 `/cer openrecipe`。

配方文件、网页和 API 中的公开配方地址采用 `cer-recipe:<来源扩展 ID>/<来源中的配方 ID>`，工作站地址采用 `cer-station:<来源扩展 ID>/<来源中的工作站 ID>`，共享布局地址采用 `cer-layout:<来源扩展 ID>/<布局 ID>`。它们与物品地址 `cer-item:<来源>/<物品 ID>` 分开，原有配方内部 ID、物品身份和工作站图标仍分别用于配方索引、物品索引和展示。

CER 会比对原料、产物和工作站物品的序列化数据。同一份数据同时拥有来源的正式物品 ID 和其他扩展生成的快照 UUID 时，CER 优先使用正式 ID。比如，农夫乐事煎锅读到的 Pylon 面团会归入 `cer-item:pylon/pylon:dough`。用任一来源的完整 `cer-item:` 地址都能查询其配方和用途。只有单一快照的物品继续使用该快照的地址。

配方 ID 标记获取途径，同一产物可以对应多条配方。例如，`cer-recipe:customfishing/customfishing:lava_loots/overworld_loots/diamond` 记录熔岩鱼获池中的获取途径，其产物是 `cer-item:minecraft/minecraft:diamond`。更新 CustomFishing 扩展后，重新导出时生成的 `recipes/customfishing/item-aliases.yml` 会把旧物品地址映射到实际物品，已有配方引用和 `/cer openrecipe` 指令都能使用这些别名。

`item-aliases.yml` 也支持 `*` 通配符。来源中的星号匹配该字段内的字符，物品 ID 中的星号也匹配多级路径，目标地址里的星号按出现顺序替换为来源地址捕获的内容。目标不含星号时，所有匹配项会映射到同一个物品。匹配时完整精确地址优先，通配规则按固定字符数量从多到少选择。等优先级的规则若发生重叠，须指向同一个固定物品。连续映射会解析到最终地址，加载与查询都检查循环。

例如，在 `plugins/CraftEngineRecipe/recipes/item-aliases.yml` 中添加以下规则后，`legacy:fruit/apple` 和 `legacy:fruit/pear` 会分别指向 CraftEngine 的 `orchard:apple` 和 `orchard:pear`。工作站通过 `workstation.icon` 关联可查询的物品。

```yaml
item-aliases:
  "cer-item:legacy/legacy:fruit/*": "cer-item:craftengine/orchard:*"
```

布局、配方数据和译文可以独立维护。配置 `recipes.split-export: true` 后，后续的来源导出会生成分离文件。[三文件示例](extensions.md#分离配方文件)

- `Role`: `INGREDIENT`、`TOOL`、`CONTAINER`、`FUEL`、`INFO`。
- `Choices` 是一个需求的可替代物品，不是同时需要。每个候选用 `Display` 描述物品。
- 不写 `Choices` 时，图标自己的 `Display` 就是唯一候选。
- `Note` 显示在产物 Lore 中。

`Recipes` 中的键在同一来源内必须唯一。不同扩展可以使用相同的来源内 ID。扩展管理的目录使用注册的扩展 ID，其他手写文件中的来源内配方键默认归入 `recipes`，也可用完整配方地址明确指定来源。单配方可设置 `Permission: server.recipes.special` 限制可见性。文件或单配方可设置 `enabled: false`。

示例文件位于 `example/recipes/recipes-example.yml`，默认关闭。使用时复制到 `recipes/` 并改成其他文件名；文件名为 `example.yml`、`example-*.yml`、`*-example.yml` 的内容始终跳过。

## 自动重载

```yaml
recipes:
  auto-reload: true
  poll-interval: 20
```

`poll-interval` 单位为 tick，范围 `10`～`200`。CER 会等待连续两次文件状态一致后再加载，避免编辑器正在写入时读到半个文件。其他插件要发布已经整理好的展示数据时，只需原子写入上述格式的文件。需要采集其他插件的运行时配方时，使用 [配方来源扩展](extensions.md)。
