---
title: 扩展安装与管理
sidebar_label: 扩展安装与管理
---

CER 通过来源扩展读取其他插件或原版的数据。先在[插件适配](./integrations.md)中查看依赖、来源 ID 和默认模式。只想添加自己的展示配方时，可以直接[编写 YAML](./custom-recipes.md)。

## 安装扩展

1. 安装 [CraftEngine 和 CER 主插件](./getting-started.md)，启动一次。**先让 CER 创建 `extensions/` 目录**，再安装可选扩展。
2. 扩展代码会在服务器进程中运行，请从可信来源获取 JAR。停服，将来源插件和它的依赖放入 `plugins/`。将对应的 `cer-ext-<名称>_v<版本>.jar` 放入 `plugins/CraftEngineRecipe/extensions/`，每个扩展只保留一个版本。
3. 重启并等待来源插件加载完毕。以拥有 `craftenginerecipe.admin` 权限的玩家执行 `/cer manage integrations`，检查来源状态。首次安装带有界面贴图的扩展后，重新生成并分发 CraftEngine 资源包。

以农夫乐事为例，安装和导出后会有以下文件。

```text
plugins/CraftEngineRecipe/
├── extensions/cer-ext-farmersdelight_v1.2.0.1.jar
├── extdata/farmersdelight/integration.yml
└── recipes/farmersdelight/
```

`integration.yml` 由 CER 生成，配方目录在导出后出现。[CER Web](./web.md) 单独安装，即使文件名为 `cer-ext-web_v<版本>.jar`，也要放在 `plugins/`。

:::tip[三个随主插件提供的扩展]
CER 仅在创建 `extensions/` 时释放 `craftengine`、`craftengine_cultivation` 和 `minecraft_cultivation`，默认均已启用。如果目录已存在，即使是空目录，CER 也不会补齐或覆盖 JAR。缺少某个来源时，单独复制对应的扩展 JAR 即可。
:::

## 在游戏内启用来源

在 `/cer manage integrations` 中，左键切换到下一状态，右键切换到上一状态。已启用的项目带有附魔光效。控制台执行同一命令会向在线管理员重新发送待处理项目的入口。

| `mode` | 效果 |
| --- | --- |
| `ask` | 等待管理员选择，暂不导出和索引。仅支持询问的来源提供此选项。 |
| `enabled` | 启用并索引该来源。在管理页切换到此状态时，CER 会导出已就绪的来源并刷新索引。 |
| `disabled` | 停止导出和索引，保留已有配方文件。 |

有待处理项目时，CER 默认在数据就绪后通知在线管理员，或等待管理员上线。将 `config.yml` 的 `indexing.notify-admins-on-startup` 设为 `false` 可关闭自动提醒。

## 手动配置与分类预设

每个来源的设置保存在 `extdata/<来源 ID>/integration.yml`。直接在文件顶层编辑 `mode` 和来源选项。下面以 `extdata/farmersdelight/integration.yml` 为例。编辑时保留文件中的其他选项和预设。箱子商店筛选、生电机器产物等专用设置见[各来源配置与配方](./source-options.md)。

```yaml
mode: enabled
cultivation: true
export-missing: true
reexport-on-reload: true
reexport-craftengine-on-ce-reload: true
presets:
  - id: farmersdelight
    mode: enabled
```

- `cultivation` 决定是否收录该命名空间的栽培数据。农夫乐事的栽培数据由 `craftengine_cultivation` 采集，修改后按[配方导出与刷新](./recipe-data.md)更新。
- `presets` 中的 `id` 对应分类命名空间，可能与来源 ID 不同。例如森罗物语来源为 `kaleidoscope`，厨房预设为 `kaleidoscopecookery`。只写 `id` 和 `mode` 即可沿用扩展内置的分类定义。
- 启用来源时，CER 可自动应用检测到且作者匹配的关联预设。若预设声明的 `authors` 与内容包 `pack.yml` 不符，请在管理页核对。将某个预设设为 `disabled` 可阻止自动应用。已应用分类的可见性和移除操作见[分类管理](./categories.md)。

手动保存后先执行 `/cer reload config`。如更改了导出内容，等待配置重载完成后再执行 `/cer export farmersdelight`。修改其他来源时替换命令中的 ID。请先了解[重导出时的覆盖范围](./recipe-data.md)。

## 更新与排查

- 核对扩展 JAR 内 `extension.yml` 中的 `requires-cer` 和 `dependencies`，再看 `META-INF/MANIFEST.MF` 中的 `CraftEngineRecipe-Minecraft`。部分扩展只支持特定的 Minecraft 版本。
- 如果同一扩展有多个版本，CER 按去掉 `_v<版本>` 后的文件名分组，每组只尝试加载最高版本。优先读取 `extension.yml` 中的 `version`，缺失时使用文件名中的版本。不同文件名的扩展也不能共用来源 ID。
- 更新前备份 `extdata/`、`navigation/` 和 `recipes/`。更换 JAR 后建议完整重启，再按需重新导出。
- 在 `/cer manage` 中右键「配方来源」查看不支持的扩展及原因。若未列出目标扩展，请检查目录和启动日志，并用 `/cer debug sources` 查看来源状态。
- 停用或移除扩展后，CER 会清理它在分类和工作站导航中标有 `cer-managed-by` 的条目。手工维护的无标记条目会保留。

开发自己的来源扩展时，请阅读[扩展开发](./extension-development.md)。
