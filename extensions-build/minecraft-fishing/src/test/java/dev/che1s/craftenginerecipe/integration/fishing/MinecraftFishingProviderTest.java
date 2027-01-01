package dev.che1s.craftenginerecipe.integration.fishing;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MinecraftFishingProviderTest {
    private static final MinecraftFishingProvider PROVIDER = new MinecraftFishingProvider();

    @Test
    void vanillaCatchHasSearchableResultReusableRodAndConditions() {
        var table = new VanillaFishingLoot.Catch("minecraft:gameplay/fishing/junk", "minecraft:bamboo", 1,
                false, List.of("minecraft:jungle", "minecraft:sparse_jungle", "minecraft:bamboo_jungle"), false, false);
        var page = MinecraftFishingProvider.pages(List.of(table), SourceText.fallbacks()).getFirst();
        assertEquals("minecraft_fishing:fishing", page.workstation().id());
        assertEquals("minecraft:fishing_rod", page.workstation().icon().id());
        assertEquals(24, page.layout().workstationSlot());
        var water = page.ingredients().getFirst();
        assertEquals(6, water.slot());
        assertEquals(RecipeIngredient.Role.INFO, water.role());
        assertEquals("minecraft:water_bucket", water.choices().getFirst().id());
        assertNull(water.choices().getFirst().lore());
        assertFalse(page.consumes(water));
        var result = page.results().getFirst();
        assertEquals(42, result.slot());
        assertEquals("minecraft:bamboo", result.item().id());
        assertEquals(QueryPolicy.BOTH, result.query());
        assertEquals(List.of("Catch pool: Junk", "Fish with a rod in water.",
                "Fishing biomes: <lang:biome.minecraft.jungle>, <lang:biome.minecraft.sparse_jungle>, <lang:biome.minecraft.bamboo_jungle>"),
                page.description());
        assertEquals(MinecraftFishingProvider.BACKGROUND, PROVIDER.chestPresentation(page, null).background());
        var custom = new DisplayRecipe(page.id(), page.workstation(),
                new RecipeLayout(6, "<image:custom:layout>", 24, -1, -1, -1, -1),
                page.ingredients(), page.results(), page.description(), null, null);
        assertNull(PROVIDER.chestPresentation(custom, null));
    }

    @Test
    void treasuresDescribeTheirRequirementsAndDistinctRollsRemainAddressable() {
        var entry = new VanillaFishingLoot.Catch("minecraft:gameplay/fishing/treasure", "minecraft:fishing_rod", 1,
                true, List.of(), true, true);
        var pages = MinecraftFishingProvider.pages(List.of(entry, entry), SourceText.fallbacks());
        assertEquals(2, pages.stream().map(DisplayRecipe::id).distinct().count());
        var notes = pages.getFirst().description();
        assertTrue(notes.contains("The bobber must be in open water."));
        assertTrue(notes.contains("Enchantments are rolled when the item is caught."));
        assertTrue(notes.contains("Remaining durability varies."));
    }

    @Test
    void extensionLoadsItsOwnLanguagesAndSharedFishingBackground() throws Exception {
        var descriptor = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/extension.yml").toFile());
        assertEquals(PROVIDER.id(), descriptor.getString("id"));
        assertEquals(List.of("cer_cf_gui"), descriptor.getStringList("resource-packs"));
        assertEquals(List.of(), descriptor.getList("dependencies.plugins"));
        var langDir = Path.of("src/main/resources/lang");
        for (String locale : descriptor.getStringList("supported-languages")) {
            var translations = YamlConfiguration.loadConfiguration(langDir.resolve(locale + ".yml").toFile());
            for (String key : List.of("station","pool.fish","pool.junk","pool.treasure","note.pool","note.water",
                    "note.open_water","note.biomes","note.enchanted","note.damaged")) {
                assertNotNull(translations.getString(key), locale + " " + key);
            }
        }
        assertTrue(Files.readString(langDir.resolve("zh_CN.yml")).contains("原版·鱼获"));
        assertNotNull(getClass().getResource("/resourcepack/cer_cf_gui/resourcepack/assets/cer_cf_gui/textures/gui/recipe_ocean_fishing.png"));
    }
}
