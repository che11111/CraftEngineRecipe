---
title: Develop a recipe source extension
sidebar_label: Extension development
---

Implement `RecipeSourceProvider` to ship an independent adapter that server admins can enable, export, and refresh. If you maintain a plugin that publishes its own recipes directly, see the [Recipe API](./api.md). For a few hand-written displays, use [custom recipes](./custom-recipes.md).

This example builds a standalone press extension for Paper 26.3. It displays a recipe that turns nine iron ingots into one iron block. The source plugin remains responsible for the actual processing.

## 1. Write the provider

Use JDK 25. In an empty directory, place a copy of the CER core JAR for 26.3 and name the copy `cer.jar`. This example uses the interfaces in `1.2.0-alpha17`. Save the code below as `PressProvider.java`.

```java
package example;

import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.api.extension.*;
import java.util.List;

public final class PressProvider implements RecipeSourceProvider {
    private static final String ID = "demo_press";

    @Override public String id() { return ID; }

    @Override public RecipeSource create(SourceContext context) {
        return new RecipeSource() {
            @Override public String id() { return ID; }
            @Override public boolean ready() { return true; }
            @Override public long revision() { return 1L; }

            @Override public List<DisplayRecipe> capture() {
                var station = new RecipeWorkstation("demo_press:press",
                        RecipeItem.of("minecraft:anvil"), "Press");
                var input = new RecipeIngredient(
                        List.of(RecipeItem.of("minecraft:iron_ingot")),
                        9, -1, RecipeIngredient.Role.INGREDIENT);
                var output = new RecipeResult(
                        RecipeItem.of("minecraft:iron_block"), 1, -1, null);
                return List.of(new DisplayRecipe("demo_press:iron_block",
                        station, RecipeLayout.defaults(), List.of(input),
                        List.of(output), List.of(), null, null));
            }
        };
    }
}
```

CER loads the provider through its public no-argument constructor and calls `create` to obtain a source. The example uses constant data, so the source is always ready and its revision stays at `1`. A slot of `-1` lets CER place the ingredient and result automatically.

## 2. Declare the extension

Create `MANIFEST.MF` in the same directory. End the last line with a newline. Set `CraftEngineRecipe-Provider-Class` to the fully qualified provider class name.

```text
Manifest-Version: 1.0
Implementation-Version: 1.2.0.0
CraftEngineRecipe-Provider-Class: example.PressProvider
CraftEngineRecipe-Api-Version: 1
CraftEngineRecipe-Minecraft: 26.3
```

Next, create `extension.yml`. Its `id` must match the ID returned by both the provider and the source. The `requires-cer` field specifies the minimum core version independently of the extension's own version.

```yaml
schema: 1
id: demo_press
version: "1.2.0.0"
requires-cer: ">=1.2.0-alpha17"
names: {en_US: Press, zh_CN: 压机}
descriptions: {en_US: "Displays a press recipe.", zh_CN: "展示一条压机配方。"}
author: Example
supported-languages: [en_US, zh_CN]
integration-button:
  icons: ["minecraft:anvil"]
```

Use `author` for the extension author. `integration-button.icons` lists `namespace:path` item IDs in order. If you supply a custom icon, put a vanilla item last as a fallback.

## 3. Package and verify

Run the following commands in the same directory. Package only the extension's classes and resources. In a Maven project, use `provided` scope for CER, Paper, and CraftEngine.

```bash
mkdir -p classes
javac -cp cer.jar -d classes PressProvider.java
jar --create --file cer-ext-demo-press_v1.2.0.0.jar \
    --manifest MANIFEST.MF -C classes . extension.yml
```

1. Copy `cer-ext-demo-press_v1.2.0.0.jar` into `plugins/CraftEngineRecipe/extensions/` on a test server and restart the server.
2. As an admin, run `/cer manage integrations` in game and enable Press. After the first export, check its status with `/cer debug sources`.
3. Run `/cer export demo_press` to test another capture. Inspect the generated files under `plugins/CraftEngineRecipe/recipes/demo_press/` and look up the iron block's press recipe in the recipe browser.

