---
title: Updating
sidebar_label: Updating
---

Keep the entire `plugins/CraftEngineRecipe/` data directory when upgrading. CER and its source extensions have independent releases. Check the [server requirements](./requirements.md) and [extension compatibility](./extensions.md) before deciding which JARs to replace.

## Back up and replace JARs

1. Stop the server. Copy the old CER JAR and all of `plugins/CraftEngineRecipe/` to a location outside `plugins/`. Check that the backup includes configuration files, `extensions/`, `extdata/`, `navigation/`, `recipes/`, `item/`, `resources/`, `lang/`, and the player settings database `player-preferences.db` where present. Back up any other plugins, data, and content packs you plan to update.
2. Replace the main CER JAR in `plugins/`. Keep one version of the main JAR. If you use [CER Web](./web.md), check its compatibility separately.
3. Check `plugins/CraftEngineRecipe/extensions/`. Keep one compatible JAR per source. **Updating CER leaves an existing extension directory untouched**, even if it is empty or missing a bundled extension. You can get the bundled JARs from the matching extension distribution or from `META-INF/cer-embedded-extensions/` inside the main CER JAR.
4. If you are skipping several versions, compare your files against a fresh installation on a test server and migrate older settings as described below. Restart the production server. A restart is required for a new main JAR and recommended when replacing extension JARs.

## Check older data

All paths below are relative to `plugins/CraftEngineRecipe/`.

| Older data | What to check |
| --- | --- |
| A top-level `categories.yml` or an `entries` list for applied categories | Merge namespaces, permissions, hiding rules, and buttons into the `tree` list in `navigation/categories.yml`. The pending list in `navigation/categories-unapplied.yml` still uses `entries`. See [Categories](./categories.md) |
| A shared `integrations.yml` | Review `mode`, source options, and presets in each `extdata/<source-id>/integration.yml`. Check which sources are enabled in `/cer manage integrations` |
| Manual edits to exported recipes | Re-exporting replaces the entire directory for that source. Review each source's `reexport-on-reload` and `reexport-craftengine-on-ce-reload` options and keep a separate backup. Keep your own recipes in a separate directory such as `recipes/my_pack/`. See [Recipe Data](./recipe-data.md) |

## Update menu resources

CER uses `.cer-resource-state.yml` to detect local edits. It adds missing files, updates unchanged files, and preserves files you edited. Compare customized files with the new defaults and merge any additions you need.

Maintain [menu styles](./menus.md) in `plugins/CraftEngineRecipe/resources/` and keep the resource state files. CER rebuilds `plugins/CraftEngine/resources/CraftEngineRecipe/subpacks/`, so direct edits there may be lost. After a resource update, run `/ce reload all` and have players download the new pack.

## Verify or roll back

- Run `/cer debug status` and `/cer debug sources` to check versions, index readiness, and source status.
- Use `/cer reload recipe` to rescan existing recipe YAML files. If recipes changed in a source plugin, wait for it to finish loading, then run `/cer export <source>` as needed, for example `/cer export craftengine`.
- Check categories, search, recipes, uses, and personal settings as a regular player. To roll back, stop the server, set the current data aside, and restore the main JAR, extensions, and data from the same backup. Restore matching versions of any dependencies or packs that changed.
