---
title: CraftEngineRecipe
sidebar_label: 简介
description: CraftEngine 物品与配方浏览插件的使用指南。
hide_title: true
---

import useBaseUrl from '@docusaurus/useBaseUrl';

<p align="center"><img src={useBaseUrl('/img/CraftEngineRecipe.png')} alt="CraftEngineRecipe Logo" width="128" /></p>

<h1 align="center">CraftEngineRecipe</h1>

<p align="center">基于 CraftEngine 的物品与配方浏览插件，支持分类浏览、拼音搜索和配方用途查询。</p>

> 本指南根据 `1.2.0-alpha17` 开发分支编写。正式服务器请从 [Releases](https://github.com/che11111/CraftEngineRecipe/releases) 选择兼容版本，先核对[环境要求](./guide-zh/requirements.md)。

<p align="center"><img src="https://img.shields.io/badge/Minecraft-1.21--1.21.11%20%2F%2026.1.2%20%2F%2026.2%20%2F%2026.3%20%2F%2026.4.1-3fb950" alt="Minecraft 1.21-1.21.11 / 26.1.2 / 26.2 / 26.3 / 26.4.1" /> <a href={useBaseUrl('/docs/guide-zh/requirements/')}><img src="https://img.shields.io/badge/CraftEngine-API_26.12.1%20%2F%20Extensions_26.9.2+-5865F2" alt="编译使用 CraftEngine 26.12.1 API，内置 CraftEngine 来源要求 26.9.2 或更高版本" /></a> <img src="https://img.shields.io/badge/Java-21%20%2F%2025-orange" alt="Java 21 / 25" /> <img src="https://img.shields.io/badge/Paper-supported-blue" alt="Paper supported" /> <a href={useBaseUrl('/docs/guide-zh/requirements/#folia-适配')}><img src="https://img.shields.io/badge/Folia-experimental-blueviolet" alt="Folia 实验性支持" /></a></p>

<p align="center"><a href={useBaseUrl('/docs/intro/')}>English</a> · <a href={useBaseUrl('/docs/guide-zh/getting-started/')}>快速开始</a> · <a href={useBaseUrl('/docs/guide-zh/integrations/')}>插件适配</a> · <a href={useBaseUrl('/docs/gallery-zh/')}>界面图库</a> · <a href={useBaseUrl('/docs/guide-zh/api/')}>API</a> · <a href={useBaseUrl('/docs/guide-zh/changelog/')}>更新日志</a></p>

## 使用演示

[安装 CER Web 并导出网站](./guide-zh/web.md)

<div className="cer-demos">
  <figure>
    <figcaption><strong>菜单展示</strong><br /><small>按命名空间分类与按合成器分类</small></figcaption>
    <a href={useBaseUrl('/img/Menu_Display.gif')} target="_blank" rel="noopener noreferrer">
      <img src={useBaseUrl('/img/Menu_Display.gif')} alt="菜单展示：按命名空间分类与按合成器分类" />
    </a>
  </figure>
  <figure>
    <figcaption><strong>功能展示</strong><br /><small>手持查询、准星查询与搜索框</small></figcaption>
    <a href={useBaseUrl('/img/Feature_Display.gif')} target="_blank" rel="noopener noreferrer">
      <img src={useBaseUrl('/img/Feature_Display.gif')} alt="功能展示：查询手持物品配方、查询准星目标配方与搜索" />
    </a>
  </figure>
</div>

## 功能与特色

- 用 `/cer` 打开图鉴，按物品分类或工作站浏览。左键查看制作方法，右键查询用途。
- 按名称、ID、翻译键、拼音或首字母[搜索](./guide-zh/search.md)，也可以查询手持物品、准星目标和背包可制作的配方。
- 领取 [CER 配方书](./guide-zh/menus.md)，为四种手势设置动作。个性化设置还可切换菜单样式和九种界面语言。
- 管理员可设置分类和工作站目录、隐藏规则、可见权限及自定义按钮。支持从其他插件导入数据，也可以用 YAML 或 Java 添加展示配方。

## 运行要求

| Minecraft | 服务端 | Java |
| --- | --- | --- |
| 1.21–1.21.11 | Paper | 21 |
| 26.1.2、26.2、26.3、26.4.1 | Paper，实验性支持 Folia | 25 |

安装与服务端匹配的 CraftEngine。随附的 CraftEngine 来源要求 `26.9.2` 或更高版本。具体 JAR 选择见[环境要求](./guide-zh/requirements.md)。

## 快速上手

1. 按[快速开始](./guide-zh/getting-started.md)安装主插件，首次启动让 CER 创建扩展目录。已有服务器请先看[更新与备份](./guide-zh/updating.md)。
2. 需要其他插件的配方时，安装对应[来源扩展](./guide-zh/extensions.md)，再用 `/cer manage integrations` 检查来源状态。
3. 用 `/cer manage` 应用要开放的命名空间，检查玩家可见性。执行 `/ce reload all` 生成并分发资源包。
4. 用普通账号执行 `/cer`，确认分类、物品和配方可见。`Shift+F` 默认关闭，管理员可通过 `hotkey.enabled` 启用。

## 常用命令

| 命令 | 用途 |
| --- | --- |
| `/cer items`、`/cer craft` | 按物品分类或工作站浏览 |
| `/cer hand`、`/cer target` | 查询主手物品或准星方块的配方 |
| `/cer search`、`/cer getbook` | 搜索物品或领取配方书 |
| `/cer manage menu-packs` | 管理菜单样式 |
| `/cer reload recipe` | 重新读取本地配方文件 |
| `/cer export <来源ID>` | 重新采集指定来源，替换该来源的导出目录 |
| `/cerweb export` | 安装 CERWeb 后，将当前公开配方导出到网站 |

管理权限为 `craftenginerecipe.admin`，OP 默认拥有。完整指令见[指令与操作](./guide-zh/commands.md)。

## 配置文档

| 想完成的操作 | 对应指南 |
| --- | --- |
| 管理玩家能看到的内容 | [分类与权限](./guide-zh/categories.md) · [工作站](./guide-zh/workstations.md) · [菜单](./guide-zh/menus.md) |
| 导入其他插件的数据 | [插件适配表](./guide-zh/integrations.md) · [各来源配置](./guide-zh/source-options.md) · [配方导出与刷新](./guide-zh/recipe-data.md) |
| 编写自己的展示配方 | [CER 的四种 ID](./guide-zh/addresses.md) · [自定义配方](./guide-zh/custom-recipes.md) · [配方布局](./guide-zh/layouts.md) |
| 发布网页图鉴 | [安装与导出](./guide-zh/web.md) · [公开范围](./guide-zh/web-settings.md) · [网站部署](./guide-zh/web-deployment.md) |
| 从 Java 插件提供配方 | [Recipe API](./guide-zh/api.md) · [扩展开发](./guide-zh/extension-development.md) |
| 解决使用和升级问题 | [常见问题](./guide-zh/troubleshooting.md) · [更新插件](./guide-zh/updating.md) · [更新日志](./guide-zh/changelog.md) |

## 使用统计

[![bStats](https://bstats.org/signatures/bukkit/CraftEngineRecipe.svg)](https://bstats.org/plugin/bukkit/CraftEngineRecipe/34772)
