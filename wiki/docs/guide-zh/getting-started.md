---
title: 快速开始
sidebar_label: 快速开始
---

本文以首次安装 CraftEngineRecipe（CER）为例，带你把一个物品包开放给玩家。已有 CER 数据时，请先看[更新插件](./updating.md)。

## 安装并启动

1. 按[环境要求](./requirements.md)选择主插件。先确认 CraftEngine 能正常加载要展示的物品、分类和配方。
2. 停服，将匹配的 CER 主插件 JAR 放进 `plugins/`。**让 CER 自己创建 `plugins/CraftEngineRecipe/extensions/`**。如果提前建好目录，即使目录为空，CER 也不会自动安装随附扩展。
3. 启动服务器，等待控制台显示 `CraftEngineRecipe 数据就绪`。首次创建扩展目录时，CER 会安装并默认启用 CraftEngine 配方、CraftEngine 耕地和原版耕地三个扩展。
4. 如需额外来源，按下节安装扩展。安装完成后执行 `/ce reload all`，确认 CraftEngine 成功生成资源包，并让玩家接受新包。

## 接入其他配方来源（可选）

例如，要展示农夫乐事的烹饪锅配方，先按[插件适配](./integrations.md)选择与普通版或 Pro 版匹配的扩展。

1. 停服，把来源插件放进 `plugins/`，把对应的[来源扩展](./extensions.md)放进 `plugins/CraftEngineRecipe/extensions/`，然后启动服务器。
2. 以 OP 或拥有 `craftenginerecipe.admin` 权限的玩家身份执行 `/cer manage integrations`。检查来源状态，按需启用适配和分类预设。设置保存在 `plugins/CraftEngineRecipe/extdata/<来源 ID>/integration.yml`。
3. 等待配方索引构建完成。可用 `/cer debug sources` 查看来源状态和导出文件。

## 让玩家看到分类

启用来源后，还要检查玩家能否看到对应的分类。默认配置已有 `minecraft` 和 `default`，部分扩展还会在启用时应用分类预设。

1. 在游戏内以管理员身份执行 `/cer manage applied`。如果目标命名空间已在列表中，右键检查可见性和权限即可。
2. 如果未找到，执行 `/cer manage unapplied`。新发现的命名空间默认仅管理员可见。右键编辑，选择玩家可见（`player`）并保存，再用中键应用。
3. 用普通玩家账号执行 `/cer items`，找到目标分类。左键点击物品查看配方，右键查看用途。

### 手动配置

也可以编辑 `plugins/CraftEngineRecipe/navigation/categories.yml`。下面示例只展示一个条目。请把它合并到已有的 `tree` 列表中，保留原有条目和缩进。若该命名空间已存在，直接修改原条目。

```yaml
tree:
- id: farmersdelight
  visibility: player
  permission: ''
```

从 `navigation/categories-unapplied.yml` 的 `entries` 列表查找实际命名空间。对于分类 `farmersdelight:food`，这里填 `farmersdelight`。保存后执行 `/cer reload all`。完整重载可能按配置重新导出配方，请先备份手工修改的导出文件。

CER 可用 `folder` 和 `children` 整理菜单目录。物品包内部的子分类由 CraftEngine 的 `configuration/categories.yml` 定义，详见[分类管理](./categories.md)。

## 开始浏览

玩家可用 `/cer` 打开菜单，`/cer craft` 按工作站浏览，`/cer search` 搜索物品。默认可右键“切换工作台”打开个性化设置，选择九种界面语言之一。配方书启用时可用 `/cer getbook` 领取。

`Shift+F` 快捷键默认关闭。需要时在 `config.yml` 中将 `hotkey.enabled` 设为 `true`，再执行 `/cer reload config`。更多操作见[指令与操作](./commands.md)，菜单显示异常时请看[常见问题](./troubleshooting.md)。
