package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlimefunStationLanguagesTest {
    @Test
    void usesNamespacedRecipeGroupAndResearchKeysAndTheRequestedRegion(@TempDir Path lang) throws Exception {
        var files = Map.of(
                "languages/en/recipes.yml", "slimefun: {table: {name: Enhanced Crafting Table}}",
                "languages/de/recipes.yml", "slimefun: {fallback_station: {name: '中文工作站'}, native_translation: {name: '中文工作站'}}",
                "languages/es/recipes.yml", "slimefun: {native_translation: {name: 'Nombre localizado'}}",
                "languages/zh-CN/recipes.yml", "slimefun: {table: {name: '增强型工作台 (Enhanced Crafting Table)'}, fallback_station: {name: '中文工作站'}, native_translation: {name: '中文工作站'}}",
                "languages/zh-TW/recipes.yml", "slimefun: {table: {name: '進階合成檯(Enhanced Crafting Table)'}}",
                "languages/en/categories.yml", "slimefun: {resources: Resources}",
                "languages/en/researches.yml", "slimefun: {walking_sticks: Walking Sticks}");
        Files.writeString(lang.resolve("en_US.yml"), """
                station.name: "Guide / {station}"
                workstations:
                  addon:
                    mixer: Mixing Bowl
                  slimefun:
                    fallback_station: English Station
                    native_translation: English Station
                supplemental-notes:
                  by-id:
                    researches:
                      slimefun: {walking_sticks: {拐杖: fallback}}
                      addon: {story: {研究甲: First Tale, 研究乙: Second Tale}}
                  by-source:
                    groups:
                      addon: {材料: Materials}
                """);
        Files.writeString(lang.resolve("fr_FR.yml"), """
                station.name: "Slimefun · {station}"
                workstations:
                  slimefun:
                    fallback_station: "Atelier traduit"
                """);
        Files.writeString(lang.resolve("zh_CN.yml"), """
                workstations:
                  slimefun:
                    fallback_station: "本地工作站译名"
                """);
        var languages = SlimefunStationLanguages.load(path -> {
            String value = files.get(path);
            return value == null ? null : new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
        }, null, lang, Logger.getAnonymousLogger());
        var english = new SourceText() {
            @Override
            public String text(String key, String fallback, Object... arguments) {
                return SourceText.fallbacks().text(key, "{en_US}", arguments);
            }
        };
        var icon = RecipeItem.of("minecraft:crafting_table");
        var station = languages.station("slimefun:table", icon, "来源原文", english);
        assertEquals("Guide / Enhanced Crafting Table", station.directory().resolve("en_US"));
        assertEquals("Slimefun · 增强型工作台", station.directory().resolve("zh_CN"));
        assertEquals("Slimefun · 進階合成檯", station.directory().resolve("zh_TW"));
        assertEquals("Enhanced Crafting Table", station.type());
        assertEquals("Slimefun · English Station",
                languages.station("slimefun:fallback_station", icon, "来源原文", english).directory().resolve("de_DE"));
        assertEquals("Slimefun · Atelier traduit",
                languages.station("slimefun:fallback_station", icon, "来源原文", english).directory().resolve("fr_FR"));
        assertEquals("Slimefun · Nombre localizado",
                languages.station("slimefun:native_translation", icon, "来源原文", english).directory().resolve("es_ES"));
        assertEquals("Slimefun · 本地工作站译名",
                languages.station("slimefun:fallback_station", icon, "来源原文", english).directory().resolve("zh_CN"));
        var placeholder = RecipeItem.of("slimefun_item", "slimefun_item:test/table");
        assertEquals("Enhanced Crafting Table", station.localizePlaceholder(placeholder).localizedName("en_US"));
        assertEquals(icon, station.localizePlaceholder(icon));
        var registered = RecipeItem.of("slimefun", "slimefun:table");
        assertEquals(registered, station.localizePlaceholder(registered));
        assertEquals("Resources", languages.note("slimefun:resources", "资源", false, english));
        assertEquals("Walking Sticks", languages.note("slimefun:walking_sticks", "拐杖", true, english));
        assertEquals("来源原文", languages.station("addon:table", icon, "来源原文", english).type());
        assertEquals("Mixing Bowl", languages.station("addon:mixer", icon, "来源原文", english).type());
        assertEquals("Second Tale", languages.note("addon:story", "研究乙", true, english));
        assertEquals("自定义", languages.note("addon:story", "自定义", true, english));
        assertEquals("Materials", languages.note("addon:misc", "材料", false, english));
        assertEquals("材料", languages.note("another:misc", "材料", false, english));
        assertEquals("材料", languages.note("addon:misc", "材料", true, english));
        assertEquals("资源", languages.note("addon:resources", "资源", false, english));
    }
}
