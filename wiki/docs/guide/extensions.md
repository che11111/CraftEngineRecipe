---
title: Installing and Managing Extensions
sidebar_label: Source Extensions
---

CER uses source extensions to read data from other plugins and vanilla Minecraft. Check [plugin integrations](./integrations.md) for dependencies, source IDs and default modes. To add your own recipe displays, you can also [write YAML files](./custom-recipes.md).

## Install an extension

1. Install [CraftEngine and CER](./getting-started.md) and start the server once. **Let CER create the `extensions/` folder** before adding optional extensions.
2. Use JARs from trusted sources because extensions run inside the server process. Stop the server. Put the source plugin and its dependencies in `plugins/`. Place the matching `cer-ext-<name>_v<version>.jar` in `plugins/CraftEngineRecipe/extensions/`. Keep one version of each extension.
3. Restart and wait for the source plugin to finish loading. As a player with `craftenginerecipe.admin`, run `/cer manage integrations` to check the source. If the extension adds interface textures, regenerate and distribute the CraftEngine resource pack.

After installing and exporting Farmer’s Delight, you should see these files.

```text
plugins/CraftEngineRecipe/
├── extensions/cer-ext-farmersdelight_v1.2.0.1.jar
├── extdata/farmersdelight/integration.yml
└── recipes/farmersdelight/
```

CER generates `integration.yml` and creates the recipe directory on export. Install [CER Web](./web.md) separately. Its JAR belongs directly in `plugins/` even when named `cer-ext-web_v<version>.jar`.

:::tip[Three bundled extensions]
CER extracts `craftengine`, `craftengine_cultivation` and `minecraft_cultivation` when it creates `extensions/`. All three start enabled. If the folder already exists, even if empty, CER leaves its contents untouched. Copy in any missing extension JARs individually.
:::

## Enable a source in game

Run `/cer manage integrations`. Left-click to advance to the next state or right-click to go back. Enabled entries have an enchantment glint. Running the command from the console resends a link to pending choices to online administrators.

| `mode` | Effect |
| --- | --- |
| `ask` | Wait for an administrator’s choice. Exporting and indexing are paused. Only sources that support prompts offer this state. |
| `enabled` | Include the source in the index. Enabling a ready source in the menu also exports its data and refreshes the index. |
| `disabled` | Stop exporting and indexing. Existing recipe files stay on disk. |

By default, CER notifies online administrators of pending choices when data is ready, or waits for an administrator to join. Set `indexing.notify-admins-on-startup` to `false` in `config.yml` to silence automatic reminders.

## Configure sources and category presets

Each source stores its settings in `extdata/<source-id>/integration.yml`. Edit `mode` and source options at the top level. This example shows part of `extdata/farmersdelight/integration.yml`. Keep the other options and presets in your file. See [source settings and recipes](./source-options.md) for shop filters, machine outputs and other source-specific options.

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

- `cultivation` controls whether CER includes cultivation data for this namespace. The `craftengine_cultivation` source collects that data for Farmer’s Delight. See [how to refresh it](./recipe-data.md).
- Each `id` in `presets` identifies a category namespace. For instance, the `kaleidoscope` source has a `kaleidoscopecookery` preset for the Cookery module. Keep just `id` and `mode` to use the extension’s bundled category definition.
- When you enable a source, CER can automatically apply linked presets for detected namespaces with matching authors. If a preset’s `authors` differ from the content pack’s `pack.yml`, review the mismatch in the menu. Set the preset to `disabled` to prevent automatic application. See [category management](./categories.md) to change visibility or remove a category already applied.

After saving edits, run `/cer reload config`. If the changes affect exported content, wait for the reload to finish and run `/cer export farmersdelight`, substituting your source ID. Check [which files an export replaces](./recipe-data.md) first.

## Update and troubleshoot

- Check `requires-cer` and `dependencies` in the JAR’s `extension.yml`. Also check `CraftEngineRecipe-Minecraft` in `META-INF/MANIFEST.MF`. Some extensions only support specific Minecraft versions.
- If several versions are present, CER groups JARs by filename without the `_v<version>` suffix and tries only the highest version in each group. CER uses `version` in `extension.yml` when present and otherwise reads the filename. Extensions with different filenames must still have distinct source IDs.
- Back up `extdata/`, `navigation/` and `recipes/` before updating. After replacing a JAR, restart the server and refresh its exported data as needed.
- In `/cer manage`, right-click **Recipe Sources** to see unsupported extensions and the reasons. If an extension is missing, check its location and the startup log. Run `/cer debug sources` to inspect source status.
- When an extension is disabled or removed, CER cleans up its category and workstation entries marked with `cer-managed-by`. Unmarked local entries stay in place.

To build your own source, see [extension development](./extension-development.md).
