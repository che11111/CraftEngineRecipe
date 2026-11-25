package dev.che1s.craftenginerecipe.dialog;

import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigEditorLanguageTest {
    @TempDir Path temporary;

    @Test
    void booleanStatesRemainReadableWhenLanguageKeysAreMissing() {
        LanguageManager language = new LanguageManager(this.temporary,
                key -> new ByteArrayInputStream("ui:\n  personalization:\n    title: Test\n"
                        .getBytes(StandardCharsets.UTF_8)), Logger.getAnonymousLogger());
        assertEquals("开启", ConfigEditorDialogService.booleanText(language.view("zh_CN"), true));
        assertEquals("关闭", ConfigEditorDialogService.booleanText(language.view("zh_CN"), false));
        assertEquals("Enabled", ConfigEditorDialogService.booleanText(language.view("en_US"), true));
        assertEquals("Disabled", ConfigEditorDialogService.booleanText(language.view("en_US"), false));
    }

    @Test
    void everyBundledLanguageProvidesAndUsesItsOwnBooleanStateTexts() throws Exception {
        LanguageManager language = new LanguageManager(this.temporary,
                key -> getClass().getClassLoader().getResourceAsStream(key), Logger.getAnonymousLogger());
        language.load("zh_CN");
        for (String locale : LanguageManager.supportedLocales()) {
            YamlConfiguration config = new YamlConfiguration();
            try (InputStream input = getClass().getClassLoader().getResourceAsStream("lang/" + locale + ".yml")) {
                assertNotNull(input, locale);
                config.load(new java.io.InputStreamReader(input, StandardCharsets.UTF_8));
            }
            for (boolean value : List.of(true, false)) {
                String key = value ? "ui.personalization.on" : "ui.personalization.off";
                assertTrue(config.isString(key), locale + ": " + key);
                String state = ConfigEditorDialogService.booleanText(language.view(locale), value);
                assertEquals(config.getString(key), state, locale + ": " + key);
                assertFalse(state.isBlank() || state.startsWith("ui."), locale + ": " + state);
            }
        }
    }

    @Test
    void everyConfigEditorControlAndMessageIsLocalized() throws Exception {
        List<String> keys = List.of(
                "ui.management.config-name",
                "ui.management.config-lore",
                "ui.management.config-summary",
                "ui.management.menu-packs-name",
                "ui.management.menu-packs-lore",
                "ui.management.menu-packs-summary",
                "ui.management.menu-pack-state",
                "ui.management.menu-pack-preference-hint",
                "ui.management.menu-pack-left-click",
                "ui.management.menu-pack-right-click",
                "ui.management.menu-packs-preview-title",
                "ui.management.menu-packs-preview-back",
                "ui.integration-config.source-file",
                "ui.config-editor.home-title",
                "ui.config-editor.home-description",
                "ui.config-editor.general-title",
                "ui.config-editor.data-title",
                "ui.config-editor.recipe-book-title",
                "ui.config-editor.description",
                "ui.config-editor.description-plugin",
                "ui.config-editor.description-recipe",
                "ui.config-editor.save",
                "ui.config-editor.cancel",
                "ui.config-editor.landing-page",
                "ui.config-editor.personalization",
                "ui.config-editor.remember-page",
                "ui.config-editor.hotkey",
                "ui.config-editor.updates",
                "ui.config-editor.source-craftengine",
                "ui.config-editor.source-minecraft-cultivation",
                "ui.config-editor.source-craftengine-cultivation",
                "ui.config-editor.auto-reload",
                "ui.config-editor.poll-interval",
                "ui.config-editor.rotate-interval",
                "ui.config-editor.search-max-length",
                "ui.config-editor.search-max-results",
                "ui.config-editor.open-recipe-book",
                "ui.config-editor.back-home",
                "ui.config-editor.back-home-tooltip",
                "ui.config-editor.recipe-book-enabled",
                "ui.config-editor.recipe-book-crafting-enabled",
                "ui.config-editor.recipe-book-name",
                "ui.config-editor.recipe-book-lore",
                "ui.personalization.book-action-auto-left",
                "ui.personalization.book-action-auto-right",
                "ui.personalization.book-action-search",
                "ui.personalization.book-action-offhand-usage",
                "ui.personalization.book-action-target-usage",
                "ui.personalization.book-action-personalization",
                "ui.personalization.hotkey-enabled",
                "ui.personalization.on",
                "ui.personalization.off",
                "ui.personalization.restore-defaults",
                "messages.offhand-no-usage",
                "messages.target-block-no-usage",
                "messages.personalization-reset",
                "messages.config-invalid",
                "messages.config-save-started",
                "messages.config-saved",
                "messages.config-save-failed",
                "messages.config-plugin-save-started",
                "messages.config-plugin-saved",
                "messages.config-recipe-save-started",
                "messages.config-recipe-saved",
                "messages.menu-pack-default-changed",
                "messages.menu-pack-reload-required",
                "messages.debug-usage",
                "messages.debug-status-environment",
                "messages.debug-status-runtime",
                "messages.debug-status-index",
                "messages.debug-status-resources",
                "messages.debug-sources-header",
                "messages.debug-source",
                "messages.debug-source-unavailable",
                "messages.debug-integrity",
                "messages.debug-report-busy",
                "messages.debug-report-start",
                "messages.debug-report-success",
                "messages.debug-report-failed",
                "messages.debug-performance-environment",
                "messages.debug-performance-status",
                "messages.debug-performance-recent",
                "logs.debug-report-failed");
        for (String locale : dev.che1s.craftenginerecipe.i18n.LanguageManager.supportedLocales()) {
            YamlConfiguration config = new YamlConfiguration();
            try (InputStream input = getClass().getClassLoader()
                    .getResourceAsStream("lang/" + locale + ".yml")) {
                assertNotNull(input, locale);
                config.load(new java.io.InputStreamReader(
                        input, java.nio.charset.StandardCharsets.UTF_8));
            }
            for (String key : keys) assertTrue(config.isSet(key), locale + ": " + key);
        }
    }
}
