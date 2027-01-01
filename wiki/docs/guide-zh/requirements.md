---
title: 环境要求
sidebar_label: 环境要求
---

## 选择主插件

先确认服务端的 Minecraft 版本和启动时使用的 Java 版本，再从 [GitHub Releases](https://github.com/che11111/CraftEngineRecipe/releases) 下载对应的 CraftEngineRecipe（CER）主插件。每个服务端只安装一个主插件 JAR，具体可用文件以所选版本的发布附件为准。

| Minecraft | 服务端 | Java | 主插件文件名后缀 |
| --- | --- | --- | --- |
| 1.21–1.21.11 | Paper | 21 | `-mc1.21-1.21.11.jar` |
| 26.1.2 | Paper / Folia | 25 | `-mc26.1.jar` |
| 26.2 | Paper / Folia | 25 | `-mc26.2.jar` |
| 26.3 | Paper / Folia | 25 | `-mc26.3.jar` |
| 26.4.1 | Paper / Folia | 25 | `-mc26.4.1.jar` |

例如，Paper 26.3 使用 Java 25 和 `CraftEngineRecipe-<版本>-mc26.3.jar`。Minecraft 26.1.2 对应的文件名中只写 `mc26.1`。

## CraftEngine 和扩展

- 安装与服务端兼容的 **CraftEngine**。CER 使用 CraftEngine `26.12.1` API 编译，随附的 CraftEngine 配方和 CraftEngine 耕地扩展要求 CraftEngine `26.9.2` 或更高版本。
- 按需安装[来源扩展](./extensions.md)及其依赖。核对扩展 `extension.yml` 中的 `requires-cer` 和 `dependencies`，确认 CER 与来源插件均满足要求。
- 需要导出静态网站时，另行安装 [CER Web](./web.md)。仅在游戏内浏览配方无需安装。

## Folia 适配

上表列出的 26.x 构建对 Folia 提供实验性支持。1.21–1.21.11 构建仅支持 Paper。

使用 Folia 时，请先确认 CraftEngine、来源插件和自定义按钮调用的插件都支持 Folia。CER 在 Folia 上会跳过自定义按钮的 `op:` 动作。上线前建议在测试服检查菜单、配方和按钮行为。

确认环境后，按[快速开始](./getting-started.md)安装。已有 CER 数据的服务器请先阅读[更新插件](./updating.md)。
