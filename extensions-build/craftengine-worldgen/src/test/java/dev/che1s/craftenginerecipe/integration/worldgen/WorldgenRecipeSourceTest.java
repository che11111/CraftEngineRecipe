package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class WorldgenRecipeSourceTest {
    @Test
    void sharesTheVanillaStationFolderForExactAndPrefixedIds() throws Exception {
        try (var stream = getClass().getResourceAsStream("/workstation-presets.yml")) {
            assertNotNull(stream);
            var presets = new YamlConfiguration();
            presets.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            assertEquals("minecraft", presets.getString("folder.id"));
            assertEquals(List.of("minecraft:crafting_table"), presets.getStringList("folder.icons"));
            assertEquals(List.of(Map.of("id", WorldgenRecipeProvider.STATION)), presets.getMapList("navigation"));
            assertEquals(List.of("minecraft_worldgen:natural_generation"), presets.getStringList("presentation.station-prefixes"));
        }
    }

    private static List<DisplayRecipe> generate(List<?> pools, Map<String, Object> settings) {
        var feature = new WorldgenData.Feature("test:wild", "test:crop", "minecraft:simple_block",
                List.of(), List.of("minecraft:overworld"), List.of(), null, null, null, null, List.of());
        var data = new WorldgenData(List.of(feature), Map.of("test:crop",
                Map.of("settings", settings, "loot", Map.of("pools", pools))), Map.of("test:crop", "test:plant"));
        return WorldgenRecipeSource.recipes(data, (tools, power) -> tools, SourceText.fallbacks());
    }

    @Test
    void paginatesAllProductsAndKeepsTheirActualItemIdentity() {
        var pools = IntStream.range(0, 5).mapToObj(index -> Map.of("entries", List.of(
                Map.of("type", "item", "item", "test:fruit_" + index)))).toList();
        var pages = generate(pools, Map.of());
        assertEquals(List.of(4, 1), pages.stream().map(page -> page.results().size()).toList());
        assertEquals(5, pages.stream().flatMap(page -> page.results().stream()).map(r -> r.item().id()).distinct().count());
        for (var page : pages) {
            assertEquals("minecraft_worldgen:natural_generation", page.workstation().id());
            assertEquals("minecraft:grass_block", page.workstation().icon().id());
            assertTrue(page.id().startsWith("craftengine_worldgen:"));
            assertNotNull(WorldgenChest.present(page, WorldgenRecipeProvider.ID));
            assertNull(WorldgenChest.present(page, "minecraft_worldgen"));
            var block = page.ingredients().stream().filter(ingredient -> ingredient.slot() == WorldgenChest.BLOCK_SLOT).findFirst().orElseThrow();
            assertEquals("test:plant", block.choices().getFirst().id());
        }
    }

    @Test
    void excludesTheShearsBranchWhenOnlyPickaxesCanHarvest() {
        var branches = List.of(
                Map.of("type", "item", "item", "test:impossible", "conditions", List.of(Map.of("type", "match_item", "item", "minecraft:shears"))),
                Map.of("type", "item", "item", "test:fruit"));
        var pages = generate(List.of(Map.of("entries", List.of(Map.of("type", "alternatives", "children", branches)))),
                Map.of("correct_tools", List.of("minecraft:stone_pickaxe")));
        assertEquals(1, pages.size());
        assertEquals("test:fruit", pages.getFirst().results().getFirst().item().id());
        assertEquals("minecraft:stone_pickaxe", pages.getFirst().ingredients().stream()
                .filter(i -> i.role() == RecipeIngredient.Role.TOOL).findFirst().orElseThrow().choices().getFirst().id());
    }
}
