# 自定义展示配方

CER 从 `plugins/CraftEngineRecipe/recipes/` 递归读取 `.yml` / `.yaml`。文件修改并保存后会在约一秒内自动加载，不需要执行 `/cer reload all`。YAML 有错误时会保留上一份有效数据，并在控制台指出文件和字段路径。

配方文件采用与 TrMenu 菜单相近的 `Title`、`Layout`、`Icons`、`Display` 结构。一个文件可以放同一合成器的多个配方；`Recipes` 下的每个菜单是一页配方。配方文件只负责展示，不会注册实际合成行为。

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
- `Layout` 是 `1`～`6` 行、每行恰好 `9` 个字符。布局字符只负责定位；空格和 `#` 都是透明空槽，`A/B/T/I/P/R/N/C/#` 等字符本身不再具有任何 CER 专用含义。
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

支持 `chest`、`crafting`、`smelting`、`blasting`、`smoking`、`campfire`、`stonecutting`、`smithing`、`brewing`。默认或 `chest` 使用 CER 箱子布局；其他值复用对应的原版工作台、熔炉等页面。原版客户端 JAR 导出的 CER YAML 使用该字段指定页面类型。

## 原料与产物

`Usage: ingredient` 标记原料，`Usage: result` 标记产物。数量使用 `Amount`；原料还可使用 `Role`（`TOOL`、`CONTAINER`、`FUEL`、`INFO`）和 `Choices`。

`Usage: decoration` 标记纯装饰物品。装饰物品只负责显示，不会成为原料用途索引，也不要求它必须是原料或产物。

- `Role`: `INGREDIENT`、`TOOL`、`CONTAINER`、`FUEL`、`INFO`。
- `Choices` 是一个需求的可替代物品，不是同时需要。每个候选用 `Display` 描述物品。
- 不写 `Choices` 时，图标自己的 `Display` 就是唯一候选。
- `Note` 显示在产物 Lore 中。

`Recipes` 中的键是唯一配方 ID；全服务器配方 ID 不能重复。单配方可设置 `Permission: server.recipes.special` 限制可见性。文件或单配方可设置 `enabled: false`。

示例文件位于 `example/recipes/recipes-example.yml`，默认关闭。使用时复制到 `recipes/` 并改成其他文件名；文件名为 `example.yml`、`example-*.yml`、`*-example.yml` 的内容始终跳过。

## 自动重载

```yaml
recipes:
  auto-reload: true
  poll-interval: 20
```

`poll-interval` 单位为 tick，范围 `10`～`200`。CER 会等待连续两次文件状态一致后再加载，避免编辑器正在写入时读到半个文件。其他插件要发布已经整理好的展示数据时，只需原子写入上述格式的文件。需要采集其他插件的运行时配方时，使用 [配方来源扩展](../EXTENSIONS.md)。
