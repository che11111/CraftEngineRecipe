package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeIngredient.Role;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.recipe.presentation.RecipePresentation;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class VanillaStationPageTest {
    @Test
    void gameSlotsLineUpWithTheBundledArtwork() throws Exception {
        for (var station : VanillaStationPage.values()) {
            String name = station.image().split(":")[1];
            String path = "/resources/cer_vanilla_gui/resourcepack/assets/cer_vanilla_gui/textures/gui/" + name + ".png";
            try (var stream = getClass().getResourceAsStream(path)) {
                assertNotNull(stream, path);
                var image = ImageIO.read(stream);
                assertSlot(image, station.resultSlot());
                if (station.fuelSlot() >= 0) assertSlot(image, station.fuelSlot());
                if (station == VanillaStationPage.CRAFTING) {
                    for (int saved : List.of(10, 11, 12, 19, 20, 21, 28, 29, 30)) {
                        int cell = station.inputSlot(0, saved, Role.INGREDIENT);
                        assertEquals(saved + 2, cell);
                        assertSlot(image, cell);
                    }
                } else if (station == VanillaStationPage.TREE) {
                    var tree = recipe(4, input(Role.INGREDIENT), input(Role.INGREDIENT));
                    var slots = station.slots(tree).stream().map(RecipeSlotMap.Slot::slot).toList();
                    assertEquals(List.of(1, 3, 5, 6, 14, 15), slots);
                    for (int cell : slots) assertSlot(image, cell);
                } else {
                    assertSlot(image, station.inputSlot(0, 19, Role.INGREDIENT));
                }
            }
        }
        assertEquals(15, VanillaStationPage.BREWING.inputSlot(1, 20, Role.INGREDIENT));
        assertEquals(32, VanillaStationPage.BREWING.inputSlot(0, 19, Role.CONTAINER));
        assertEquals(13, VanillaStationPage.BREWING.inputSlot(2, 21, Role.FUEL));
    }

    @Test
    void checksTheActualSlotsForEveryIngredientAndOutput() {
        var ingredient = input(Role.INGREDIENT);
        var fuel = input(Role.FUEL);
        assertTrue(VanillaStationPage.SMELTING.canDisplay(recipe(1, ingredient)));
        assertTrue(VanillaStationPage.SMELTING.canDisplay(recipe(1, fuel, ingredient)));
        assertFalse(VanillaStationPage.SMELTING.canDisplay(recipe(1, ingredient, ingredient)));
        assertFalse(VanillaStationPage.SMELTING.canDisplay(recipe(2, ingredient)));
        assertTrue(VanillaStationPage.CAMPFIRE.canDisplay(recipe(4, ingredient)));
        assertFalse(VanillaStationPage.CAMPFIRE.canDisplay(recipe(5, ingredient)));

        var container = input(Role.CONTAINER);
        assertTrue(VanillaStationPage.BREWING.canDisplay(recipe(1, container, ingredient, fuel)));
        assertFalse(VanillaStationPage.BREWING.canDisplay(recipe(1, container, ingredient, ingredient)));
        assertFalse(VanillaStationPage.BREWING.canDisplay(recipe(1, container, container, ingredient)));
    }

    @Test
    void anvilReservesTheBaseAndAdditionSlotsBeforePlacingUnpositionedItems() {
        var left = new RecipeIngredient(List.of(RecipeItem.of("minecraft:iron_sword")), 1, 20, Role.INGREDIENT);
        var right = new RecipeIngredient(List.of(RecipeItem.of("minecraft:enchanted_book")), 1, 22, Role.INGREDIENT);
        var station = VanillaStationPage.ANVIL;
        var reversed = recipe(1, right, left);
        assertTrue(station.canDisplay(reversed));
        assertTrue(station.slots(reversed).containsAll(List.of(
                new RecipeSlotMap.Slot(false, 0, 22), new RecipeSlotMap.Slot(false, 1, 20))));
        var mixed = recipe(1, input(Role.INFO), input(Role.INGREDIENT), input(Role.FUEL), left);
        assertTrue(station.canDisplay(mixed));
        assertEquals(List.of(new RecipeSlotMap.Slot(false, 3, 20), new RecipeSlotMap.Slot(false, 1, 22),
                new RecipeSlotMap.Slot(true, 0, 24)), station.slots(mixed));
        assertFalse(station.canDisplay(recipe(1, right, left, input(Role.TOOL))));
    }

    @Test
    void catchesShapedItemsOutsideTheGridAndOverlappingAutoPlacements() {
        var item = RecipeItem.of("minecraft:apple");
        var outside = new RecipeIngredient(List.of(item), 1, 9, Role.INGREDIENT);
        var fixed = new RecipeIngredient(List.of(item), 1, 11, Role.INGREDIENT);
        assertFalse(VanillaStationPage.CRAFTING.canDisplay(recipe(1, outside)));
        assertFalse(VanillaStationPage.CRAFTING.canDisplay(recipe(1, fixed, input(Role.INGREDIENT))));
        var choices = new RecipeIngredient(List.of(item, RecipeItem.of("minecraft:melon")), 1, 10, Role.INGREDIENT);
        assertTrue(VanillaStationPage.CRAFTING.canDisplay(recipe(1, choices, fixed)));
    }

    @Test
    void configuredAndLegacyPagesUseTheSameCapacityDecision() {
        for (String page : List.of("crafting", "anvil", "smelting", "brewing")) {
            for (boolean legacy : List.of(false, true)) {
                DisplayRecipe single = stationRecipe(page, legacy, 1);
                assertEquals(page, RecipePresentation.nativePage(single));
                assertFalse(RecipePresentation.nativePageOverflows(single));
                DisplayRecipe twoResults = stationRecipe(page, legacy, 2);
                assertNull(RecipePresentation.nativePage(twoResults));
                assertTrue(RecipePresentation.nativePageOverflows(twoResults));
            }
        }
        DisplayRecipe chest = recipe(2, input(Role.INGREDIENT));
        assertNull(RecipePresentation.nativePage(chest));
        assertFalse(RecipePresentation.nativePageOverflows(chest));
    }

    private static DisplayRecipe stationRecipe(String page, boolean legacy, int results) {
        var base = recipe(results, input(Role.INGREDIENT));
        return new DisplayRecipe(legacy ? "minecraft_data:test" : "test:recipe",
                new RecipeWorkstation("minecraft:" + page, base.workstation().icon(), page),
                legacy ? RecipeLayout.defaults() : RecipeLayout.page(null, page), base.ingredients(),
                base.results(), List.of(), null, null);
    }

    private static RecipeIngredient input(Role role) {
        return new RecipeIngredient(List.of(RecipeItem.of("minecraft:apple")), 1, -1, role);
    }

    private static DisplayRecipe recipe(int resultCount, RecipeIngredient... ingredients) {
        var item = RecipeItem.of("minecraft:apple");
        return new DisplayRecipe("test:recipe", new RecipeWorkstation("test:station", item, "Station"),
                RecipeLayout.nativeUi(null), List.of(ingredients),
                java.util.Collections.nCopies(resultCount, new RecipeResult(item, 1, -1, null)),
                List.of(), null, null);
    }

    private static void assertSlot(BufferedImage image, int slot) {
        int x = 8 + 18 * (slot % 9);
        int y = 18 + 18 * (slot / 9);
        assertEquals(0xff373737, image.getRGB(x - 1, y + 8), "left edge of slot " + slot);
        assertEquals(0xffffffff, image.getRGB(x + 16, y + 8), "right edge of slot " + slot);
    }
}