:::warning[Reserve the output directory for one source]
By default, `outputDirectory()` returns the source ID. An export replaces this directory. Keep hand-written files elsewhere. If you override the directory, return the same unique name in both the provider and the source.
:::

CER tracks directory ownership in `extdata/common/source-directories.yml`. Use a stable, unique directory name without path separators. CER skips exported recipes after the source is disabled or removed. To control filenames by workstation, return an `outputFileNames()` map with names excluding `.yml`.

## Versioning and loading

The press example declares four versions. Each controls a different check.

| Field | Purpose |
| --- | --- |
| `version` in `extension.yml` | Identifies the extension release. Keep it in sync with the filename and the manifest’s `Implementation-Version`. Many modules use `<CER base version>.<revision>`, e.g. `1.2.0.0` → `1.2.0.1`. Increment each module independently. |
| `requires-cer` | Limits the core versions that can load the extension. A newer core can keep using it as long as the API and version constraint still match. |
| `CraftEngineRecipe-Api-Version` | Currently `1`. Must match both `RecipeSourceProvider.API_VERSION` and the provider’s `requiredApiVersion()`. |
| `CraftEngineRecipe-Minecraft` | List versions separated by commas, e.g. `26.3,26.4.1`. `1.21` matches the entire 1.21 series. `*` skips this check. |

CER groups JARs by filename after removing `_v<version>`, then tries only the highest version in each group. It compares `version` in `extension.yml` and falls back to the filename if that field is missing. `1.2.0` and `1.2.0.0` compare equal. Ship one JAR per extension. A source ID must be unique even across different filenames. Use only lowercase letters, digits, `_`, `.` and `-`.

`/cer reload all` rescans the extension directory. Restart after replacing binaries. CER checks the core version before instantiating a provider. For duplicate IDs, YAML errors or unsupported schemas, check the startup log and [extension management](./extensions.md).

## Connect a live plugin

The standalone press has no external dependency. To read another plugin, add `dependencies` at the top level of `extension.yml`. The following declaration comes from Farmer’s Delight. Substitute your plugin’s details.

```yaml
dependencies:
  plugins:
    - name: FarmersDelight
      actual-names: [FarmersDelight]
      main-classes: [com.huidu.farmersdelight.FarmersDelightPlugin]
      version: ">=1.0.3"
      primary: true
```

- `name` is the Bukkit lookup name. `actual-names` checks the real plugin name, which distinguishes the original and Pro editions sharing a `provides` alias. Use `main-classes` for exact main classes or `package-prefixes` for package prefixes. Restrict authors with `authors`.
- Both `version` and `requires-cer` accept space-separated `>=`, `>`, `<=`, `<` and `=` constraints, e.g. `">=26.9.2 <27.0.0"`. All constraints must pass.
- All dependencies listed in `dependencies.plugins` must be enabled. Mark one dependency `primary: true` to retrieve it via `context.sourcePlugin()` in `create`. Providers can also implement `requiredPluginName()` and `requiredPluginMainClass()`. CER checks both declarations when supplied. The source plugin may still be starting when the provider is constructed.

### Capture and configuration

Return `true` from `ready()` only when all data is available. Update `revision()` when data changes and keep it stable during each capture. CER calls `ready()`, `revision()` and `capture()` on the Paper/Folia global region thread. Return a complete, read-only list synchronously from `capture()`. Schedule later work on that thread with `context.runOnGlobalThread(...)`.

Use the public services in `SourceContext` and let CER manage the index and menus. Avoid depending on internal classes such as `CraftEngineRecipePlugin`.

