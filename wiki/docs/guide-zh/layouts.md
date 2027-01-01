---
title: 配方布局
sidebar_label: 配方布局
---

## 自动选择模板

[自定义配方](./custom-recipes.md)使用普通箱子页面时，如未设置自定义背景或内容区域，省略 `Layout` 和固定的 `Slot` 即可自动排版。[Recipe API](./api.md) 也默认使用自动排版。

CER 优先选页数最少的模板，页数相同再选空格最少的模板。数量为 9 的一组铁锭占一格，同一原料的多个候选物品也只占一格。API 备注在默认模板中有独立位置，翻页时仍然可见。

| 模板 ID | 每页原料 | 每页产物 |
| --- | ---: | ---: |
| `3x3-1x1` | 9 | 1 |
| `1x1-3x3` | 1 | 9 |
| `2x2-2x2` | 4 | 4 |
| `3x3-3x3` | 9 | 9 |
| `4x4-4x2` | 16 | 8 |
| `6x6-1x1` | 36 | 1 |
| `6x6-2x4` | 36 | 8 |

例如，36 项原料和 1 项产物可以放在一页，1 项原料和 10 项产物则需要两页。

要指定模板，把下面的配置加到[压机示例](./custom-recipes.md)的文件顶层，与 `Workstation` 同级。将模板 ID 改为 `auto` 可恢复自动选择。指定模板放不下时，CER 会给出提示并重新选择默认模板。

```yaml
options:
  default-layout: '3x3-1x1'
```

在共享布局中，这段配置应放在 `recipe-layouts` 下的具体布局 ID 内，与 `icons` 同级。共享布局的字段名区分大小写，请使用小写的 `options`。

- **要保留固定位置**，使用 `Layout` 或图标的 `Slot`，并省略 `default-layout`。指定模板或写入 `auto` 都可能在显示时重新排列槽位。
- **要使用箱子模板**，请移除固定位置和自定义背景。即使值为 `auto`，`default-layout` 也不能与 `content-slots`、启用的 `native-ui` 或非 `chest` 页面一起使用。

## 选择工作站页面

`options.page` 默认为 `chest`。其他可选值有 `crafting`、`smelting`、`blasting`、`smoking`、`campfire`、`stonecutting`、`smithing`、`brewing`、`anvil` 和 `tree`。其中 `tree` 用于树木生长，可展示树苗、土壤条件和最多 4 种产物。

非 `chest` 页面使用各自的槽位规则。切换时保留配方的 `Workstation` 数据，移除 `default-layout`。不要用 `Layout` 或 `Slot` 给工作站、说明、上一页、返回或下一页按钮定位，否则文件会加载失败。

例如，在文件顶层设置 `Options: {Page: anvil}`，铁砧页会将底材、追加材料和产物分别放在第 `20`、`22`、`24` 槽。酿造页面则用 `Role: INGREDIENT` 标记药材，`Role: CONTAINER` 标记药瓶，`Role: FUEL` 标记燃料。

## 固定槽位和自动分配区域

`Layout` 可以写 1～6 行，每行用引号括起，包含恰好 9 个字符。槽位从左上角的 `0` 开始，按行编号，六行箱子的最后一格是 `53`。

- 空格和未绑定图标的 `#` 表示留白。其他字符用来定位 `Icons` 中的同名图标，每个定位符只出现一次。`T`、`I` 等字母的功能由 `Usage` 和 `Button` 决定。
- 也可以直接给图标写 `Slot`。单字符键在 `Layout` 中出现时，布局里的位置优先。图标较多时可以用 `item-63` 等编号作为键，配合 `Slot` 或自动分配。
- `Options.Content-Slots` 用来安排没有固定位置的物品。`◀` 留给原料，`▶` 留给产物，空格和 `#` 留白，其他字符可放任一类。每行 9 个字符，行数要和 `Layout` 一致，省略 `Layout` 时为 6 行。

