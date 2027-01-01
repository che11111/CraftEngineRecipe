---
title: CER 的四种 ID
sidebar_label: CER 的四种 ID
description: 用铜块压机配方区分物品 ID、配方 ID、布局 ID 和工作站 ID，了解如何复制完整地址、引用共享布局和设置物品别名。
---

以[压机配方](#example)为例，9 个铜锭可以压成 1 个铜块。玩家想查**铜块有哪些做法**，用物品 ID。服主想改**压机这条做法**，用配方 ID。要调整**页面上的槽位**，找布局 ID。要把**所有压机配方归在一起**，用工作站 ID。

<div className="cer-id-table">

| ID | 完整地址示例 | 写在哪里 |
| --- | --- | --- |
| [物品 ID](#item-id) | `cer-item:minecraft/minecraft:copper_block` | `Display.Material`、`/cer openrecipe` |
| [配方 ID](#recipe-id) | `cer-recipe:recipes/demo:press/copper_block` | `Recipes` 下的键 |
| [布局 ID](#layout-id) | `cer-layout:recipes/demo/press` | `recipe-layouts` 下的键和 `layout-ref` |
| [工作站 ID](#station-id) | `cer-station:recipes/demo:press` | `Workstation.id` |

</div>

CER 把带类型和来源的完整 ID 称为**地址**。以 `cer-recipe:recipes/demo:press/copper_block` 为例，`cer-recipe:` 表示配方，`recipes` 是来源，第一个 `/` 后的 `demo:press/copper_block` 是来源内的 ID。这里的 `demo` 是命名空间。复制时保留大小写、冒号和后续路径。

**去哪里查 ID？** 在 [CER Web](./web.md) 的物品列表、配方页和工作站目录里，分别查看物品、配方和工作站地址。要找共享布局，打开[导出目录](./recipe-data.md)里的配方文件，从 `layout-ref` 找到 `recipe-layouts` 中的同名定义。

## 物品 ID {/* #item-id */}

`cer-item:<提供者>/<物品 ID>` 标识原料、产物或工作站图标所用的物品。提供者和物品命名空间可以不同，例如 `cer-item:craftengine/orchard:apple` 由 CraftEngine 提供，物品属于 `orchard` 命名空间。

管理员主手拿着目标物品，执行 `/cer itemid`。点击聊天栏里的按钮即可复制物品地址、复制打开配方的指令或直接查看配方。完整地址也可用于[自定义配方](./custom-recipes.md)和 [Java API](./api.md) 的 `ApiItem`。

要为在线玩家 Alex 打开铜块的制作方法，在游戏或控制台执行以下命令。最后一个参数只接受 `cer-item:` 地址，结果取决于玩家能看到的配方。两条命令都需要 `craftenginerecipe.admin` 权限。

```text
/cer openrecipe Alex cer-item:minecraft/minecraft:copper_block
```

有些物品用路径区分具体变体。对于带纹理的头颅和药水，建议直接复制手持物品的地址。

<div className="cer-id-table">

| 物品 | 完整地址 |
| --- | --- |
| 普通玩家头颅 | `cer-item:minecraft/minecraft:player_head` |
| 使用 Mojang 皮肤纹理的头颅 | `cer-item:minecraft/minecraft:player_head/texture/<纹理哈希>` |
| 延长版迅捷喷溅药水 | `cer-item:minecraft/minecraft:splash_potion/potion/minecraft/long_swiftness` |
| 仅附有锋利 V 的附魔书 | `cer-item:minecraft/minecraft:enchanted_book/minecraft/sharpness/5` |

</div>

## 配方 ID {/* #recipe-id */}

`cer-recipe:<来源>/<配方 ID>` 标识一条获取途径。同一个铜块可以在工作台合成，也可以由压机产出。两条配方各有自己的 ID，产物共用一个物品 ID。同理，CustomFishing 的 `cer-recipe:customfishing/customfishing:lava_loots/overworld_loots/diamond` 标识从熔岩鱼获池钓到钻石的途径，产物仍是 `cer-item:minecraft/minecraft:diamond`。

- 在普通手写文件里，`Recipes` 下的 `demo:press/copper_block` 默认属于 `recipes` 来源。把文件移到 `recipes/id_demo/` 不会把来源改成 `id_demo`。
- 在[扩展管理的目录](./recipe-data.md)里，来源由扩展注册。若写完整地址，来源必须与目录所属的扩展一致。
- YAML 中的局部配方 ID 使用 `命名空间:路径`，同一来源下必须唯一。不同来源可以使用相同的局部 ID。遇到 `duplicate recipe id` 时，按日志里的完整地址检查两个文件中的配方键。
- 通过 [Java API](./api.md) 注册时，来源由 `register` 的第二个参数指定。`ApiRecipe` 的第一个参数只写局部路径，例如 `transform/minecraft/oak_planks`。

## 布局 ID {/* #layout-id */}

`cer-layout:<来源>/<布局 ID>` 用来复用页面排版。先在 `recipe-layouts` 下定义布局，再把完全相同的键写进 `layout-ref`。每个共享布局只定义一次，多条配方都能引用它。修改共享布局会影响所有引用它的配方。

`Layout` 里的字符表示槽位，`options.default-layout` 中的 `3x3-1x1` 等值用于选择内置模板。只用自动排版时可以省略共享布局 ID。详见[配方布局](./layouts.md)。

## 工作站 ID {/* #station-id */}

`cer-station:<来源>/<工作站 ID>` 决定配方归在哪个[工作站](./workstations.md)。示例里 `workstation.id` 指向压机，`icon` 用铁砧物品供玩家查询，`display-icon` 可以另外指定配方页图像。替换图标时保留工作站 ID，就能维持原来的分组。

多个来源也能共用工作站。例如原版和 CraftEngine 的自然生成配方都归到 `cer-station:minecraft_worldgen/minecraft_worldgen:natural_generation`，各条配方仍保留自己的来源。编辑导航时沿用 CER 生成的工作站 ID。

## 把四种 ID 写进同一条配方 {/* #example */}

在 `plugins/CraftEngineRecipe/recipes/id_demo/` 下保存以下两个文件。这个例子只添加展示页。先在 `layout.yml` 定义压机布局，`T` 是工作站按钮，`A` 放原料，`B` 放产物。

```yaml
recipe-layouts:
  'cer-layout:recipes/demo/press':
    layout: ['         ', ' T A   B ', '         ']
    icons:
      T: {usage: button, button: workstation}
      A: {usage: ingredient}
      B: {usage: result}
```

再在 `copper.yml` 引用布局，指定工作站和配方，给 `A`、`B` 填入物品。

```yaml
layout-ref: 'cer-layout:recipes/demo/press'
workstation:
  id: 'cer-station:recipes/demo:press'
  name: '压机'
  icon: 'cer-item:minecraft/minecraft:anvil'
recipes:
  'cer-recipe:recipes/demo:press/copper_block':
    icons:
      A: {display: 'cer-item:minecraft/minecraft:copper_ingot', amount: 9}
      B: 'cer-item:minecraft/minecraft:copper_block'
```

保存后执行 `/cer reload recipe`。查询铜块的制作方法，或右键铜锭查看用途，都应能找到压机页。要添加另一种金属，在 `recipes` 下新增一个配方键并填写新的 `A` 和 `B` 即可，布局和工作站都能沿用。

## 物品快照和别名 {/* #aliases */}

CER 会比对不同来源记录的物品数据。如果一份数据同时对应正式物品 ID 和以 UUID 标记的快照，CER 优先使用正式 ID。例如其他扩展记录的面团快照可以和 `cer-item:pylon/pylon:dough` 共用配方与用途。两种地址都能查询。只有快照时，CER 保留快照地址。

CustomFishing 重新导出时，若有旧鱼获地址需要映射，会生成 `recipes/customfishing/item-aliases.yml`。旧地址仍可用于配方和 `/cer openrecipe`。自己维护的别名请写到 `plugins/CraftEngineRecipe/recipes/item-aliases.yml`，避免被来源重导出覆盖。

```yaml
item-aliases:
  'cer-item:legacy/legacy:fruit/apple': 'cer-item:craftengine/orchard:red_apple'
  'cer-item:legacy/legacy:fruit/*': 'cer-item:craftengine/orchard:*'
```

这里 `apple` 命中精确规则，指向 `orchard:red_apple`。`pear` 命中通配规则，指向 `orchard:pear`。

- 提供者里的 `*` 只匹配提供者，物品 ID 里的 `*` 可以匹配多级路径。目标里的 `*` 按顺序填入匹配结果。目标不含 `*` 时，所有匹配项都指向同一物品。
- 精确匹配优先。通配规则中固定字符越多，优先级越高。优先级相同且有重叠的规则必须指向同一个固定物品。
- 别名可以连续指向其他地址，最终应落在有效物品上。CER 会检查循环引用。
