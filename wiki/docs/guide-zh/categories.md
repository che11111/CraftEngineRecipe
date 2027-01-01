---
title: 分类管理
sidebar_label: 分类管理
---

## 把新内容开放给玩家

CER 会把新发现且没有配置的命名空间放入未应用列表，默认可见性为 `admin`。**应用时会保留当前权限**，所以只点击应用，普通玩家可能仍然看不到分类。

1. 执行 `/cer manage unapplied`，找到内容包的命名空间。
2. 右键编辑。向所有玩家开放时选择 `player`，仅向指定玩家开放时选择 `permission` 并填写权限节点。保存设置。
3. 中键点击该条目，将其加入已应用列表。执行 `/cer manage applied` 检查顺序和隐藏规则。
4. 用普通玩家账号执行 `/cer items` 和 `/cer search` 验证。OP 和拥有 `craftenginerecipe.admin` 的玩家会通过可见性检查。

如果命名空间已经在已应用列表中，直接右键修改可见性即可。另见[管理指令](./commands.md)和[界面图库](../gallery-zh.md)。

## 管理页操作

把鼠标移到**命名空间**图标上操作。交换副手键默认为 `F`，丢弃键默认为 `Q`。

| 操作 | 未应用 | 已应用 |
| --- | --- | --- |
| 左键 | 浏览分类 | 浏览分类 |
| 右键 | 编辑设置 | 编辑设置 |
| 中键 / 创造模式选取键 | 应用 | 打开隐藏规则 |
| Shift + 左键 | 打开隐藏规则 | 向前移动 |
| Shift + 右键 | 编辑设置 | 向后移动 |
| 交换副手键 | — | 选择或新建目标目录 |
| 丢弃键 | — | 移回未应用列表 |

进入命名空间后，左键分类可查看并逐个切换物品的显示状态，右键可隐藏或恢复整个分类。Shift + 左键或右键可批量切换该分类的直属物品。对顶层分类或目录按交换副手键，可以单独移动该分类或整组移动目录。

## 配置 CER 导航目录

以下路径相对于 `plugins/CraftEngineRecipe/`。

| 文件 | 用途 |
| --- | --- |
| `navigation/categories.yml` | 已应用条目。按 `tree` 列表顺序显示，目录用 `folder` 命名，`children` 可包含命名空间、子目录和[自定义按钮](./menus.md) |
| `navigation/categories-unapplied.yml` | 未应用条目，使用平铺的 `entries` 列表 |
| `example/navigation/categories-example.yml` | 字段和按钮示例，供复制参考 |

例如，把 `farmersdelight` 放进“美食”目录，只对有 `cer.food` 权限的玩家和管理员开放。将示例中的目录合并到现有的 `tree` 下，已存在的命名空间应移动原条目，避免重复。分类 ID 请按实际内容包替换。手动修改分类文件后执行 `/cer reload all`。

```yaml
tree:
  - folder: food
    icon: minecraft:apple
    name:
      zh_CN: 美食
      en_US: Food
    children:
      - id: farmersdelight
        visibility: permission
        permission: cer.food
        hide-inaccessible: true
        hidden-categories:
          - farmersdelight:gui
        hidden-items:
          - category: farmersdelight:item_display
            items:
              - '*'
```

示例隐藏了 `farmersdelight:gui` 入口和这条浏览路径，但保留了 `farmersdelight:item_display` 入口，只隐藏它的直属物品。星号必须写成 `'*'`。要隐藏单个物品，请改填完整物品 ID。子分类和其他路径需要分别设置，`hidden-categories` 仅接受完整分类 ID。

## 可见性和筛选

| 字段 | 用途 |
| --- | --- |
| `visibility` | `player` 向所有玩家开放，`admin` 仅向管理员开放，`permission` 要求填写非空的 `permission` 节点 |
| `hide-inaccessible: true` | 无权限时隐藏入口并释放槽位 |
| `category-entry: false` | 不在物品分类页显示入口。有权限的玩家仍可搜索相关配方、查询主手或准星物品、浏览工作站产物 |
| `hidden-rules-affect-workstations` | 默认为 `true`。设为 `false` 可在工作站筛选原生配方时跳过该命名空间的分类和物品隐藏规则，配方本身仍受可见性限制 |
| `hide-items-without-recipes: true` | 隐藏既没有产出配方，也没有作为材料参与配方的物品 |
| `sort-by-namespace: true` | 先按物品命名空间排序，再按 ID 路径排序 |

这些设置只影响 CER 展示和查询。隐藏一个分类不会删除物品、限制实际合成或移除其他可见配方中的原料。

## CraftEngine 内容包内的子分类

CER 目录用于整理菜单入口。要在内容包内部组织物品，请在该包的 `configuration/categories.yml` 中定义子分类，在父分类的 `list` 中用带引号的 `'#命名空间:分类ID'` 引用。例如，假设包内已定义下列图标与物品。

```yaml
categories:
  mypack:root:
    name: "<white>我的物品包</white>"
    icon: mypack:icon
    list:
      - '#mypack:food'
      - '#mypack:tools'

  mypack:food:
    name: "<white>食物</white>"
    hidden: true
    icon: mypack:apple
    list:
      - mypack:apple
      - mypack:bread

  mypack:tools:
    name: "<white>工具</white>"
    hidden: true
    icon: mypack:knife
    list:
      - mypack:knife
```

`hidden: true` 避免子分类在顶层重复出现，父分类仍能通过引用显示它。执行 `/ce reload all`，再在 CER 中应用 `mypack` 并设置可见性。按制作方式整理目录请参阅[工作站管理](./workstations.md)。
