package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginConfigEditorTest {
    @Test
    void writesValidatedGeneralSettings() {
        YamlConfiguration config = new YamlConfiguration();

        assertTrue(PluginConfigEditor.apply(config, new PluginConfigEditor.GeneralSettings(
                "workstations", false, false, true, false)));

        assertEquals("workstations", config.getString("browser.default-main-page"));
        assertFalse(config.getBoolean("personalization.enabled"));
        assertFalse(config.getBoolean("browser.remember-last-page"));
        assertTrue(config.getBoolean("hotkey.enabled"));
        assertFalse(config.getBoolean("check-for-updates"));
    }

    @Test
    void rejectsInvalidOptionsWithoutPartiallyWriting() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("browser.default-main-page", "namespaces");

        assertFalse(PluginConfigEditor.apply(config, new PluginConfigEditor.GeneralSettings(
                "invalid", false, false, false, false)));
        assertEquals("namespaces", config.getString("browser.default-main-page"));
    }

    @Test
    void writesDataSettingsOnlyWhenAllNumbersAreInRange() {
        YamlConfiguration config = new YamlConfiguration();
        PluginConfigEditor.DataSettings valid = new PluginConfigEditor.DataSettings(
                true, true, false, false, 40, 60, 48, 300);

        assertTrue(PluginConfigEditor.apply(config, valid));
        assertEquals(40, config.getInt("recipes.poll-interval"));
        assertEquals(60, config.getInt("recipe.rotate-interval"));
        assertEquals(48, config.getInt("search.max-length"));
        assertEquals(300, config.getInt("search.max-results"));

        PluginConfigEditor.DataSettings invalid = new PluginConfigEditor.DataSettings(
                true, true, true, true, 9, 60, 48, 300);
        assertFalse(PluginConfigEditor.apply(config, invalid));
        assertEquals(40, config.getInt("recipes.poll-interval"));
    }

    @Test
    void numberParserAcceptsOnlyInclusiveConfiguredBounds() {
        assertEquals(10, PluginConfigEditor.parseWithinRange("10", 10, 200));
        assertEquals(200, PluginConfigEditor.parseWithinRange(" 200 ", 10, 200));
        assertNull(PluginConfigEditor.parseWithinRange("9", 10, 200));
        assertNull(PluginConfigEditor.parseWithinRange("201", 10, 200));
        assertNull(PluginConfigEditor.parseWithinRange("many", 10, 200));
    }

    @Test
    void writesValidatedRecipeBookSettings() {
        YamlConfiguration config = new YamlConfiguration();
        List<String> lore = List.of("<#D4AF37>Book</#D4AF37>", "Left: {left}");

        assertTrue(PluginConfigEditor.apply(config,
                new PluginConfigEditor.BookSettings(false, true, "zh_CN", "  Gold Book  ", lore)));

        assertFalse(config.getBoolean("recipe-book.enabled", true));
        assertTrue(config.getBoolean("recipe-book.crafting-enabled"));
        assertEquals("Gold Book", config.getString("recipe-book.name-overrides.zh_CN"));
        assertEquals(lore, config.getStringList("recipe-book.lore-overrides.zh_CN"));

        assertFalse(PluginConfigEditor.apply(config,
                new PluginConfigEditor.BookSettings(true, true, "zh_CN", " ", lore)));
        assertFalse(config.getBoolean("recipe-book.enabled", true));
    }

    @Test
    void reloadScopeOnlyRebuildsRecipesWhenRecipeInputsChange() {
        YamlConfiguration config = new YamlConfiguration();
        YamlConfiguration sources = new YamlConfiguration();
        config.set("browser.default-main-page", "workstations");
        sources.set("integrations.craftengine.mode", "enabled");
        config.set("recipe-book.enabled", true);
        PluginConfigEditor.RuntimeSnapshot initial =
                PluginConfigEditor.runtimeSnapshot(config, source -> IntegrationSettings.mode(sources, source, IntegrationSettings.Mode.ENABLED) == IntegrationSettings.Mode.ENABLED);

        config.set("search.max-results", 300);
        config.set("recipe.rotate-interval", 40);
        assertEquals(PluginConfigEditor.ReloadScope.PLUGIN_CONFIG,
                PluginConfigEditor.reloadScope(initial,
                        PluginConfigEditor.runtimeSnapshot(config, source -> IntegrationSettings.mode(sources, source, IntegrationSettings.Mode.ENABLED) == IntegrationSettings.Mode.ENABLED)));

        sources.set("integrations.craftengine.mode", "disabled");
        assertEquals(PluginConfigEditor.ReloadScope.PLUGIN_CONFIG_AND_RECIPE_INDEX,
                PluginConfigEditor.reloadScope(initial,
                        PluginConfigEditor.runtimeSnapshot(config, source -> IntegrationSettings.mode(sources, source, IntegrationSettings.Mode.ENABLED) == IntegrationSettings.Mode.ENABLED)));

        sources.set("integrations.craftengine.mode", "enabled");
        config.set("recipe-book.crafting-enabled", false);
        assertEquals(PluginConfigEditor.ReloadScope.PLUGIN_CONFIG_AND_RECIPE_INDEX,
                PluginConfigEditor.reloadScope(initial,
                        PluginConfigEditor.runtimeSnapshot(config, source -> IntegrationSettings.mode(sources, source, IntegrationSettings.Mode.ENABLED) == IntegrationSettings.Mode.ENABLED)));
    }

    @Test
    void recipeBookDisplayChangesDoNotRequireRecipeReload() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("recipe-book.enabled", true);
        config.set("recipe-book.crafting-enabled", true);
        PluginConfigEditor.RuntimeSnapshot initial =
                PluginConfigEditor.runtimeSnapshot(config, ignored -> true);

        config.set("recipe-book.name-overrides.zh_CN", "A new display name");
        config.set("recipe-book.lore-overrides.zh_CN", List.of("A new lore line"));

        assertEquals(PluginConfigEditor.ReloadScope.PLUGIN_CONFIG,
                PluginConfigEditor.reloadScope(initial,
                        PluginConfigEditor.runtimeSnapshot(config, ignored -> true)));
    }
}
