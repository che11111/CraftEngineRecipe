---
title: CraftEngineRecipe
sidebar_label: Introduction
description: An item and recipe browser for CraftEngine.
hide_title: true
---

import useBaseUrl from '@docusaurus/useBaseUrl';

<p align="center"><img src={useBaseUrl('/img/CraftEngineRecipe.png')} alt="CraftEngineRecipe Logo" width="128" /></p>

<h1 align="center">CraftEngineRecipe</h1>

<p align="center">An item and recipe browser for CraftEngine, with category browsing, pinyin search, and recipe-usage lookup.</p>

> This guide covers the `1.2.0-alpha17` development branch. For production, check the [requirements](./guide/requirements.md) and choose a compatible build from [Releases](https://github.com/che11111/CraftEngineRecipe/releases).

<p align="center"><img src="https://img.shields.io/badge/Minecraft-1.21--1.21.11%20%2F%2026.1.2%20%2F%2026.2%20%2F%2026.3%20%2F%2026.4.1-3fb950" alt="Minecraft 1.21-1.21.11 / 26.1.2 / 26.2 / 26.3 / 26.4.1" /> <a href={useBaseUrl('/docs/guide/requirements/')}><img src="https://img.shields.io/badge/CraftEngine-API_26.12.1%20%2F%20Extensions_26.9.2+-5865F2" alt="Compiled with CraftEngine API 26.12.1. Bundled CraftEngine sources require 26.9.2 or later." /></a> <img src="https://img.shields.io/badge/Java-21%20%2F%2025-orange" alt="Java 21 / 25" /> <img src="https://img.shields.io/badge/Paper-supported-blue" alt="Paper supported" /> <a href={useBaseUrl('/docs/guide/requirements/#folia-support')}><img src="https://img.shields.io/badge/Folia-experimental-blueviolet" alt="Experimental Folia support" /></a></p>

<p align="center"><a href={useBaseUrl('/docs/intro-zh/')}>简体中文</a> · <a href={useBaseUrl('/docs/guide/getting-started/')}>Quick Start</a> · <a href={useBaseUrl('/docs/guide/integrations/')}>Plugin Integrations</a> · <a href={useBaseUrl('/docs/gallery/')}>Screenshots</a> · <a href={useBaseUrl('/docs/guide/api/')}>API</a> · <a href={useBaseUrl('/docs/guide/changelog/')}>Changelog</a></p>

## Demo

[Install CER Web and export a site](./guide/web.md)

<div className="cer-demos">
  <figure>
    <figcaption><strong>Menu Showcase</strong><br /><small>Namespace and workstation layouts</small></figcaption>
    <a href={useBaseUrl('/img/Menu_Display.gif')} target="_blank" rel="noopener noreferrer">
      <img src={useBaseUrl('/img/Menu_Display.gif')} alt="Menu showcase: namespace and workstation layouts" />
    </a>
  </figure>
  <figure>
    <figcaption><strong>Feature Showcase</strong><br /><small>Main-hand lookup, target lookup, and search</small></figcaption>
    <a href={useBaseUrl('/img/Feature_Display.gif')} target="_blank" rel="noopener noreferrer">
      <img src={useBaseUrl('/img/Feature_Display.gif')} alt="Feature showcase: main-hand recipe lookup, target recipe lookup, and search" />
    </a>
  </figure>
</div>

## Features

- Open `/cer` to browse by category or workstation. Left-click an item for crafting recipes and right-click to find its uses.
- [Search](./guide/search.md) by name, ID, translation key, pinyin or initials. Look up a held item or targeted block, or find recipes you can craft from inventory.
- Bind actions to the four [recipe book](./guide/menus.md) gestures. Players can also select a menu style and one of nine interface languages.
- Manage category and workstation folders, hiding rules, permissions and custom buttons. Import recipes from other plugins or add displays with YAML or Java.

## Requirements

| Minecraft | Server | Java |
| --- | --- | --- |
| 1.21–1.21.11 | Paper | 21 |
| 26.1.2, 26.2, 26.3, 26.4.1 | Paper, experimental Folia support | 25 |

Install a compatible CraftEngine build. The bundled CraftEngine sources require `26.9.2` or later. See [requirements](./guide/requirements.md) for JAR selection.

## Quick Start

1. Follow the [quick start](./guide/getting-started.md) and let CER create its extension directory on first startup. For an existing installation, read [updating and backups](./guide/updating.md) first.
2. To import other plugins' recipes, install the matching [source extensions](./guide/extensions.md) and check them with `/cer manage integrations`.
3. Apply the namespaces you want to share with `/cer manage` and check player visibility. Run `/ce reload all` to generate and distribute the resource pack.
4. Run `/cer` as a regular player and check categories, items and recipes. The `Shift+F` shortcut is off by default. Administrators can enable it with `hotkey.enabled`.

## Common Commands

| Command | Purpose |
| --- | --- |
| `/cer items`, `/cer craft` | Browse by category or workstation |
| `/cer hand`, `/cer target` | Find recipes for the main-hand item or targeted block |
| `/cer search`, `/cer getbook` | Search items or get the recipe book |
| `/cer manage menu-packs` | Manage menu styles |
| `/cer reload recipe` | Reread local recipe files |
| `/cer export <source-id>` | Collect recipes again and replace that source's output directory |
| `/cerweb export` | Export the current public catalog with CERWeb installed |

Administrators need `craftenginerecipe.admin`, granted to operators by default. See [commands and controls](./guide/commands.md) for details.

## Configuration Guide

| Goal | Guides |
| --- | --- |
| Manage what players see | [Categories](./guide/categories.md) · [Workstations](./guide/workstations.md) · [Menus](./guide/menus.md) |
| Import data from other plugins | [Integrations](./guide/integrations.md) · [Source settings](./guide/source-options.md) · [Export and refresh](./guide/recipe-data.md) |
| Write your own recipe displays | [The four CER IDs](./guide/addresses.md) · [Custom recipes](./guide/custom-recipes.md) · [Layouts](./guide/layouts.md) |
| Publish a website | [Install and export](./guide/web.md) · [Visibility](./guide/web-settings.md) · [Deployment](./guide/web-deployment.md) |
| Publish recipes from Java | [Recipe API](./guide/api.md) · [Extension development](./guide/extension-development.md) |
| Fix issues and upgrade | [Troubleshooting](./guide/troubleshooting.md) · [Updating](./guide/updating.md) · [Changelog](./guide/changelog.md) |

## Usage Statistics

[![bStats](https://bstats.org/signatures/bukkit/CraftEngineRecipe.svg)](https://bstats.org/plugin/bukkit/CraftEngineRecipe/34772)
