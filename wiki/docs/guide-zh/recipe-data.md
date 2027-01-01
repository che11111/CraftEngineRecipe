---
title: 配方导出与刷新
sidebar_label: 配方导出与刷新
---

**改了来源插件里的配方**，先等该插件加载新配置，再执行 `/cer export <来源 ID>`。**改了 CER 的配方 YAML**，等自动重载或执行 `/cer reload recipe` 即可。以下命令需要 `craftenginerecipe.admin` 权限，文件路径相对于 `plugins/CraftEngineRecipe/`。

:::warning[重导出会替换整个来源目录]
例如 `/cer export farmersdelight` 会替换 `recipes/farmersdelight/`，包括你在其中新增和改过的文件。自动重导出也会替换目录。操作前先备份，建议把[手写配方](./custom-recipes.md)放在 `recipes/my_pack/` 等独立目录。
:::

## 选择刷新方式

| 场景 | 操作 |
| --- | --- |
| 修改了来源插件的数据 | 等待来源就绪，运行 `/cer export <来源 ID>`。CER 导出该来源并刷新索引。 |
| 修改了 `config.yml` 或 `extdata/<来源 ID>/integration.yml` | 先运行 `/cer reload config`。如果改了导出选项，等重载完成后再导出对应来源。 |
| 编辑了 `recipes/` 下的 YAML | 运行 `/cer reload recipe` 重读文件、重建索引，并按配置补导尚无配方文件的来源。 |
| 更新多个来源 | `/cer export all` 会尝试所有已加载的扩展来源。停用、缺少依赖或未就绪的来源可能列在失败项中。 |
| 需要完整重载 | `/cer reload all` 重载配置、扩展、分类和配方。部分来源会按配置重新导出。 |
| 要刷新公开网页 | 等配方索引更新后，用独立的 [CER Web](./web.md) 插件执行 `/cerweb export`，权限见该页。 |

例如，调整箱子商店的收录范围后，执行 `/cer reload config`，等完成后再执行 `/cer export quickshop_hikari`。如果只改了商店价格，直接执行第二条命令即可。

## 确认来源 ID 和目录

输入 `/cer export`，再按空格和 Tab 查看已加载的来源 ID，或查阅[插件适配表](./integrations.md)。扩展文件名和配方目录可能与 ID 不同。配置始终使用 `extdata/<来源 ID>/integration.yml`。

| 扩展名（省略 `cer-ext-` 和版本） | 导出命令 | 输出目录 |
| --- | --- | --- |
| `craftengine` | `/cer export craftengine` | `recipes/craftengine/` |
| `craftengine-cultivation` | `/cer export craftengine_cultivation` | `recipes/craftengine-cultivation/` |
| `craftengine-worldgen` | `/cer export craftengine_worldgen` | `recipes/craftengine_worldgen/` |
| `craftorithm` | `/cer export craftorithm` | `recipes/craftorithm/` |
| `customcrops` | `/cer export customcrops` | `recipes/customcrops/` |
| `customfishing` | `/cer export customfishing` | `recipes/customfishing/` |
| `farmersdelight` | `/cer export farmersdelight` | `recipes/farmersdelight/` |
| `farmersdelightpro` | `/cer export farmersdelightpro` | `recipes/farmersdelightpro/` |
| `kaleidoscope` | `/cer export kaleidoscope` | `recipes/kaleidoscope/` |
| `mekanized` | `/cer export mekanized` | `recipes/mekanized/` |
| `minecraft-cultivation` | `/cer export minecraft_cultivation` | `recipes/minecraft-cultivation/` |
| `minecraft-fishing` | `/cer export minecraft_fishing` | `recipes/minecraft_fishing/` |
| `minecraft-villager` | `/cer export minecraft_villager` | `recipes/villager_trades/` |
| `minecraft-worldgen` | `/cer export minecraft_worldgen` | `recipes/minecraft_worldgen/` |
| `pylon` | `/cer export pylon` | `recipes/pylon/` |
| `quickshop-hikari` | `/cer export quickshop_hikari` | `recipes/quickshop_hikari/` |
| `redstone-machines` | `/cer export redstone_machines` | `recipes/redstone_machines/` |
| `slimefun` | `/cer export slimefun` | `recipes/slimefun/` |
| `trailtalesdelight` | `/cer export trailandtalesdelight` | `recipes/trailandtalesdelight/` |

CER 在 `extdata/common/source-directories.yml` 自动记录来源和目录的对应关系。停用或移除扩展后，CER 会跳过这些目录里的配方。通过 [Recipe API](./api.md) 直接注册的内容由提供它的插件更新。

## 自动导出与文件监听

在每个来源自己的 `integration.yml` 中设置自动导出。下面是内置 `craftengine` 来源的默认值，其他来源的默认值可能不同。

```yaml
mode: enabled
export-missing: true
reexport-on-reload: false
reexport-craftengine-on-ce-reload: true
```

- `export-missing` 在来源目录没有任何可识别的配方文件时补导。若仍有其他配方文件，删除单个文件不会触发补导。
- `reexport-on-reload` 控制 CER 完整重载时是否重新采集该来源。启动时优先读取已有文件。
- `reexport-craftengine-on-ce-reload` 控制 CraftEngine 完成重载后是否重新采集该来源。若只想手动更新已有导出，将两个 `reexport-` 选项都设为 `false`。

### CraftEngine 栽培数据

农夫乐事、森罗物语和 CustomCrops 命名空间的栽培数据要求对应来源已启用，且该来源的 `cultivation` 和 `export-missing` 均为 `true`。其他 CE 命名空间的栽培数据还受 `config.yml` 中的 `sources.export-missing` 控制。修改后依次执行 `/cer reload config` 和 `/cer export craftengine_cultivation`。

### 文件监听和导出格式

`config.yml` 中的 `recipes` 控制文件监听和下次导出的格式。以下为默认值。

```yaml
recipes:
  auto-reload: true
  poll-interval: 20
  split-export: false
```

CER 递归检查 `recipes/` 下的 `.yml` 和 `.yaml` 文件，连续两次观察到同一变更后重读。`poll-interval` 的范围为 10～200 tick。文件监听只关注 CER 的配方文件。

将 `split-export` 设为 `true` 后重载配置，再导出目标来源。新文件会分到 `data/`、`layouts/` 和有译文时的 `lang/`。旧格式和[分离格式](./layouts.md)可以并存。

## 检查结果

查看命令返回的来源数、文件数、配方数和失败项。运行 `/cer debug sources` 查看每个来源的模式、版本和文件。来源缺失或采集失败时，原有文件会保留。先按[扩展管理](./extensions.md)检查依赖与启用状态，待数据就绪后只重试失败的来源。
