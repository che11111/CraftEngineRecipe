---
title: Recipe API
sidebar_label: Recipe API
---

[WoodworkingSaw](https://github.com/che11111/WoodworkingSaw) publishes the rules in `transformations.yml` as saw table recipe pages in CER. WoodworkingSaw still handles crafting.

Use the API when your plugin already has the recipe data to display. To let administrators enable a source and export or refresh recipes from another plugin, [develop a recipe source extension](./extension-development.md). To write display pages without Java, use [custom YAML recipes](./custom-recipes.md).

## Declare a dependency

Compile against the same CER JAR version installed on the server. Choose one dependency declaration in your plugin's `plugin.yml`. WoodworkingSaw can run independently, so it declares CER as an optional dependency.

```yaml
softdepend: [CraftEngineRecipe]
```

If your plugin requires CER to run, declare a required dependency.

```yaml
depend: [CraftEngineRecipe]
```

## Publish a saw table recipe

This example displays the rule for converting one oak plank into one oak stair. Save the code as `SawRecipePublisher.java` and adjust the package name. After your plugin loads its rules, call `SawRecipePublisher.publish(this)` from the main plugin class and store the return value in a field named `registration`. Replace the source namespace and workstation with your own when adapting the example.

If CER is optional, check `Bukkit.getPluginManager().isPluginEnabled("CraftEngineRecipe")` before loading any class that references the CER API. WoodworkingSaw's [full implementation](https://github.com/che11111/WoodworkingSaw/blob/main/src/main/java/dev/che1s/woodworkingsaw/CerRecipePublisher.java) uses reflection.

```java
package example;

import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.CerRecipeApi;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

public final class SawRecipePublisher {
    public static CerRecipeApi.Registration publish(Plugin owner) {
        CerRecipeApi api = Bukkit.getServicesManager().load(CerRecipeApi.class);
        if (api == null) {
            owner.getLogger().warning("CraftEngineRecipe API is unavailable");
            return null;
        }

        LocalizedText sawTable = LocalizedText.of(Map.of(
                "zh_CN", "<gold>锯木台</gold>",
                "en_US", "<gold>Saw Table</gold>"));
        ApiNote note = new ApiNote(
                LocalizedText.of(Map.of("zh_CN", "锯木台转化", "en_US", "Saw Table conversion")),
                List.of(LocalizedText.of(Map.of(
                        "zh_CN", "<gray>手持橡木木板右键锯木台</gray>",
                        "en_US", "<gray>Right-click the saw table with oak planks.</gray>"))));

        ApiRecipe rule = new ApiRecipe(
                "transform/minecraft/oak_planks",
                new ApiItem("woodworkingsaw:saw_table", sawTable),
                List.of(new ApiItem("minecraft:oak_planks")),
                List.of(new ApiItem("minecraft:oak_stairs")),
                note
        );
        return api.register(owner, "woodworkingsaw", List.of(rule));
    }
}
```

### Recipe and item IDs

- The second argument to `register` is the source namespace. It accepts lowercase English letters, digits, `_`, `.` and `-`. The first argument to `ApiRecipe` is a stable recipe ID unique within that source. It also accepts `/`. The example produces the recipe address `cer-recipe:woodworkingsaw/transform/minecraft/oak_planks`.
- Each recipe needs one workstation and at least one result. It can have any number of ingredients and at most one `ApiNote`. The fourth argument to `ApiItem` sets the display quantity. Its minimum and default are both 1. For example, `new ApiItem("minecraft:magma_cream", null, List.of(), 2)` displays two magma creams.
- Workstation icons, ingredients and results accept vanilla or CraftEngine IDs in `namespace:path` form and [full item addresses](./addresses.md#item-id) such as `cer-item:minecraft/minecraft:oak_planks`. CER applies `item-aliases` to these items and to inventory lookups.

Preserve the source and case of third-party IDs. For instance, use `new ApiItem("cer-item:slimefun/ENHANCED_CRAFTING_TABLE")` for a Slimefun workstation icon. Because this ID does not follow the `namespace:path` format, CER encodes the source and original ID into a reversible key for the workstation directory. Pass the full item address directly to the API.

### Localized names and notes

Item names, lore, workstation names and notes support MiniMessage. The first argument to `ApiNote` is the title. The second is a list of lore lines, each with its own `LocalizedText`.

CER includes `en_US`, `zh_CN`, `zh_TW`, `ja_JP`, `ko_KR`, `de_DE`, `fr_FR`, `es_ES` and `ru_RU`. `LocalizedText.resolve` looks for an exact match, then another translation in the same language, then `en_US`, `en`, `*` and finally the first nonblank text. In the example, players using Traditional Chinese see Simplified Chinese, while players using Japanese see English.

CER builds the shared index using the server’s default Java locale and falls back to `en_US` for unsupported languages. The index retains the translations so players can switch languages without the plugin registering its recipes again. After changing the server locale, run `/cer reload all` to rebuild the index for existing registrations.

### Set a layout per recipe

CER chooses a [recipe layout](./layouts.md) based on the number of ingredient and result entries. Each stack occupies one slot. Default templates reserve a separate slot for the note. Both `4x4-4x2` and `6x6-2x4` arrange their eight result slots in two columns and four rows.

To specify a template or custom pattern, pass the new recipe returned by `rule.withTemplate(...)` or `rule.withLayout(...)` to `register`. For custom backgrounds, reference a registered CraftEngine image glyph in the pattern’s MiniMessage title. If the layout cannot fit all the entries, CER logs a warning and selects a default template for that recipe.

## Update and unregister

Each source namespace belongs to a single Bukkit plugin. If the example returns `null`, publish again once the service is available. Whenever you reload `transformations.yml`, call `registration.replace(recipes)` with the **complete collection** for this source. Registering the same namespace again invalidates the previous handle.

CER removes the plugin's recipes when the plugin is disabled. To remove them sooner, call `registration.unregister()` or `registration.close()`. Registration is thread-safe. CER schedules the index refresh on the global scheduler, so the index may still be updating when `register` returns.

## Administrator notifications

The `indexing.notify-admins-on-api-register` setting in `config.yml` defaults to `true`. CER notifies online administrators when a source registers, its recipe count changes, or it unregisters. Editing names or descriptions while keeping the same count does not trigger another notification. Offline administrators do not receive missed notifications when they join. Sources registered through the API require no confirmation in `/cer manage integrations`.

For example, when WoodworkingSaw registers 24 recipes, online players with `craftenginerecipe.admin` see the following message.

```text
[CER] Detected a recipe source connected through the CER API: WoodworkingSaw
Namespace: woodworkingsaw
Added 24 recipes; the index is ready.
```

## Listen for CER reloads

After a successful reload from a command or the admin menu, CER fires the Bukkit event `dev.che1s.craftenginerecipe.api.event.CerReloadCompleteEvent` on the global scheduler. A listener can use `event.getScope()` to distinguish full reloads (`ALL`), configuration reloads (`CONFIG`), and recipe reloads (`RECIPE`). If your plugin needs the latest index, read the recipe catalog at this point and delegate file writes to an asynchronous task.