例如，在[压机的基础示例](./custom-recipes.md)顶层加入以下配置。`T` 固定工作站按钮，原料和产物依次放在第 `2` 和第 `6` 槽。这个示例单独使用，不要再叠加其他 `Layout` 或 `default-layout`。

```yaml
Layout: ['T        ']
Icons:
  T: {Usage: button, Button: workstation}
Options:
  Content-Slots: ['##◀###▶##']
```

## 在 YAML 中共享布局

将以下三个文件放在 `plugins/CraftEngineRecipe/recipes/my_pack/` 的相应子目录。先在 `layouts/press.yml` 中定义布局。`title` 可以按语言分别设置 MiniMessage 标题和 CraftEngine 图片标记。

```yaml
recipe-layouts:
  'cer-layout:my_pack/press/1':
    title: {zh_CN: '压机', en_US: 'Press'}
    options: {page: chest}
    layout: ['T  A   B ']
    icons:
      T: {usage: button, button: workstation}
      A: {usage: ingredient}
      B: {usage: result}
```

再在 `data/gold.yml` 中用同一个[布局地址](./addresses.md#layout-id)引用它。这样，其他压机配方也可以复用同一套槽位。

```yaml
layout-ref: 'cer-layout:my_pack/press/1'
language-scope: 'my_pack/press'
workstation:
  id: 'my_pack:press'
  icon: 'cer-item:minecraft/minecraft:anvil'
recipes:
  'my_pack:pressed_gold':
    icons:
      A: {display: 'cer-item:minecraft/minecraft:gold_ingot', amount: 9}
      B: 'cer-item:minecraft/minecraft:gold_block'
```

`layout-ref` 可以写在文件顶层，也可以在单条配方内覆盖。数据文件中绑定的每个图标键都要在共享布局的 `icons` 中声明。跨来源复用时，定义和引用都写完整的 `cer-layout:` 地址。

### 单独维护物品译文

最后在 `lang/zh_CN.yml` 中填写中文物品名和说明。`items` 下的键使用完整的 `cer-item:` 地址。增加其他语言时，另建文件并修改 `item-language` 和译文。

```yaml
item-language: zh_CN
scope: 'my_pack/press'
items:
  'cer-item:minecraft/minecraft:gold_block':
    name: '压制金块'
    lore: ['由压机压制']
```

`scope` 与数据文件的 `language-scope` 匹配，让同一物品在不同工作站使用不同文案。省略 `scope` 即提供通用译文。当前作用域中找不到该物品时，CER 会查找通用译文。同一作用域、物品和语言的 `name` 或 `lore` 只能各写一次。

单文件和分离格式可以并存。要让来源按目录导出，在 `config.yml` 中设置 `recipes.split-export: true`，重载配置并[重新导出来源](./recipe-data.md)。CER 会生成 `data/` 和 `layouts/`，有译文时还会生成 `lang/`。导出时按工作站划分作用域，各配方中不同的物品名和说明会留在对应图标上。设为 `false` 后，下次导出恢复单文件格式。

## 在 Java 中指定布局

在调用 `register` 前，可以对 [API 示例](./api.md)中的 `rule` 选用以下一种写法。将返回的新配方放进注册列表。

```java
ApiRecipe fixed = rule.withTemplate(DefaultRecipePage.GRID_3X3_1X1);
```

自定义图案可以通过 `RecipeLayout.patterned` 创建。

```java
RecipeLayout layout = RecipeLayout.patterned(List.of(
        "T◀◀◀#▶▶I#",
        "P###R###N"), "Press");
ApiRecipe custom = rule.withLayout(layout);
```

Java 图案有预设符号。`T` 是工作站，`◀` 是原料，`▶` 是产物，`I` 放备注，`#` 留空。`P`、`R`、`N` 分别是上一页、返回和下一页。带备注的配方建议保留 `I`，否则备注会占一个原料槽。
