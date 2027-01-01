package dev.che1s.craftenginerecipe.integration.mekanized;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import dev.che1s.craftenginerecipe.i18n.IntegrationText;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MekanizedProviderTest {
    @Test
    void makesMekanizedRecipeItemsVisibleToPlayersWithoutAddingAnItemCategory() throws Exception {
        var preset = new YamlConfiguration();
        try (var stream = getClass().getResourceAsStream("/category-presets.yml")) {
            assertNotNull(stream);
            preset.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        assertEquals(List.of(Map.of("id", "mekanized", "visibility", "player", "category-entry", false)),
                preset.getMapList("presets"));
    }

    @Test
    void groupsMachineWorkstationsUnderTheLocalizedFolder() throws Exception {
        var preset = new YamlConfiguration();
        try (var stream = getClass().getResourceAsStream("/workstation-presets.yml")) {
            assertNotNull(stream);
            preset.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        assertEquals("mekanized", preset.getString("folder.id"));
        assertEquals("通用机械工作站", preset.getString("folder.name.zh_CN"));
        assertEquals("通用機械工作站", preset.getString("folder.name.zh_TW"));
        assertEquals(List.of("mekanized:"), preset.getStringList("presentation.station-prefixes"));
        var ids = preset.getMapList("navigation").stream().map(row -> row.get("id")).toList();
        assertEquals(27, Set.copyOf(ids).size());
        assertTrue(ids.containsAll(List.of("mekanized:crusher", "mekanized:energized_smelter",
                "mekanized:chemical_bucket_conversion")));
    }

    @Test
    void workstationNamesAndRecipeTitlesKeepTheSameLocalizationKeyInEveryLocale() throws Exception {
        var stations = new java.util.HashSet<String>();
        for (var entry : Map.of("en_US", "Mekanized·", "zh_CN", "通用机械·", "zh_TW", "通用機械·").entrySet()) {
            String locale = entry.getKey();
            var dictionary = new YamlConfiguration();
            try (var stream = getClass().getResourceAsStream("/lang/" + locale + ".yml")) {
                assertNotNull(stream);
                dictionary.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
            var language = new IntegrationText("mekanized", key -> dictionary.getString(key));
            for (String key : dictionary.getKeys(true)) {
                if (!key.startsWith("station.")) continue;
                String name = dictionary.getString(key);
                assertTrue(name.startsWith(entry.getValue()));
                assertEquals(name.indexOf('·'), name.lastIndexOf('·'));
                String type = key.substring("station.".length());
                var types = type.equals("chemical_buckets") ? List.of("bucket_filling", "bucket_draining") : List.of(type);
                for (String recipeType : types) {
                    var document = new MekanizedProvider.RecipeDocument("mekanized:fixture/" + recipeType,
                            "mekanized:" + recipeType, List.of(), List.of(), List.of(), List.of(), 0);
                    var fallback = MekanizedProvider.convert(List.of(document), SourceText.fallbacks(), emptyTags()).getFirst();
                    assertEquals(name, fallback.workstation().localizedName(locale));
                    assertEquals(name, fallback.layout().localizedTitle(locale));
                    var exported = MekanizedProvider.convert(List.of(document), language, emptyTags()).getFirst();
                    String token = "<cer-lang:mekanized:" + key + ">";
                    assertEquals(token, exported.workstation().localizedName(locale));
                    assertEquals(token, exported.layout().localizedTitle(locale));
                    stations.add(exported.workstation().id());
                }
            }
        }
        assertEquals(27, stations.size());
    }

    @Test
    void convertsActiveMachineRecipeAndKeepsMachineCostsReadable() {
        var document = new MekanizedProvider.RecipeDocument(
                "mekanized:crushing/iron_ore",
                "mekanized:crushing",
                List.of(Map.of("item", "minecraft:raw_iron", "amount", 2)),
                List.of(Map.of("item", "minecraft:iron_ingot", "amount", 3)),
                List.of(Map.of("item", "mekanized:dust_sulfur", "amount", 1)),
                List.of(Map.of("type", "machineengine:energy", "amount", 50)),
                200);

        List<DisplayRecipe> recipes = MekanizedProvider.convert(List.of(document), SourceText.fallbacks(), emptyTags());

        DisplayRecipe recipe = recipes.getFirst();
        assertEquals("mekanized:crusher", recipe.workstation().id());
        assertEquals("Mekanized·Crusher", recipe.workstation().localizedName("en_US"));
        assertEquals("通用机械·粉碎机", recipe.workstation().localizedName("zh_CN"));
        assertEquals("minecraft:raw_iron", recipe.ingredients().getFirst().choices().getFirst().id());
        assertEquals(2, recipe.ingredients().getFirst().amount());
        assertEquals("minecraft:iron_ingot", recipe.results().getFirst().item().id());
        assertEquals("Additional output.", recipe.results().get(1).note());
        assertEquals(List.of("Takes 200 game ticks.", "Uses 50 J of energy per tick."), recipe.description());
    }

    @Test
    void resolvesMachineEngineItemTagsAndCompositePredicates() {
        MekanizedProvider.ItemTagSource tags = new MekanizedProvider.ItemTagSource() {
            private final Map<String, Set<String>> members = Map.of(
                    "c:ores/iron", Set.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore"),
                    "c:raw_materials/iron", Set.of("minecraft:raw_iron", "minecraft:raw_iron_block"));

            @Override public Set<String> universe() {
                return Set.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron", "minecraft:raw_iron_block");
            }

            @Override public Set<String> members(String tag) { return this.members.getOrDefault(tag, Set.of()); }
        };

        Set<String> choices = MekanizedProvider.resolve(Map.of("any-of", List.of(
                Map.of("item-tag", "c:ores/iron"), Map.of("item", "minecraft:raw_iron"))), tags);
        assertEquals(Set.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore", "minecraft:raw_iron"), choices);

        Set<String> bannerChoices = MekanizedProvider.resolve(Map.of("all", List.of(
                Map.of("item-tag", "c:raw_materials/iron"),
                Map.of("not", Map.of("item", "minecraft:raw_iron_block")))), tags);
        assertEquals(Set.of("minecraft:raw_iron"), bannerChoices);
        assertEquals(Set.of("@tag/c:unknown"), MekanizedProvider.resolve(Map.of("item-tag", "c:unknown"), tags));
    }

    private static MekanizedProvider.ItemTagSource emptyTags() {
        return new MekanizedProvider.ItemTagSource() {
            @Override public Set<String> universe() { return Set.of(); }
            @Override public Set<String> members(String tag) { return Set.of(); }
        };
    }
}
