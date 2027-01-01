package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class SlimefunItemTranslationsTest {
    @Test
    void namedGuideHeadsKeepTheirSourceCaptionAndLocalizedOverrides(@TempDir Path temp) throws IOException {
        String id = "minecraft:player_head/texture/89091d79ea0f59ef7ef94d7bba6e5f17f2f7d4572c44f90f76c4819a714";
        var jarFile = temp.resolve("extension.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(jarFile))) {
            for (String path : List.of("lang/en_US.yml", "translations/zh_CN/guide-heads.yml")) {
                jar.putNextEntry(new JarEntry(path));
                try (var input = getClass().getResourceAsStream("/" + path)) {
                    assertNotNull(input);
                    input.transferTo(jar);
                }
                jar.closeEntry();
            }
        }
        var translations = SlimefunItemTranslations.load(jarFile, null, Logger.getLogger("test"));
        var head = RecipeItem.of(id);
        var styledName = Component.text("Iron Golem", net.kyori.adventure.text.format.NamedTextColor.GREEN);
        var translated = translations.guideHead(head, styledName, List.of(Component.text("Drop source")));
        assertEquals(id, translated.id());
        assertEquals("<green>铁傀儡", translated.localizedName("zh_CN"));
        assertEquals("<green>Iron Golem", translated.localizedName("en_US"));
        assertEquals(List.of("Drop source"), translated.lore());
        assertEquals("Custom name", translations.guideHead(head, Component.text("Custom name"), null)
                .localizedName("zh_CN"));
        assertNull(translations.guideHead(head, null, null).name());
    }

    @Test
    void matchesEachOriginalFieldAndReadsAdministratorOverridesOnNextExport(@TempDir Path temp) throws IOException {
        Path jarFile = temp.resolve("extension.jar");
        try (var jar = new JarOutputStream(Files.newOutputStream(jarFile))) {
            for (String locale : List.of("en_US", "zh_CN", "de_DE")) {
                jar.putNextEntry(new JarEntry("lang/" + locale + ".yml"));
                jar.closeEntry();
            }
            jar.putNextEntry(new JarEntry("translations/en_US/addon.yml"));
            jar.write("""
                    items:
                      EXAMPLE:
                        source-name: 示例
                        name: Example
                        source-lore: [第一行, '', 第三行]
                        lore: [Description]
                    """.getBytes(StandardCharsets.UTF_8));
            jar.closeEntry();
        }
        var lang = temp.resolve("lang");
        var logger = Logger.getLogger("test");
        var book = SlimefunItemTranslations.load(jarFile, lang, logger);
        var original = RecipeItem.of("slimefun", "slimefun:example");
        var name = Component.text("示例");
        var lore = List.of(Component.text("第一行"), Component.empty(), Component.text("第三行"))
                .stream().map(Component.class::cast).toList();
        var item = book.apply("example", original, name, lore);
        assertEquals("Example", item.localizedName("en_US"));
        assertEquals("示例", item.localizedName("de_DE"));
        assertEquals(List.of("Description"), item.localizedLore("en_US"));
        assertEquals(List.of("第一行", "<reset>", "第三行"), item.localizedLore("zh_CN"));
        var renamed = book.apply("example", original, Component.text("服主改名"), lore);
        assertNull(renamed.localizedName("en_US"));
        assertEquals(List.of("Description"), renamed.localizedLore("en_US"));
        assertNull(book.apply("example", original, name, List.of(Component.text("定制参数"))).localizedLore("en_US"));
        assertSame(original, book.apply("other", original, name, lore));

        Files.writeString(lang.resolve("en_US/overrides.yml"), """
                items:
                  EXAMPLE:
                    name: Custom English
                """);
        Files.writeString(lang.resolve("en_US/variants.yml"), """
                items:
                  EXAMPLE:
                    source-lore: [指南]
                    lore: [Guide]
                """);
        var reloaded = SlimefunItemTranslations.load(jarFile, lang, logger);
        var guide = reloaded.apply("example", original, name, List.of(Component.text("指南")));
        assertEquals(List.of("Guide"), guide.localizedLore("en_US"));
        var updated = reloaded.apply("example", original, name, lore);
        assertEquals("Custom English", updated.localizedName("en_US"));
        assertEquals(List.of("Description"), updated.localizedLore("en_US"));
    }
}
