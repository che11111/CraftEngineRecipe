---
title: 更新插件
sidebar_label: 更新插件
---

升级时请保留整个 `plugins/CraftEngineRecipe/` 数据目录。主插件和来源扩展各自发布，先核对[服务端版本](./requirements.md)和[扩展兼容性](./extensions.md)，再决定需要替换哪些 JAR。

## 停服备份和替换

1. 停服，把旧主插件 JAR 和完整的 `plugins/CraftEngineRecipe/` 复制到 `plugins/` 之外。确认备份包含配置、`extensions/`、`extdata/`、`navigation/`、`recipes/`、`item/`、`resources/`、`lang/` 和玩家设置数据库 `player-preferences.db`（如有）。若同步更新其他插件或内容包，也要备份对应的文件和数据。
2. 在 `plugins/` 中用新版 JAR 替换 CER 主插件，主插件只留一个版本。已安装 [CER Web](./web.md) 时，单独检查它与新版本的兼容性。
3. 检查 `plugins/CraftEngineRecipe/extensions/`。每个来源保留一个兼容的扩展 JAR。**只更新主插件不会更新已有扩展目录**，即使目录为空或缺少随附扩展，CER 也不会补装。可从对应版本的扩展包或主插件 JAR 的 `META-INF/cer-embedded-extensions/` 中取得随附扩展。
4. 旧版配置跨越多个版本时，先在测试服对照新版生成的文件，按下节迁移，再完整启动正式服。更换主插件 JAR 后必须重启，替换扩展 JAR 后也建议重启。

## 核对旧版数据

以下路径相对于 `plugins/CraftEngineRecipe/`。

| 旧版内容 | 更新时怎么处理 |
| --- | --- |
| 根目录的 `categories.yml` 或已应用分类下的 `entries` | 将需要的命名空间、权限、隐藏规则和按钮合并到 `navigation/categories.yml` 的 `tree` 列表。待应用文件 `navigation/categories-unapplied.yml` 仍然用 `entries`，详见[分类管理](./categories.md) |
| 集中的 `integrations.yml` | 逐个来源核对 `extdata/<来源 ID>/integration.yml` 中的 `mode`、来源选项和预设。也可在 `/cer manage integrations` 中重新确认启用状态 |
| 手工修改过的导出文件 | 重新导出会替换该来源的整个目录。先检查各来源的 `reexport-on-reload` 和 `reexport-craftengine-on-ce-reload`，并保留一份独立备份。建议将手写配方放在 `recipes/my_pack/` 等独立目录，见[配方导出与刷新](./recipe-data.md) |

## 更新菜单资源

CER 通过 `.cer-resource-state.yml` 识别本地修改。更新资源时会补齐缺失文件、更新未修改的旧文件，并保留已修改的文件。自定义过的文件需要与新版逐项对照，手动合并新增内容。

请在 `plugins/CraftEngineRecipe/resources/` 中维护[菜单样式与自定义](./menus.md)，保留资源状态文件。CER 会重建 `plugins/CraftEngine/resources/CraftEngineRecipe/subpacks/` 发布目录，直接改动该目录的内容可能丢失。资源更新后执行 `/ce reload all`，让玩家重新下载资源包。

## 验证和回退

- 启动后执行 `/cer debug status` 和 `/cer debug sources`，检查运行版本、索引和各来源状态。
- 只更新现有配方 YAML 时可用 `/cer reload recipe`。若来源插件的配方已变，待其加载完成后按需执行 `/cer export <来源>`，例如 `/cer export craftengine`。
- 用普通玩家账号检查分类、搜索、配方、用途和个性化设置。若需要回退，先停服，另存当前数据，再从同一次备份恢复主插件、扩展和数据目录。同步更新过的依赖和内容包也应恢复到匹配的版本。
