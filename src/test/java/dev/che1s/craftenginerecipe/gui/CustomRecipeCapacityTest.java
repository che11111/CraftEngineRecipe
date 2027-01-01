package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomRecipeCapacityTest {
    private static final RecipeItem STONE = RecipeItem.of("minecraft:stone");
    private static final RecipeWorkstation STATION = new RecipeWorkstation("test:station", STONE, "Station");

    @Test
    void reservesTheSharedSlotForTheTypeThatNeedsIt() {
        for (String pattern : List.of("X◀#######", "◀X#######", "X▶#######", "▶X#######")) {
            var recipe = recipe(layout(pattern), List.of(input(-1)), List.of(output(-1)));
            assertTrue(CustomRecipeCapacity.fits(recipe));
            var pages = RecipeSlotMap.chestPages(recipe);
            assertEquals(1, pages.size());
            assertEquals(2, pages.getFirst().size());
            var typed = pages.getFirst().stream().filter(p -> pattern.charAt(p.slot()) != 'X').findFirst().orElseThrow();
            assertEquals(pattern.charAt(typed.slot()) == '▶', typed.result());
        }
        var layout = layout("◀◀X▶#####");
        assertFalse(CustomRecipeCapacity.fits(recipe(layout, List.of(input(-1)), outputs(3))));
        assertFalse(CustomRecipeCapacity.fits(recipe(layout, inputs(4), List.of())));
        assertTrue(CustomRecipeCapacity.fits(recipe(layout, inputs(2), outputs(2))));
    }

    @Test
    void fixedDecorationAndNavigationConsumeOnlyTheirOwnCells() {
        // '#' may be explicitly bound to an icon by a modern YAML recipe.
        var layout = RecipeLayout.patterned(List.of("T◀X▶IPRN#"), null);
        var note = new RecipeIngredient(List.of(STONE), 1, 8, RecipeIngredient.Role.INFO);
        var recipe = recipe(layout, List.of(note, input(-1)), outputs(2));
        assertTrue(CustomRecipeCapacity.fits(recipe));
        assertEquals(4, RecipeSlotMap.chestPages(recipe).getFirst().size());
        var occupyingShared = new RecipeIngredient(List.of(STONE), 1, 2, RecipeIngredient.Role.INFO);
        assertFalse(CustomRecipeCapacity.fits(recipe(layout, List.of(occupyingShared, input(-1)), outputs(2))));
        assertFalse(CustomRecipeCapacity.fits(recipe(layout("    #####"), List.of(), outputs(1))));
        assertTrue(CustomRecipeCapacity.fits(recipe(layout("    #####"), List.of(note), List.of(output(4)))));
    }

    @Test
    void unpatternedLayoutReservesTheLargeWorkstationAndControls() {
        var large = new RecipeWorkstation("test:station", STONE, "Station", null, STONE);
        var layout = new RecipeLayout(2, null, 0, 2, 3, 4, 5);
        var recipe = new DisplayRecipe("test:recipe", large, layout, inputs(9), outputs(1), List.of(), null, null);
        assertTrue(CustomRecipeCapacity.fits(recipe));
        var pages = RecipeSlotMap.chestPages(recipe);
        assertEquals(1, pages.size());
        assertEquals(10, pages.getFirst().size());
        assertTrue(pages.getFirst().stream().noneMatch(slot -> List.of(0, 1, 2, 3, 4, 5, 9, 10).contains(slot.slot())));
        assertFalse(CustomRecipeCapacity.fits(new DisplayRecipe("test:recipe", large, layout,
                inputs(10), outputs(1), List.of(), null, null)));
        assertFalse(CustomRecipeCapacity.fits(new DisplayRecipe("test:recipe", large, layout,
                List.of(input(1)), List.of(), List.of(), null, null)));
    }

    @Test
    void alternativesAndStackAmountsEachOccupyOneSlot() {
        var ingredient = new RecipeIngredient(List.of(STONE, RecipeItem.of("minecraft:dirt")), 64, -1,
                RecipeIngredient.Role.INGREDIENT);
        assertTrue(CustomRecipeCapacity.fits(recipe(layout("◀▶#######"), List.of(ingredient), outputs(1))));
        assertFalse(CustomRecipeCapacity.fits(recipe(layout("◀▶#######"), List.of(ingredient, ingredient), outputs(1))));
    }

    private static RecipeLayout layout(String pattern) {
        return new RecipeLayout(1, null, -1, -1, -1, -1, -1, List.of(pattern), false);
    }

    private static RecipeIngredient input(int slot) {
        return new RecipeIngredient(List.of(STONE), 1, slot, RecipeIngredient.Role.INGREDIENT);
    }

    private static RecipeResult output(int slot) {
        return new RecipeResult(STONE, 64, slot, null);
    }

    private static List<RecipeIngredient> inputs(int count) {
        return Collections.nCopies(count, input(-1));
    }

    private static List<RecipeResult> outputs(int count) {
        return Collections.nCopies(count, output(-1));
    }

    private static DisplayRecipe recipe(RecipeLayout layout, List<RecipeIngredient> inputs, List<RecipeResult> outputs) {
        return new DisplayRecipe("test:recipe", STATION, layout, inputs, outputs, List.of(), null, null);
    }
}
