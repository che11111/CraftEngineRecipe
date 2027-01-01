package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WorldgenChestTest {
    @Test
    void positionsMatchTheBundledArtwork() throws Exception {
        String path = "/resourcepack/cer_minecraft_worldgen_gui/resourcepack/assets/cer_minecraft_worldgen_gui/textures/gui/recipe_world.png";
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream);
            var image = ImageIO.read(stream);
            assertEquals(256, image.getWidth());
            assertEquals(256, image.getHeight());
            for (int slot : List.of(WorldgenChest.BLOCK_SLOT, WorldgenChest.TOOL_SLOT, WorldgenChest.DROP_SLOTS.get(0),
                    WorldgenChest.DROP_SLOTS.get(1), WorldgenChest.DROP_SLOTS.get(2), WorldgenChest.DROP_SLOTS.get(3))) {
                int x = 8 + 18 * (slot % 9);
                int y = 18 + 18 * (slot / 9);
                assertEquals(0xff373737, image.getRGB(x - 1, y + 8), "left border of slot " + slot);
                assertEquals(0xff8b8b8b, image.getRGB(x + 8, y + 8), "center of slot " + slot);
                assertEquals(0xffffffff, image.getRGB(x + 16, y + 8), "right border of slot " + slot);
            }
        }
    }

    @Test
    void locationOnlyPageHasNoNavigationOrDropIcons() {
        var station = new RecipeWorkstation(WorldgenRecipeProvider.STATION, RecipeItem.of("minecraft:grass_block"), "World");
        var source = new DisplayRecipe("craftengine_worldgen:test/plant", station, WorldgenChest.layout("Plant"),
                List.of(), List.of(new RecipeResult(RecipeItem.of("test:plant"), 1, WorldgenChest.BLOCK_SLOT, null)),
                List.of("Location only"), null, null);
        var presentation = WorldgenChest.present(source, WorldgenRecipeProvider.ID);
        assertNotNull(presentation);
        var layout = presentation.recipe().layout();
        assertEquals(List.of(-1, -1, -1), List.of(layout.previousSlot(), layout.backSlot(), layout.nextSlot()));
        assertEquals(List.of(WorldgenChest.BLOCK_SLOT),
                presentation.recipe().results().stream().map(RecipeResult::slot).toList());
    }

    @Test
    void preservesPagesWithExplicitNavigation() {
        var title = LocalizedText.of("zh_CN", "自然生成");
        var saved = new RecipeLayout(6, "World", -1, -1, 45, 47, 49, List.of(), false, null, title);
        var station = new RecipeWorkstation(WorldgenRecipeProvider.STATION, RecipeItem.of("minecraft:grass_block"), "World");
        for (var notes : List.of(List.<String>of(), List.of("Location"))) {
            var source = new DisplayRecipe("craftengine_worldgen:test/plant", station, saved, List.of(),
                    List.of(new RecipeResult(RecipeItem.of("test:plant"), 1, WorldgenChest.BLOCK_SLOT, null)),
                    notes, null, null);
            assertNull(WorldgenChest.present(source, WorldgenRecipeProvider.ID));
        }
    }

    @Test
    void terrainNotesAreOnlyAddedToTheThemedView() {
        var station = new RecipeWorkstation(WorldgenRecipeProvider.STATION, RecipeItem.of("minecraft:grass_block"), "World");
        var source = new DisplayRecipe("craftengine_worldgen:test/ore", station, WorldgenChest.layout("Ore"),
                List.of(new RecipeIngredient(List.of(RecipeItem.of("default:topaz_ore")), 1,
                        WorldgenChest.BLOCK_SLOT, RecipeIngredient.Role.INGREDIENT)),
                List.of(new RecipeResult(RecipeItem.of("default:topaz"), 1, WorldgenChest.DROP_SLOTS.getFirst(), null)),
                List.of("Y -32…112"), null, null);
        ChestPresentation presentation = WorldgenChest.present(source, WorldgenRecipeProvider.ID);
        assertNotNull(presentation);
        assertEquals("cer_minecraft_worldgen_gui:recipe_world", presentation.background());
        assertEquals(1, source.ingredients().size());
        var panel = presentation.recipe().ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.INFO).toList();
        assertEquals(25, panel.size());
        for (RecipeIngredient target : panel) {
            assertTrue(target.slot() % 9 < 5 && target.slot() / 9 < 5);
            assertEquals(QueryPolicy.NONE, target.query());
            assertEquals("note", target.choices().getFirst().id());
            assertEquals(source.description(), target.choices().getFirst().lore());
        }
    }
}
