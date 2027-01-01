---
title: 指令与操作
sidebar_label: 指令与操作
---

## 玩家指令

`/cg` 和 `/browser` 都是 `/cer` 的别名，也可以带子指令。

| 指令 | 用途 |
| --- | --- |
| `/cer` | 打开菜单。启用位置记忆时可恢复上次浏览的页面 |
| `/cer items` | 按物品分类浏览 |
| `/cer craft`、`/cer table` | 按[工作站](./workstations.md)浏览产物 |
| `/cer search` | 打开[物品搜索](./search.md) |
| `/cer hand` | 查询主手物品的制作方法 |
| `/cer target` | 查询准星所指方块的制作方法，最远 6 格 |
| `/cer getbook` | 在功能启用时领取 [CER 配方书](./menus.md) |
| `/cer open <样式包>` | 临时使用已启用的样式打开菜单，例如 `/cer open wood` |

## 菜单操作

| 操作 | 结果 |
| --- | --- |
| 潜行时按交换副手键，默认 `Shift+F` | 与 `/cer` 相同。全局快捷键默认关闭 |
| 左键 / 右键物品 | 查看制作方法 / 查看用途 |
| 左键 / 右键查询按钮 | 查询主手物品 / 准星方块 |
| 左键 / 右键搜索按钮 | 输入关键词 / 切换背包可制作视图 |
| 左键 / 右键工作台按钮 | 切换工作站视图 / 打开个性化设置（需启用） |
| 在配方窗口外左键 / 右键 | 返回上一步 / 直接回到原来的浏览页 |
| `Esc` | 关闭菜单 |

快捷键跟随客户端的按键绑定。管理员在 `config.yml` 中设为 `hotkey.enabled: true` 并执行 `/cer reload config` 后，玩家可在个性化设置中单独关闭。单按交换副手键仍可正常交换物品。

## 管理员指令

以下操作需要 `craftenginerecipe.admin`，OP 默认拥有。打开管理页面和查询主手 ID 需要在游戏里执行。

| 指令 | 用途 |
| --- | --- |
| `/cer manage` | 打开管理首页 |
| `/cer manage applied` | 编辑已应用的[分类](./categories.md)、顺序和隐藏规则 |
| `/cer manage unapplied` | 检查并应用新发现的命名空间 |
| `/cer manage work-station` | 管理工作站目录、顺序和按钮，也可用 `workstation` 或 `workstations` |
| `/cer manage integrations` | 管理[插件适配与分类预设](./integrations.md)。从控制台执行会向在线管理员重发配置提示 |
| `/cer manage menu-packs` | 预览和切换菜单包。带 `enable`、`disable` 或 `default` 参数时也支持控制台，详见[菜单自定义](./menus.md) |
| `/cer itemid` | 显示主手物品的 CER 地址，可直接复制地址或打开配方的指令 |
| `/cer openrecipe <玩家名> <CER物品地址>` | 为在线玩家打开该物品的制作方法，按目标玩家的可见范围查询，支持控制台 |
| `/cer givebook <玩家名>` | 向在线玩家发放配方书，需启用配方书，支持控制台 |

例如，手持工作台执行 `/cer itemid`，复制聊天栏中的指令，把玩家名改为在线的目标玩家。

```text
/cer openrecipe Alex cer-item:minecraft/minecraft:crafting_table
```

[物品地址](./addresses.md#item-id)格式为 `cer-item:<提供者>/<物品ID>`。自定义物品建议直接复制，避免把提供者和命名空间混淆。

管理员在普通浏览页面把鼠标移到可领取的物品图标上，按中键或交换副手键可获得 1 个物品。在管理页面，这两个键用于编辑条目。

## 重载和导出

下表中的指令及诊断指令均可从控制台执行。控制台输入时省略开头的 `/`。**重新导出会替换整个来源目录**，操作前请备份手动修改的文件。来源 ID 和自动导出选项见[配方导出与刷新](./recipe-data.md)。

| 变更 | 操作 |
| --- | --- |
| 普通配置、语言、菜单布局或工作站导航 | `/cer reload config`，通常无需重建配方索引 |
| 手动修改 `recipes/` 下的 YAML | 默认自动检测。需要立即刷新时执行 `/cer reload recipe`，重读文件并按配置尝试补导缺失的来源 |
| 来源插件中的配方变了，已有导出文件需要更新 | `/cer export <来源>` 或 `/cer export all`。按 Tab 查看来源 ID。重新导出会更新该来源的文件 |
| 手动修改分类文件或需要完整刷新 | `/cer reload all`，重建分类和索引。已有来源是否重新导出取决于各自的配置 |
| CraftEngine 内容包或已发布的子包资源变化 | `/ce reload all`。默认会触发 CER 刷新 CraftEngine 来源 |
| 网页配置、翻译或公开范围 | 安装 [CER Web](./web.md) 后执行 `/cerweb export`，根据当前索引重新生成静态站点 |

## 诊断

| 指令 | 用途 |
| --- | --- |
| `/cer debug status` | 查看运行环境、索引版本、内存、扩展及来源状态 |
| `/cer debug sources` | 查看来源版本、模式、文件和失败原因 |
| `/cer debug integrity` | 检查重复配方 ID 以及产物、用途索引的关联 |
| `/cer debug performance [reset]` | 查看性能统计，附加 `reset` 可重置统计 |
| `/cer debug recipes` | 导出配方诊断 JSON |
| `/cer debug report` | 导出综合诊断 JSON 报告 |
