---
title: 常见问题
sidebar_label: 常见问题
---

先以管理员身份执行 `/cer debug status`，确认数据已就绪、配方加载已完成。如果仍在启动或重建索引，先等本次任务结束。持续未就绪时，检查控制台中最早出现的加载错误。

## 菜单、权限与资源包

| 现象 | 建议检查 |
| --- | --- |
| 管理员看到分类，玩家看不到 | 在 `/cer manage applied` 检查可见性、权限和隐藏规则。管理员可绕过部分限制，请用普通账号复测 |
| 找不到新物品包 | 确认 CraftEngine 已加载内容包。用 `/cer manage unapplied` 找到命名空间，右键改为玩家可见，保存后中键应用。手工编辑时，已应用分类用 `navigation/categories.yml` 的 `tree` 列表，见[分类管理](./categories.md) |
| 能看到分类，找不到某个物品 | 用完整物品 ID [搜索](./search.md)。检查隐藏规则、`hide-items-without-recipes` 和玩家权限。若只有译名搜不到，检查内容包是否提供对应语言的翻译，以及 `config.yml` 的 `search.languages` |
| 贴图缺失、菜单错位 | 检查 `/cer manage menu-packs` 中启用的样式和 `plugins/CraftEngine/resources/CraftEngineRecipe/subpacks/`。执行 `/ce reload all` 后让玩家下载新包。升级后仍异常时，对照[资源更新步骤](./updating.md)检查自定义文件 |
| `/cer` 能用，`Shift+F` 没反应 | 快捷键默认关闭。检查 `config.yml` 的 `hotkey.enabled`、玩家个性化设置和客户端的交换副手键 |
| 找不到 `/cerweb` | 检查独立插件 `cer-ext-web_v<版本>.jar` 是否在 `plugins/` 并已成功启用。导出需要管理员权限，见 [CER Web](./web.md) |

## 来源未加载或配方不完整

运行 `/cer debug sources`，查看对应来源的版本、模式、依赖状态、配方文件数和失败原因。按结果选择下一步。

- **来源未列出或不兼容**时，检查 `plugins/CraftEngineRecipe/extensions/` 中的 JAR 和启动日志。核对扩展的 `requires-cer`、来源插件实际名称和版本。已有的空目录不会触发随附扩展安装，详见[扩展安装与管理](./extensions.md)。
- **模式为 `ask` 或 `disabled`** 时，在游戏内执行 `/cer manage integrations` 启用所需来源。若手工修改了 `extdata/<来源 ID>/integration.yml`，先执行 `/cer reload config`。
- **来源已启用但数据过期**时，等来源插件完成加载后执行 `/cer export <来源>`。重新导出会替换对应来源目录，先备份手工修改。仅改了本地 YAML 时，等待自动重载或执行 `/cer reload recipe`。若控制台报告解析错误，按文件名和行号修复后再试，见[配方导出与刷新](./recipe-data.md)。
- **配方仍缺失**时，用 `/cer debug integrity` 检查重复 ID、结果和用途索引。也要检查配方本身是否要求额外的浏览权限。

### 特定插件的排查方法

- 农夫乐事 Pro 需要 `cer-ext-farmersdelightpro` 和实际插件名为 `Farmersdelight-Plugin-Pro` 的 1.2.9 或更高版本。避免混装普通版和 Pro。
- **森罗物语没有厨房配方**时，用 `/kaleidoscope modules` 确认 `cookery` 已加载，再执行 `/cer export kaleidoscope`。
- **玩家能看到森罗物语分类却看不到厨房配方**时，检查玩家是否有 `kaleidoscopecookery.recipe.browse` 权限。若要在 CER 中单独开放浏览，将 `extdata/kaleidoscope/integration.yml` 中的 `require-browse-permission` 设为 `false`，再依次执行 `/cer reload config` 和 `/cer export kaleidoscope`。

## 收集诊断信息

诊断指令可在控制台或游戏内执行。玩家需要 `craftenginerecipe.admin` 权限，OP 默认拥有。

| 目的 | 操作 |
| --- | --- |
| 排查卡顿 | 先用 `/cer debug performance reset` 清空统计，复现后执行 `/cer debug performance` 查看 CER 耗时和可用的 TPS/MSPT |
| 核对具体配方 | 用 `/cer debug recipes` 导出配方诊断 JSON。恢复配方请使用原始文件备份 |
| 汇总运行环境和故障 | 用 `/cer debug report` 导出包含状态、来源、索引检查、性能和配置摘要的 JSON 报告 |

报告保存在 `plugins/CraftEngineRecipe/debug/`。反馈问题时附上复现步骤、服务端、Java、CraftEngine、CER 和相关扩展的版本，以及对应的完整报错。分享日志或报告前请检查并隐去敏感信息。
