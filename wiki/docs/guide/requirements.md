---
title: Requirements
sidebar_label: Requirements
---

## Choose a server build

Check the Minecraft version and the Java runtime used to start your server. Download one matching CraftEngineRecipe (CER) JAR from [GitHub Releases](https://github.com/che11111/CraftEngineRecipe/releases). Check the assets for your chosen release to see which builds it includes.

| Minecraft | Server | Java | Main JAR suffix |
| --- | --- | --- | --- |
| 1.21–1.21.11 | Paper | 21 | `-mc1.21-1.21.11.jar` |
| 26.1.2 | Paper / Folia | 25 | `-mc26.1.jar` |
| 26.2 | Paper / Folia | 25 | `-mc26.2.jar` |
| 26.3 | Paper / Folia | 25 | `-mc26.3.jar` |
| 26.4.1 | Paper / Folia | 25 | `-mc26.4.1.jar` |

For example, Paper 26.3 uses Java 25 and `CraftEngineRecipe-<version>-mc26.3.jar`. For Minecraft 26.1.2, look for the shorter `mc26.1` suffix.

## CraftEngine and extensions

- Install **CraftEngine** for your server version. CER compiles against the CraftEngine `26.12.1` API. Its bundled CraftEngine Recipes and CraftEngine Cultivation extensions require CraftEngine `26.9.2` or later.
- Install any optional [source extensions](./extensions.md) and their dependencies. Check `requires-cer` and `dependencies` in each extension's `extension.yml` against your installed CER and source plugin versions.
- Install [CER Web](./web.md) separately if you want to export a static website. The in-game browser works without it.

## Folia Support

Folia support is experimental for the 26.x builds listed above. The 1.21–1.21.11 build supports Paper only.

Check that CraftEngine, your source plugins, and any plugins called by custom buttons support Folia. CER skips custom button actions that use `op:` on Folia. Test menus, recipes, and buttons on a staging server before going live.

For a new installation, follow [Quick Start](./getting-started.md). If you already have CER data, read [Updating](./updating.md) first.
