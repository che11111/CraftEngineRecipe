package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WorldgenChestTest {
    @Test
    void vanillaPagesUseTheirOwnArtworkAndPreserveLocationNotes() {
        var station = new RecipeWorkstation("minecraft_worldgen:natural_generation",
                RecipeItem.of("minecraft:grass_block"), "World");
        var source = new DisplayRecipe("minecraft_worldgen:test/ore", station,
                WorldgenChest.layout("World"),
                List.of(new RecipeIngredient(List.of(RecipeItem.of("minecraft:diamond_ore")), 1,
                        WorldgenChest.BLOCK_SLOT, RecipeIngredient.Role.INGREDIENT)),
                List.of(new RecipeResult(RecipeItem.of("minecraft:diamond"), 1,
                        WorldgenChest.DROP_SLOTS.getFirst(), null)),
                List.of("Overworld · Y -32…112"), null, null);

        var presentation = WorldgenChest.present(source, "minecraft_worldgen",
                "cer_minecraft_worldgen_gui:recipe_world");

        assertNotNull(presentation);
        assertNull(WorldgenChest.present(source, "craftengine_worldgen"));
        assertEquals("cer_minecraft_worldgen_gui:recipe_world", presentation.background());
        assertEquals(25, presentation.recipe().ingredients().stream()
                .filter(ingredient -> ingredient.role() == RecipeIngredient.Role.INFO).count());
        assertEquals(1, source.ingredients().size());
    }

    @Test
    void vanillaArtworkContainsTheConfiguredSlots() throws Exception {
        String path = "/resourcepack/cer_minecraft_worldgen_gui/resourcepack/assets/cer_minecraft_worldgen_gui/textures/gui/recipe_world.png";
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream);
            var image = javax.imageio.ImageIO.read(stream);
            assertEquals(256, image.getWidth());
            assertEquals(256, image.getHeight());
            for (int slot : List.of(WorldgenChest.BLOCK_SLOT, WorldgenChest.TOOL_SLOT,
                    WorldgenChest.DROP_SLOTS.getFirst(), WorldgenChest.DROP_SLOTS.get(1),
                    WorldgenChest.DROP_SLOTS.get(2), WorldgenChest.DROP_SLOTS.get(3))) {
                int x = 8 + 18 * (slot % 9);
                int y = 18 + 18 * (slot / 9);
                assertEquals(0xff373737, image.getRGB(x - 1, y + 8));
                assertEquals(0xff8b8b8b, image.getRGB(x + 8, y + 8));
                assertEquals(0xffffffff, image.getRGB(x + 16, y + 8));
            }
        }
    }
}
