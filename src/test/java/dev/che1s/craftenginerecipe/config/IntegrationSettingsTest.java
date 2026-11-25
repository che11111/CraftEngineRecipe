package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IntegrationSettingsTest {
    @TempDir Path directory;

    @Test
    void legacySourceSwitchesMigrateWithoutReplacingAnExplicitIntegrationChoice() {
        YamlConfiguration main = new YamlConfiguration();
        main.set("sources.craftengine", false);
        main.set("sources.minecraft-cultivation", false);
        YamlConfiguration integrations = new YamlConfiguration();
        integrations.set("integrations.minecraft_cultivation.mode", "enabled");

        assertTrue(IntegrationSettings.migrateLegacySources(main, integrations));
        assertEquals(IntegrationSettings.Mode.DISABLED, IntegrationSettings.mode(integrations, "craftengine"));
        assertEquals(IntegrationSettings.Mode.ENABLED, IntegrationSettings.mode(integrations, "minecraft_cultivation"));
        assertFalse(integrations.isSet("integrations.craftengine_cultivation.mode"));
    }

    @Test
    void absentLegacySourceSwitchesKeepExtensionDefaultsAndNewEditorUsesIntegrationState() {
        YamlConfiguration main = new YamlConfiguration();
        YamlConfiguration integrations = new YamlConfiguration();
        YamlConfiguration inheritedDefaults = new YamlConfiguration();
        inheritedDefaults.set("sources.craftengine", true);
        main.setDefaults(inheritedDefaults);
        assertFalse(IntegrationSettings.migrateLegacySources(main, integrations));
        assertFalse(integrations.isSet("integrations"));

        PluginConfigEditor.DataSettings settings = new PluginConfigEditor.DataSettings(
                false, true, false, true, 20, 30, 32, 200);
        IntegrationSettings.setCoreSourceModes(integrations, settings);
        assertTrue(PluginConfigEditor.apply(main, settings));

        assertEquals(IntegrationSettings.Mode.DISABLED, IntegrationSettings.mode(integrations, "craftengine"));
        assertEquals(IntegrationSettings.Mode.ENABLED, IntegrationSettings.mode(integrations, "minecraft_cultivation", IntegrationSettings.Mode.ENABLED));
        assertEquals(IntegrationSettings.Mode.DISABLED, IntegrationSettings.mode(integrations, "craftengine_cultivation"));
        assertFalse(main.isSet("sources.craftengine"));
        assertFalse(main.isSet("sources.minecraft-cultivation"));
        assertFalse(main.isSet("sources.craftengine-cultivation"));
    }

    @Test
    void savingOtherDataOptionsKeepsAnUnchangedAskMode() {
        YamlConfiguration integrations = new YamlConfiguration();
        integrations.set("integrations.craftengine.mode", "ask");
        PluginConfigEditor.DataSettings settings = new PluginConfigEditor.DataSettings(
                false, true, true, false, 40, 30, 32, 200);
        assertFalse(IntegrationSettings.setCoreSourceModes(integrations, settings));
        assertEquals("ask", integrations.getString("integrations.craftengine.mode"));
    }

    @Test
    void savingIntegrationChoicesPreservesExternallyEditedConfiguration() throws Exception {
        Path file = this.directory.resolve("integrations.yml");
        String original = "# administrator settings\nintegrations: {}\n";
        Files.writeString(file, original);
        String saved = IntegrationSettings.writeIfUnchanged(file, original,
                "integrations: {craftengine: {mode: disabled}}\n");
        assertEquals(saved, Files.readString(file));

        String external = "# edited while the menu was open\nintegrations: {craftengine: {mode: ask}}\n";
        Files.writeString(file, external);
        assertThrows(java.io.IOException.class,
                () -> IntegrationSettings.writeIfUnchanged(file, saved, "integrations: {}\n"));
        assertEquals(external, Files.readString(file));
    }

    @Test
    void integrationModesAreExplicitAndInvalidModeFallsBackToAsk() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("integrations.farmersdelight.mode", "enabled");
        config.set("integrations.kaleidoscope.mode", " DISABLED ");
        config.set("integrations.customcrops.mode", "unknown");

        assertEquals(IntegrationSettings.Mode.ENABLED,
                IntegrationSettings.mode(config, "farmersdelight"));
        assertEquals(IntegrationSettings.Mode.DISABLED,
                IntegrationSettings.mode(config, "kaleidoscope"));
        assertEquals(IntegrationSettings.Mode.ASK,
                IntegrationSettings.mode(config, "customcrops"));
        assertEquals(IntegrationSettings.Mode.ASK,
                IntegrationSettings.mode(config, "not-installed"));
    }

    @Test
    void integrationsCanDeclareLinkedCategoryPresets() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("integrations.farmersdelight.category-presets",
                java.util.List.of("farmersdelight", " farmersdelight ", "extra_content"));

        assertEquals(java.util.List.of("farmersdelight", "extra_content"),
                IntegrationSettings.categoryPresets(config, "farmersdelight"));
        assertEquals(java.util.List.of(),
                IntegrationSettings.categoryPresets(config, "kaleidoscope"));
    }

    @Test
    void dialogChoicesPersistAskAndOnlyApplyCultivationChangesForRealModes() {
        YamlConfiguration config = new YamlConfiguration();

        assertTrue(IntegrationSettings.setModes(config, Map.of(
                "farmersdelight", IntegrationSettings.Mode.ENABLED)));
        assertEquals("enabled", config.getString("integrations.farmersdelight.mode"));
        assertTrue(config.getBoolean("integrations.farmersdelight.cultivation"));

        assertTrue(IntegrationSettings.setModes(config, Map.of(
                "farmersdelight", IntegrationSettings.Mode.ASK)));
        assertEquals("ask", config.getString("integrations.farmersdelight.mode"));
        assertTrue(config.getBoolean("integrations.farmersdelight.cultivation"));

        assertTrue(IntegrationSettings.setModes(config, Map.of(
                "farmersdelight", IntegrationSettings.Mode.DISABLED)));
        assertEquals("disabled", config.getString("integrations.farmersdelight.mode"));
        assertFalse(config.getBoolean("integrations.farmersdelight.cultivation", true));

        assertFalse(IntegrationSettings.setModes(config, Map.of(
                "farmersdelight", IntegrationSettings.Mode.DISABLED)));
        assertFalse(IntegrationSettings.setModes(config, Map.of(
                "not-supported", IntegrationSettings.Mode.ENABLED),
                java.util.Set.of("farmersdelight")));
    }

    @Test
    void categoryPresetModesCanBeChangedInPlace() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("category-presets", java.util.List.of(
                java.util.Map.of("id", "farmersdelight", "mode", "ask"),
                java.util.Map.of("id", "ultramarine", "mode", "ask")));

        assertTrue(IntegrationSettings.setCategoryPresetMode(
                config, "farmersdelight", IntegrationSettings.Mode.DISABLED));
        assertEquals("disabled", config.getMapList("category-presets")
                .getFirst().get("mode"));
        assertEquals("ask", config.getMapList("category-presets")
                .getLast().get("mode"));

        assertTrue(IntegrationSettings.setCategoryPresetMode(
                config, "extension-only", IntegrationSettings.Mode.DISABLED));
        assertEquals("extension-only", config.getMapList("category-presets")
                .getLast().get("id"));
        assertEquals("disabled", config.getMapList("category-presets")
                .getLast().get("mode"));
    }

    @Test
    void integrationSettingsLiveOutsideTheMainConfigFile() throws Exception {
        Path file = this.directory.resolve("config.yml");
        Files.writeString(file, """
                language: zh_CN
                sources:
                  farmersdelight: false
                """);

        try (var defaults = getClass().getResourceAsStream("/config.yml")) {
            YamlDefaultsUpdater.update(file, defaults);
        }
        YamlConfiguration updated = YamlConfiguration.loadConfiguration(file.toFile());

        assertFalse(updated.isSet("integrations"));

        YamlConfiguration integrations = new YamlConfiguration();
        try (var defaults = getClass().getResourceAsStream("/integrations.yml")) {
            integrations.load(new java.io.InputStreamReader(defaults, java.nio.charset.StandardCharsets.UTF_8));
        }
        assertFalse(integrations.isConfigurationSection("integrations"));
        assertTrue(integrations.getMapList("category-presets").isEmpty());
    }
}
