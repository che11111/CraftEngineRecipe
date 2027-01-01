---
title: Quick Start
sidebar_label: Quick Start
---

This guide walks you through a new CraftEngineRecipe (CER) installation and making an item pack visible to players. If you already have CER data, read [Updating](./updating.md) first.

## Install and start CER

1. Choose a build using [Requirements](./requirements.md). Confirm that CraftEngine loads the items, categories, and recipes you want to display.
2. Stop the server and put the matching CER JAR in `plugins/`. **Let CER create `plugins/CraftEngineRecipe/extensions/`**. If the directory already exists, even if empty, CER skips installation of the bundled extensions.
3. Start the server and wait for `CraftEngineRecipe data ready` in the console. When CER creates the extension directory, it installs and enables CraftEngine Recipes, CraftEngine Cultivation, and Minecraft Cultivation by default.
4. If you need more sources, follow the next section. Once everything is installed, run `/ce reload all`, confirm that CraftEngine generates the resource pack, and have players accept it.

## Add other recipe sources (optional)

For example, to show Farmer's Delight cooking pot recipes, check [Integrations](./integrations.md) for the extension that matches the standard or Pro edition.

1. Stop the server. Put the source plugin in `plugins/` and its [source extension](./extensions.md) in `plugins/CraftEngineRecipe/extensions/`, then start the server.
2. Run `/cer manage integrations` in game as an operator or a player with `craftenginerecipe.admin`. Check the source status and enable the integration and category presets as needed. CER saves these settings in `plugins/CraftEngineRecipe/extdata/<source-id>/integration.yml`.
3. Wait for the recipe index to finish building. Run `/cer debug sources` to check source status and exported files.

## Make categories visible to players

After enabling a source, check which categories players can see. The default configuration includes `minecraft` and `default`. Some integrations also apply category presets when enabled.

1. Run `/cer manage applied` in game as an administrator. If the namespace is listed, right-click it to check its visibility and permissions.
2. If it is missing, run `/cer manage unapplied`. Newly discovered namespaces default to admin access. Right-click the namespace, set visibility to `player`, save, then middle-click to apply it.
3. Run `/cer items` as a regular player and find the category. Left-click an item to see its recipes or right-click to see its uses.

### Configure a namespace by hand

You can also edit `plugins/CraftEngineRecipe/navigation/categories.yml`. This example shows one entry. Merge it into the existing `tree` list, preserving the other entries and matching their indentation. If the namespace is already listed, edit that entry.

```yaml
tree:
- id: farmersdelight
  visibility: player
  permission: ''
```

Look up the namespace in the `entries` list in `navigation/categories-unapplied.yml`. For a category named `farmersdelight:food`, use `farmersdelight`. Save and run `/cer reload all`. A full reload can re-export recipes according to your settings, so back up any manual changes to exported files first.

Use `folder` and `children` to organize CER menu folders. For subcategories within an item pack, edit the pack's CraftEngine `configuration/categories.yml`. See [Categories](./categories.md).

## Start browsing

Players can use `/cer` to open the menu, `/cer craft` to browse by workstation, and `/cer search` to find items. By default, right-clicking the workstation toggle opens Personalization, where players can choose from nine interface languages. When the recipe book is enabled, use `/cer getbook` to get one.

The `Shift+F` shortcut is off by default. To enable it, set `hotkey.enabled` to `true` in `config.yml` and run `/cer reload config`. See [Commands](./commands.md) for more controls or [Troubleshooting](./troubleshooting.md) for display problems.
