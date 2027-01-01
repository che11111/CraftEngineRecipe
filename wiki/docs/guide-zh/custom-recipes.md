---
title: 自定义展示配方
sidebar_label: 自定义配方
---

用 YAML 可以给 CER 添加配方页面，实际合成仍由服务端或来源插件处理。需要从插件代码发布配方时，参见 [Recipe API](./api.md)。

## 添加一条配方

在 `plugins/CraftEngineRecipe/recipes/my_pack/press.yml` 中保存下面的内容。这里用铁砧作为压机图标，展示 9 个铁锭压成 1 个铁块。

```yaml
enabled: true
Workstation:
  id: 'my_pack:press'
  name: '<gold>压机'
  icon:
    Material: 'minecraft:anvil'
Recipes:
  'my_pack:pressed_iron':
    Icons:
      a:
        Usage: ingredient
        Amount: 9
        Display:
          Material: 'minecraft:iron_ingot'
      b:
        Usage: result
        Display:
          Material: 'minecraft:iron_block'
```

保存后等待自动重载，或执行 `/cer reload recipe`。查看铁块的制作配方或铁锭的用途，找到工作站为“压机”的页面。

- 手写配方请放在独立目录。重新导出来源时，CER 会替换该来源的目录。
- 也可以复制 `plugins/CraftEngineRecipe/example/recipes/recipes-example.yml` 到 `recipes/my_pack/soup.yml`，再改成 `enabled: true`。CER 会跳过 `example/`、`examples/` 目录和 `example.yml`、`example-*.yml`、`*-example.yml` 等示例文件，复制时要改名。
- CER 递归读取 `.yml` 和 `.yaml`。同一文件里的配方默认共用顶层 `Workstation`。`Recipes` 下的普通配方键使用 `命名空间:路径`，例如 `my_pack:pressed_iron`，并在同一来源内保持唯一。普通手写文件默认归入 `recipes` 来源，也可以用[完整配方地址](./addresses.md#recipe-id)指定来源。

每条配方至少要有一个产物。给单条配方设置 `Permission: server.recipes.special` 可以限制查看权限。把 `enabled: false` 写在配方键下可停用该条配方，写在文件顶层则停用整份文件。

## 配置图标

每个图标都要写 `Usage`。省略布局时，CER 会自动安排原料和产物。需要固定位置或添加按钮时，参见[配方布局](./layouts.md)。

| Usage | 用途 | 常用字段 |
| --- | --- | --- |
| `ingredient` | 原料 | `Amount` 设数量，`Choices` 列出可替代的物品 |
| `result` | 产物 | `Amount` 设数量，`Note` 在物品描述中补充说明 |
| `decoration` | 装饰 | `Display` 控制图标，不计入所需原料 |
| `button` | 操作按钮 | `Button` 可填 `workstation`、`information`、`previous`、`back`、`next` |

### 原料与候选物品

`Amount` 是正整数，默认值为 `1`。单一原料直接写 `Display`。同一项 `Choices` 中的物品可以互相替代，需要同时投入的物品则分成多个图标。设置 `Usage: ingredient` 时，可在同级填写 `Role`，取值包括 `INGREDIENT`（默认原料）、`TOOL`（工具）、`CONTAINER`（容器）、`FUEL`（燃料）或 `INFO`（仅展示）。

例如，下面这个原料槽要求 2 个胡萝卜或 2 个马铃薯。把它放在某条配方的 `Icons` 下。

```yaml
a:
  Usage: ingredient
  Amount: 2
  Choices:
    - Display: {Material: 'minecraft:carrot'}
    - Display: {Material: 'minecraft:potato'}
```

### 物品外观

- `Display.Material` 接受原版物品 ID、CraftEngine 物品 ID、Bukkit 材质名（如 `gray stained glass pane`）或[完整物品地址](./addresses.md#item-id)。要引用其他插件的物品，可以手持该物品执行 `/cer itemid`，再复制 `cer-item:` 地址。
- `Display.Name` 和 `Display.Lore` 支持 MiniMessage。省略 `Lore` 会保留原物品说明，填写 `Lore: []` 会清空说明。
- 如果需要保留第三方物品的完整外观，在 `Display` 下添加与 `Material` 同级的 `Data`。`Display.Data` 接受 Paper 的 `ItemStack.serializeAsBytes()` 生成的字节数据，可写为 Base64 字符串或 YAML 的 `!!binary`。

## 添加按钮和装饰

把下面这段加到压机文件的顶层，与 `Workstation` 和 `Recipes` 同级。`a` 和 `b` 沿用原来的原料和产物。新增的活塞可以左键查看制作配方，右键无操作。

```yaml
Title: '<gold>压机'
Layout:
  - '    T    '
  - ' a  c  b '
  - '    I    '
Icons:
  T: {Usage: button, Button: workstation}
  I:
    Usage: button
    Button: information
    Information: ['<gray>每次压制消耗 9 个铁锭。']
  c:
    Usage: decoration
    Display: {Material: 'minecraft:piston'}
    Query-Recipe: true
    Query-Usage: false
```

`Title` 支持 MiniMessage。写成列表时，CER 只用第一项。每条配方继承顶层的 `Title`、`Layout`、`Workstation` 和 `Icons`，可以在配方内替换这些设置。单条配方的 `Icons` 会逐个替换同名图标，其他图标继续沿用。跨文件复用时参见[共享布局和物品译文](./layouts.md)。

### 点击查询

`Query-Recipe` 控制左键查看制作配方，`Query-Usage` 控制右键查看用途。原料、产物和工作站默认开启两项，装饰和 `Role: INFO` 默认关闭。可以按名称和 ID 搜索装饰物品。只有在配方中充当原料或工作站的物品，才能通过用途查询找到这条配方。

- `Workstation.icon` 指定目录图标和点击查询的物品。`Workstation.display-icon` 可单独更换配方页上的图像。使用放大图标（如 Slimefun 工作站）时，以工作站按钮为左上角留出 2×2 的空间，四格共享点击行为。
- 工作站的两个查询开关可以写在 `Workstation` 下，也可在 `Button: workstation` 的图标中覆盖。使用结构化配方格式时，`workstation`、`ingredients`、`results`、`decorations` 各条目使用小写的 `query-recipe` 和 `query-usage`。

## 更新旧手写菜单

将图标下的 `Ingredient`、`Result`、`Decoration` 分别改为 `Usage: ingredient`、`Usage: result`、`Usage: decoration`。把原先嵌套的 `Amount`、`Choices`、`Role`、`Note` 等字段移到与 `Usage` 同级。旧物品地址换成 `cer-item:<来源>/<物品 ID>`。跨来源引用布局时，定义和引用都填写完整的 `cer-layout:<来源>/<布局 ID>`。

## 自动重载

`config.yml` 默认启用自动重载。轮询间隔的单位是 tick，允许范围为 10～200。

```yaml
recipes:
  auto-reload: true
  poll-interval: 20
```

CER 会等连续两次轮询得到相同的文件状态后再加载。若 YAML 解析失败，上一份有效数据会继续生效。根据控制台提示的文件名和字段路径修正后再次保存即可。

其他插件可以先写入临时文件，再原子替换目标 YAML。要从运行中的插件采集配方，参见[开发来源扩展](./extension-development.md)。