| Method | Use |
| --- | --- |
| `extensionJar()`, `extensionVersion()`, `minecraftVersion()` | Get the extension JAR path, extension version and server version. |
| `extensionDataFolder()`, `loadRecipes(path)` | Get `extdata/<source-id>/` or read recipe documents in CER’s supported formats. |
| `sourceOption(ID, "gui.theme", "standard")` | Read a nested option from `integration.yml`. The last argument supplies a boolean or string fallback. |
| `craftEngineDataReady()`, `craftEngineDataGeneration()` | Check whether the CraftEngine snapshot is ready or has changed. |
| `itemDisplayName()`, `localizedItemNames(id)`, `resourcePackTranslation()` | Look up display names, localized names or resource pack translations. |

Declare initial settings under `integration-defaults` in `extension.yml`. Its `mode` accepts `ask`, `enabled` and `disabled`, taking precedence over the provider’s `defaultMode()`. Other options can be nested and must have boolean or string values. CER fills only missing settings in [`integration.yml`](./extensions.md).

```yaml
integration-defaults:
  mode: ask
  export-missing: true
  reexport-on-reload: true
  reexport-craftengine-on-ce-reload: false
  gui:
    theme: standard
```

See [recipe export and refresh](./recipe-data.md) for the export triggers. The example’s `gui.theme` is a custom setting for the extension to read and apply.

## Bundle translations, assets and navigation

For these optional features, add the following top-level fields to `extension.yml`. Include the corresponding files in the packaging command, preserving the paths relative to the JAR root.

```yaml
language-source: demo_press
resource-packs: [cer_demo_press]
```

```text
cer-ext-demo-press_v1.2.0.0.jar
├── META-INF/MANIFEST.MF
├── example/PressProvider.class
├── example/PressProvider$1.class
├── extension.yml
├── workstation-presets.yml
├── category-presets.yml
├── lang/
│   ├── en_US.yml
│   └── zh_CN.yml
└── resourcepack/cer_demo_press/
    ├── pack.yml
    ├── configuration/
    └── resourcepack/assets/
```

### Localized text

Provide `names` and `descriptions` for each locale listed in `supported-languages`. CER’s UI locales are `en_US`, `zh_CN`, `zh_TW`, `ja_JP`, `ko_KR`, `de_DE`, `fr_FR`, `es_ES` and `ru_RU`.

Set `language-source` to the source ID and supply `lang/<locale>.yml` files. CER creates editable copies under `extdata/demo_press/lang/`. Updates add missing keys while preserving local edits. For example, put `station.press: "Press"` in `en_US.yml` and `station.press: "压机"` in `zh_CN.yml`. Replace the workstation constructor’s third argument `"Press"` with `context.text(ID).deferred("station.press", "Press")` to resolve the name when a player views it.

`context.text(ID)` returns `SourceText`. Use `text(...)` for immediate formatting and `deferred(...)` to resolve an existing key later. Lookup falls back from the selected locale to the source’s `en_US` and then to the supplied text. Pass named arguments in pairs, e.g. `text("cost", "Cost: {amount}", "amount", 9)`.

For CraftEngine items, CER first looks up `ItemDefinition.translationKey()` in translations from resource packs and `configuration/lang/<locale>.yml`. If the translation is missing, CER also tries `CustomNameProcessor` and `ItemNameProcessor`.

### Resource packs

Each ID in `resource-packs` refers to `resourcepack/<ID>/`, which must include `pack.yml`. Give each pack a stable, distinct ID to preserve recipe and menu references. Only identical, nonempty packs may share an ID.

CER extracts files to `plugins/CraftEngineRecipe/resources/<ID>/` and merges them into CraftEngine’s resource pack. The `.cer-resource-state.yml` file tracks versions and file hashes. Updates restore missing files and replace or remove only files that still match the previous bundled copy. Rebuild and distribute CraftEngine’s pack for clients to see the textures.

### Workstation presets

Use `schema: 2` in `workstation-presets.yml`. This example adds the press to a Machines folder and applies the same folder and title styles to dynamically discovered `demo_press:` stations.

