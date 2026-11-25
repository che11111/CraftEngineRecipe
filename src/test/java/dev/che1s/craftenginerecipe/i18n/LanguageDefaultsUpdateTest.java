package dev.che1s.craftenginerecipe.i18n;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LanguageDefaultsUpdateTest {
    private static final List<String> LOCALES = List.of("zh_CN", "en_US");

    @TempDir
    Path dataFolder;

    @BeforeEach
    void createLanguageDirectory() throws Exception {
        Files.createDirectories(this.dataFolder.resolve("lang"));
    }

    @Test
    void loadingAddsMissingShortcutKeysToBothFilesAndPreservesCustomText() throws Exception {
        for (String locale : LOCALES) {
            Files.writeString(this.file(locale), """
                    # A server owner's existing translations.
                    prefix: 'Custom %s prefix '
                    ui:
                      content:
                        info:
                          name: 'Custom %s instructions'
                        search:
                          name: 'Custom %s search'
                    """.formatted(locale, locale, locale), StandardCharsets.UTF_8);
            assertFalse(this.readFile(locale).contains("ui.content.info.lore"));
        }

        LanguageManager language = this.manager();
        // 未启用的内置语言文件也必须一并更新。
        language.load("en_US");

        for (String locale : LOCALES) {
            YamlConfiguration updated = this.readFile(locale);
            YamlConfiguration bundled = bundled(locale);
            for (String path : List.of("ui.content.info.lore", "ui.content.hand.name", "ui.content.hand.lore",
                    "ui.content.workstations.name", "ui.content.workstations.lore",
                    "ui.workstations.categories.smithing")) {
                assertTrue(updated.contains(path), locale + ": " + path);
                assertEquals(bundled.get(path), updated.get(path), locale + ": " + path);
            }
            assertEquals("Custom " + locale + " prefix ", updated.getString("prefix"));
            assertEquals("Custom " + locale + " instructions", updated.getString("ui.content.info.name"));
            assertEquals("Custom " + locale + " search", updated.getString("ui.content.search.name"));

            language.load(locale);
            assertEquals("Custom " + locale + " prefix ", language.text("prefix"));
            assertEquals("Custom " + locale + " instructions", language.text("ui.content.info.name"));
            assertEquals(bundled.getStringList("ui.content.info.lore"), language.list("ui.content.info.lore"));
        }
    }

    @Test
    void existingEmptyTextAndLoreListsRemainDeliberateOverrides() throws Exception {
        for (String locale : LOCALES) {
            Files.writeString(this.file(locale), """
                    prefix: ''
                    ui:
                      content:
                        info:
                          lore: []
                        hand:
                          name: 'My hand button'
                          lore: []
                        search:
                          name: ''
                    """, StandardCharsets.UTF_8);
        }

        LanguageManager language = this.manager();
        for (String locale : LOCALES) {
            language.load(locale);
            YamlConfiguration updated = this.readFile(locale);
            assertEquals("", updated.getString("prefix"));
            assertEquals("", updated.getString("ui.content.search.name"));
            assertEquals("My hand button", updated.getString("ui.content.hand.name"));
            for (String path : List.of("ui.content.info.lore", "ui.content.hand.lore")) {
                assertTrue(updated.isList(path));
                assertEquals(List.of(), updated.getStringList(path));
                assertEquals(List.of(), language.list(path));
            }
            assertEquals("", language.text("prefix"));
            assertEquals("", language.text("ui.content.search.name"));
            assertEquals("My hand button", language.text("ui.content.hand.name"));
        }
    }

    @Test
    void legacyMenuHelpUsesTheNewCommandWithoutReplacingOwnerTranslationsOnDisk() throws Exception {
        Map<String, Map<String, String>> original = new LinkedHashMap<>();
        Map<String, Map<String, String>> expected = new LinkedHashMap<>();
        for (String locale : LOCALES) {
            Map<String, String> oldHelp = Map.of(
                    "messages.menu-default-usage", "<aqua>Owner " + locale
                            + ": /cer manage menu default \\<my_menu></aqua>",
                    "messages.menu-enable-usage", "<green>Owner " + locale
                            + ": /cer manage menu enable \\<my_menu|all></green>",
                    "messages.menu-disable-usage", "<red>Owner " + locale
                            + ": /cer manage menu disable \\<my_menu></red>",
                    "messages.manage-usage", "<yellow>Owner " + locale
                            + ": /cer manage [applied|unapplied|work-station|integrations|menu-packs|menu] custom suffix</yellow>",
                    "messages.custom-help", "<gray>Keep /cer manage menu default and [menu-packs|menu] here</gray>");
            original.put(locale, oldHelp);
            expected.put(locale, Map.of(
                    "messages.menu-default-usage", "<aqua>Owner " + locale
                            + ": /cer manage menu-packs default \\<my_menu></aqua>",
                    "messages.menu-enable-usage", "<green>Owner " + locale
                            + ": /cer manage menu-packs enable \\<my_menu|all></green>",
                    "messages.menu-disable-usage", "<red>Owner " + locale
                            + ": /cer manage menu-packs disable \\<my_menu></red>",
                    "messages.manage-usage", "<yellow>Owner " + locale
                            + ": /cer manage [applied|unapplied|work-station|integrations|menu-packs] custom suffix</yellow>",
                    "messages.custom-help", oldHelp.get("messages.custom-help")));
            YamlConfiguration oldFile = bundled(locale);
            oldHelp.forEach(oldFile::set);
            oldFile.set("messages.menu-packs-usage", null);
            oldFile.save(this.file(locale).toFile());
        }

        LanguageManager language = this.manager();
        language.load("zh_CN");
        language.load("en_US");

        for (String locale : LOCALES) {
            YamlConfiguration saved = this.readFile(locale);
            for (var entry : original.get(locale).entrySet()) {
                assertEquals(entry.getValue(), saved.getString(entry.getKey()), locale + " disk " + entry.getKey());
            }
            for (var entry : expected.get(locale).entrySet()) {
                assertEquals(entry.getValue(), language.view(locale).text(entry.getKey()),
                        locale + " runtime " + entry.getKey());
            }
            assertEquals(bundled(locale).getString("messages.menu-packs-usage"),
                    language.view(locale).text("messages.menu-packs-usage"), locale + " new help");
        }
    }

    @Test
    void loadingAgainDoesNotRewriteCompleteLanguageFiles() throws Exception {
        LanguageManager language = this.manager();
        language.load("zh_CN");
        Map<String, byte[]> before = new LinkedHashMap<>();
        Map<String, FileTime> timestamps = new LinkedHashMap<>();
        for (String locale : LOCALES) {
            before.put(locale, Files.readAllBytes(this.file(locale)));
            Files.setLastModifiedTime(this.file(locale), FileTime.fromMillis(946684800000L));
            timestamps.put(locale, Files.getLastModifiedTime(this.file(locale)));
        }

        language.load("en_US");
        language.load("zh_CN");

        for (String locale : LOCALES) {
            assertArrayEquals(before.get(locale), Files.readAllBytes(this.file(locale)), locale);
            assertEquals(timestamps.get(locale), Files.getLastModifiedTime(this.file(locale)), locale);
        }
    }

    @Test
    void oldBundledInterfaceDefaultsUseFriendlyNamesAndFeedbackAfterAnUpgrade() throws Exception {
        for (String locale : LOCALES) {
            YamlConfiguration oldFile = bundled(locale);
            legacyInterfaceDefaults(locale).forEach(oldFile::set);
            oldFile.set("ui.management.categories-file", null);
            oldFile.set("ui.search.scope-global", null);
            oldFile.set("messages.config-invalid-number", null);
            oldFile.save(this.file(locale).toFile());
        }
        LanguageManager language = this.manager();
        language.load("zh_CN");
        language.load("en_US");

        for (String locale : LOCALES) {
            YamlConfiguration current = bundled(locale);
            YamlConfiguration saved = this.readFile(locale);
            for (var entry : legacyInterfaceDefaults(locale).entrySet()) {
                assertEquals(entry.getValue(), saved.getString(entry.getKey()), locale + " unchanged file");
                assertEquals(current.getString(entry.getKey()), language.view(locale).text(entry.getKey()),
                        locale + " migrated interface " + entry.getKey());
            }
            for (String key : List.of("ui.management.categories-file", "ui.search.scope-global",
                    "messages.config-invalid-number")) {
                assertEquals(current.getString(key), saved.getString(key), locale + " added " + key);
            }
        }
    }

    @Test
    void friendlyInterfaceMigrationPreservesCustomAndDeliberatelyEmptyValues() throws Exception {
        YamlConfiguration custom = bundled("zh_CN");
        Map<String, String> customized = Map.of(
                "ui.management.categories-name", "<gold>我的分类</gold>",
                "ui.management.categories-lore", "<#B8C0CC>Manage applied namespaces and custom buttons</#B8C0CC>",
                "ui.management.config-name", "",
                "ui.search.result-title", "<white>查询 <keyword></white>",
                "ui.common.no-recipe", "<red>自定义的无配方说明</red>");
        customized.forEach(custom::set);
        custom.set("ui.management.config-lore", List.of());
        custom.save(this.file("zh_CN").toFile());
        LanguageManager language = this.manager();
        language.load("zh_CN");
        language.load("en_US");

        for (var entry : customized.entrySet()) {
            assertEquals(entry.getValue(), language.view("zh_CN").text(entry.getKey()), entry.getKey());
            assertEquals(entry.getValue(), this.readFile("zh_CN").getString(entry.getKey()), entry.getKey());
        }
        assertEquals(List.of(), language.view("zh_CN").list("ui.management.config-lore"));
        assertEquals(List.of(), this.readFile("zh_CN").getStringList("ui.management.config-lore"));
    }

    @Test
    void missingTranslationKeysCanUseReadableCodeFallbacks() {
        LanguageManager language = this.manager();
        language.load("zh_CN");

        assertEquals("开启", language.textOr("ui.missing.boolean", "开启"));
        assertEquals("仅管理员", PlainTextComponentSerializer.plainText().serialize(
                language.componentOr("ui.missing.visibility", "仅管理员")));
        assertEquals("按钮名称<name>", PlainTextComponentSerializer.plainText().serialize(
                language.component("ui.button-editor.name")));
        assertEquals("按钮提示<lore>（每行一条）", PlainTextComponentSerializer.plainText().serialize(
                language.component("ui.button-editor.lore")));
        assertEquals("顶层分类提示<lore>（每行一条）",
                PlainTextComponentSerializer.plainText().serialize(
                        language.component("ui.unapplied-editor.icon-lore")));
        assertEquals("子分类提示<lore>（每行一条）",
                PlainTextComponentSerializer.plainText().serialize(
                        language.component("ui.unapplied-editor.sub-icon-lore")));
    }

    @Test
    void existingLanguageAndUiValuesStayExact() throws Exception {
        String oldTitle = "<white><image:cer:main>Old title <category>";
        Files.writeString(this.file("zh_CN"), """
                ui:
                  browser:
                    title: '<white><image:cer:main>Old title <category>'
                  recipe:
                    title-smithing: '<gray>自定义锻造</gray>'
                """, StandardCharsets.UTF_8);
        LanguageManager language = this.manager();

        language.load("zh_CN");
        YamlConfiguration menu = new YamlConfiguration();
        menu.set("browser.title", oldTitle);
        menu.set("recipe.title-smithing", "<gray>自定义锻造</gray>");

        assertEquals(oldTitle, language.text("ui.browser.title"));
        assertEquals(oldTitle, language.uiText(menu, "browser.title"));
        assertEquals("<gray>自定义锻造</gray>", language.text("ui.recipe.title-smithing"));
        assertEquals("<gray>自定义锻造</gray>", language.uiText(menu, "recipe.title-smithing"));
    }

    @Test
    void malformedLanguageFilesStayUntouchedAndRuntimeUsesBundledTranslations() throws Exception {
        byte[] malformed = "# Keep the owner's broken file intact.\nprefix: custom\nui: [unterminated\n"
                .getBytes(StandardCharsets.UTF_8);
        for (String locale : LOCALES) {
            Files.write(this.file(locale), malformed);
        }

        LanguageManager language = this.manager();
        for (String locale : LOCALES) {
            language.load(locale);
            YamlConfiguration bundled = bundled(locale);
            assertEquals(locale, language.locale());
            assertEquals(bundled.getString("prefix"), language.text("prefix"));
            assertEquals(bundled.getString("ui.content.hand.name"), language.text("ui.content.hand.name"));
            assertEquals(bundled.getStringList("ui.content.info.lore"), language.list("ui.content.info.lore"));
            for (String saved : LOCALES) {
                assertArrayEquals(malformed, Files.readAllBytes(this.file(saved)), saved);
            }
        }
    }

    /** 模拟升级前的已发布文件，独立于迁移表保留历史格式。 */
    private static Map<String, String> legacyInterfaceDefaults(String locale) {
        if ("zh_CN".equals(locale)) return Map.ofEntries(
                Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                Map.entry("ui.management.categories-lore", "<#B8C0CC>管理已应用的命名空间与自定义按钮</#B8C0CC>"),
                Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>检查、编辑并应用尚未进入正式菜单的条目</#B8C0CC>"),
                Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                Map.entry("ui.management.workstations-lore", "<#B8C0CC>调整合成器与自定义按钮的显示顺序</#B8C0CC>"),
                Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                Map.entry("ui.management.integrations-lore", "<#B8C0CC>配置插件与资源包的特别适配</#B8C0CC>"),
                Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>当前支持的菜单包及其启用状态</#B8C0CC>"),
                Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                Map.entry("ui.management.config-lore", "<#B8C0CC>配置语言、数据来源、搜索、快捷键与流程行为</#B8C0CC>"),
                Map.entry("ui.common.no-recipe", "<#B8C0CC>该物品暂无配方</#B8C0CC>"),
                Map.entry("ui.common.no-usage", "<#B8C0CC>该物品暂无用途</#B8C0CC>"),
                Map.entry("ui.search.result-title", "<bold><#374151>搜索结果</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
        );
        return Map.ofEntries(
                Map.entry("ui.management.categories-name", "<#D8B278>categories.yml</#D8B278>"),
                Map.entry("ui.management.categories-lore", "<#B8C0CC>Manage applied namespaces and custom buttons</#B8C0CC>"),
                Map.entry("ui.management.unapplied-name", "<#D8B278>categories-unapplied.yml</#D8B278>"),
                Map.entry("ui.management.unapplied-nav-lore", "<#B8C0CC>Review, edit and apply entries not yet present in the active menu</#B8C0CC>"),
                Map.entry("ui.management.workstations-name", "<#D8B278>workstations.yml</#D8B278>"),
                Map.entry("ui.management.workstations-lore", "<#B8C0CC>Adjust workstation and custom button display order</#B8C0CC>"),
                Map.entry("ui.management.integrations-name", "<#D8B278>integrations.yml</#D8B278>"),
                Map.entry("ui.management.integrations-lore", "<#B8C0CC>Configure special support for plugins and resource packs</#B8C0CC>"),
                Map.entry("ui.management.menu-packs-name", "<#D8B278>menu-packs</#D8B278>"),
                Map.entry("ui.management.menu-packs-lore", "<#B8C0CC>Supported menu packs and their current availability</#B8C0CC>"),
                Map.entry("ui.management.config-name", "<#D8B278>config.yml</#D8B278>"),
                Map.entry("ui.management.config-lore", "<#B8C0CC>Configure language, data sources, search, hotkeys and workflow behavior</#B8C0CC>"),
                Map.entry("ui.common.no-recipe", "<#B8C0CC>This item has no recipes</#B8C0CC>"),
                Map.entry("ui.common.no-usage", "<#B8C0CC>This item has no uses</#B8C0CC>"),
                Map.entry("ui.search.result-title", "<bold><#374151>Search Results</#374151> <#465D70>»</#465D70> <#293341><keyword></#293341></bold>")
        );
    }

    private LanguageManager manager() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return new LanguageManager(this.dataFolder,
                resource -> LanguageDefaultsUpdateTest.class.getClassLoader().getResourceAsStream(resource), logger);
    }

    private Path file(String locale) {
        return this.dataFolder.resolve("lang").resolve(locale + ".yml");
    }

    private YamlConfiguration readFile(String locale) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(this.file(locale).toFile());
        return yaml;
    }

    private static YamlConfiguration bundled(String locale) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (var stream = LanguageDefaultsUpdateTest.class.getClassLoader().getResourceAsStream("lang/" + locale + ".yml");
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            yaml.load(reader);
        }
        return yaml;
    }
}
