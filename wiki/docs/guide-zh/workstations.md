---
title: 工作站管理
sidebar_label: 工作站管理
---

游戏里的“按合成器浏览”按制作方式归类配方。执行 `/cer craft` 或 `/cer table`，选择一个目录和工作站，即可查看它能产出哪些物品。

- **左键产物**查看该工作站制作它的配方。同一工作站内的相同产物合并为一个图标。
- **右键产物**查看它作为材料的用途，结果可以来自其他工作站。
- 想从所有可见物品里找配方，使用[全局搜索](./search.md)。

## 在游戏内整理目录

管理员执行 `/cer manage work-station` 进入“合成器管理”。也可以用 `/cer manage workstation` 或 `/cer manage workstations`。

| 对象 | 操作 |
| --- | --- |
| 工作站 | Shift + 左键向前移动，Shift + 右键向后移动。按交换副手键（默认 `F`）可选择或新建目标目录，确认后移入 |
| 目录 | 左键打开。按交换副手键移动整个目录及其子项。顶层目录还可用 Shift + 左右键调整顺序 |
| 自定义按钮 | 右键编辑，Shift + 左右键在同一目录内调整顺序 |

## 手动调整顺序

`plugins/CraftEngineRecipe/navigation/workstations.yml` 负责导航。按 `tree` 中的顺序列出工作站、目录和[自定义按钮](./menus.md)。目录可指定 `icon`、`name` 和 `lore`。在 `children` 中还可以嵌套目录。

下面把熔炉、高炉和烟熏炉收进原版目录下的“炉具”。请在现有文件中移动这些条目，保留其他工作站及 CER 写入的 `cer-managed-by` 标记。手动修改后执行 `/cer reload config`。

```yaml
tree:
  - folder: minecraft
    icon: minecraft:crafting_table
    name:
      zh_CN: 原版工作站
      en_US: Vanilla Workstations
    children:
      - id: minecraft:crafting
      - folder: furnaces
        icon: minecraft:furnace
        name:
          zh_CN: 炉具
          en_US: Furnaces
        children:
          - id: minecraft:smelting
          - id: minecraft:blasting
          - id: minecraft:smoking
```

工作站条目填写配方中指定的[工作站 ID](./addresses.md#station-id)。例如，熔炉图标是 `minecraft:furnace`，熔炼配方的工作站 ID 是 `minecraft:smelting`。编辑扩展工作站时沿用 CER 生成的 ID，图标和名称由工作站定义提供。每个工作站只列一次，重复 ID 只保留第一项。

## 自动发现和可见性

CER 刷新配方索引时会补入新发现的工作站，保留已有顺序。未指定目录时，原版工作站归入 `minecraft`，扩展工作站优先使用扩展建议的目录，其余归入 `other`。手动删除仍有来源的条目后，它可能再次出现。

如果管理页有工作站，玩家页却看不到，请检查以下两项。

1. 用 `/cer debug sources` 确认[来源扩展](./extensions.md)已启用且配方已载入。如果要添加自己的工作站和配方，请在[自定义配方](./custom-recipes.md)中定义 `Workstation`，只写导航 ID 无法创建配方。
2. 用普通玩家账号检查产物的[分类权限及隐藏规则](./categories.md)和配方访问权限。扩展工作站通常需要至少一条对该玩家可见的配方才会显示。内置的八种原版工作站即使暂时没有可见产物，也会保留入口。