```yaml
schema: 2
folder:
  id: machines
  icons: [demo_press:press, minecraft:anvil]
  name: {en_US: Machines, zh_CN: 机器}
  lore:
    en_US: ["Browse machines"]
    zh_CN: ["浏览机器配方"]
navigation:
  - id: "demo_press:press"
presentation:
  station-prefixes: ["demo_press:"]
  styles:
    default: {remove-spaces: false, bold: false}
    en_US: {remove-spaces: true, bold: false}
    zh_CN: {bold: true}
```

- For extensions sharing a `folder.id`, CER merges the `folder.icons` lists and tries the icons in order. The first nonempty name and lore in load order supply defaults for each field. Folder text prefers the player’s locale, then English or a fallback. Values for `icon`, `name` and `lore` in the server’s [workstation navigation](./workstations.md) take priority.
- CER adds missing stations in `navigation` order and keeps existing positions. Explicit IDs determine ownership first, then the longest matching prefix for dynamic stations. Title styles use the longest prefix, then the exact locale, a matching language and `default` in order. Without this preset file the extension claims no dynamic stations and titles keep spaces and normal weight.

### Category presets and ownership

If the accompanying CraftEngine pack registers a `demo_press` namespace, use `category-presets.yml` to supply its default category settings. Set `authors` to the pack authors listed in `pack.yml`.

```yaml
schema: 1
presets:
  - id: demo_press
    authors: [Example]
    visibility: player
    hidden-categories: ["demo_press:gui"]
```

Admins can override matching definitions in `presets` in `extdata/demo_press/integration.yml`. An entry with only `id` and `mode` retains the JAR’s definition. See [extension management](./extensions.md) and [category management](./categories.md) for activation and visibility.

CER marks managed entries in `navigation/categories.yml` and `navigation/workstations.yml` with `cer-managed-by: cer-ext-demo-press.jar`. Omitting the version keeps ownership stable across updates. Existing entries matching an active preset can also acquire this marker while retaining their other fields. If an extension is disabled, removed or fails to load, CER removes its managed entries and keeps unmarked local entries and custom buttons.

## Build extensions from the repository

Each module under `extensions-build/<module>/` owns its `pom.xml`, `src/main/java/`, `src/main/resources/` and tests. For example, `minecraft-cultivation` packages vanilla farmland data from `src/main/resources/cultivation/vanilla.json`. CraftEngine supplies vanilla recipes at runtime.

With JDK 25 and Maven, run these commands from the repository root to install the core in your local Maven repository and package one module.

```bash
mvn install
mvn -f extensions-build/pom.xml -pl farmersdelight clean package
```

The JAR appears under `extensions-build/farmersdelight/target/`. Omit `-pl farmersdelight` to build all available modules. For a new revision, update the module’s `<version>` in `pom.xml` and `version` in `extension.yml` together. The filename and manifest use `project.version`. Leave the shared parent POM version unchanged.

- Run `mvn -Dtest=LanguageBundleCoverageTest test` to check keys and placeholders for the listed modules. Add new modules to the test list. `scripts/generate-language-files.py` uses online translation and protects MiniMessage tags, parameters, color codes and surrounding spaces. Review its input paths before use because its directory list includes obsolete entries. Check the generated translations.
- For a full build, install Python 3, set `JAVA_HOME` to JDK 25 and run `./build-all.sh`. On macOS with `/opt/homebrew/opt/openjdk@25`, `./build.sh` is also available. Set `CER_MAVEN` to select a Maven executable. Run `./build-all.sh --list-extensions` to list the modules.
- The build refreshes the core JARs in `dist/` and the extension JARs in `dist/extensions/`. Core targets are `1.21-1.21.11`, `26.1`, `26.2`, `26.3` and `26.4.1`. Each core JAR includes `craftengine`, `craftengine-cultivation` and `minecraft-cultivation` under `META-INF/cer-embedded-extensions/`. See [installation details](./extensions.md) for when CER extracts them.
