package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class KaleidoscopeChestLayoutTest {
    private static final RecipeItem APPLE = RecipeItem.of("minecraft:apple");
    private static final RecipeLayout EXPORTED = RecipeLayout.patterned(KaleidoscopeChestLayout.exportPattern(), null);
    private static final List<String> EMPTY = java.util.Collections.nCopies(6, "         ");

    @Test
    void usesStandardGridsForAllSevenStationsAndKeepsQueryPolicies() {
        var standard = Map.of(
                "pot", List.of(3, 7), "stockpot", List.of(2, 7), "chopping_board", List.of(13, 16),
                "steamer", List.of(14, 16), "teapot", List.of(4, 7), "shawarma", List.of(12, 14),
                "millstone", List.of(13, 15));
        for (var station : standard.entrySet()) {
            DisplayRecipe source = recipe(station.getKey(), EXPORTED, List.of(input(5)), List.of(result(41)));
            var themed = KaleidoscopeChestLayout.present(source);
            var display = themed.recipe();
            String image = KaleidoscopeRecipeSource.backgroundImage(source.workstation().id());
            var slots = station.getValue();
            assertEquals(image, themed.background());
            assertEquals(slots, List.of(display.ingredients().getFirst().slot(), display.results().getFirst().slot()));
            assertEquals(source.ingredients().getFirst().query(), display.ingredients().getFirst().query());
            assertEquals(source.results().getFirst().query(), display.results().getFirst().query());
            assertSame(source.results().getFirst().viewerLore(), display.results().getFirst().viewerLore());
            assertEquals("chance", display.results().getFirst().note());
            assertEquals(5, source.ingredients().getFirst().slot());
            assertEquals(41, source.results().getFirst().slot());
        }
    }

    @Test
    void remapsAnExistingStockpotProjectionWithContainerAndFixedNotePanels() {
        var materials = new ArrayList<RecipeIngredient>();
        for (int slot : List.of(5, 6, 7, 8, 14, 15)) materials.add(input(slot));
        materials.add(new RecipeIngredient(List.of(APPLE), 1, 16, RecipeIngredient.Role.CONTAINER));
        for (int slot : List.of(33, 34)) {
            materials.add(new RecipeIngredient(List.of(RecipeItem.of("cer", "minecraft:paper")),
                    1, slot, RecipeIngredient.Role.INFO));
        }
        String title = "<image:cer_kc_gui:stockpot_gui>Pot";
        var layout = new RecipeLayout(6, title, -1, -1, -1, -1, -1,
                List.of("     ABCD","     EFG ","         ","         ","     H   ","         "),
                false, null, LocalizedText.of(Map.of("en_US", title, "zh_CN", "高汤锅")));
        var source = recipe("stockpot", layout, materials, List.of(result(41)));
        var projection = new DisplayRecipe("kc:fd-stockpot/example", source.workstation(), source.layout(),
                source.ingredients(), source.results(), List.of("description"), "read.example", viewer -> true);
        var display = KaleidoscopeChestLayout.present(projection).recipe();
        assertEquals(List.of(2, 3, 4, 5, 11, 12, 13, 33, 34),
                display.ingredients().stream().map(RecipeIngredient::slot).toList());
        assertEquals(RecipeIngredient.Role.CONTAINER, display.ingredients().get(6).role());
        assertSame(layout.titleTranslations(), display.layout().titleTranslations());
        assertEquals(title, display.layout().localizedTitle("en_US"));
        assertEquals("高汤锅", display.layout().localizedTitle("zh_CN"));
        assertEquals(display.layout().title(), display.layout().localizedTitle("en_US"));
        assertEquals(projection.description(), display.description());
        assertEquals(projection.permission(), display.permission());
        assertSame(projection.visibility(), display.visibility());
    }

    @Test
    void allChoppingProductsCanPageThroughTheSingleOutputAndKeepTheKnifeVisible() {
        var knife = new RecipeIngredient(List.of(APPLE), 1, 6, RecipeIngredient.Role.TOOL);
        var source = recipe("chopping_board", EXPORTED, List.of(input(5), knife), List.of(result(41), result(42)));
        var display = KaleidoscopeChestLayout.present(source).recipe();
        assertEquals(List.of(13, 14), display.ingredients().stream().map(RecipeIngredient::slot).toList());
        assertEquals(List.of(-1, -1), display.results().stream().map(RecipeResult::slot).toList());
        assertEquals(RecipeLayout.RESULT_MARKER, display.layout().symbolAt(16));
        assertEquals(45, display.layout().previousSlot());
        assertEquals(53, display.layout().nextSlot());
    }

    @Test
    void leavesCustomSlotsAndExplicitThirdPartyImagesToTheRecipeAuthor() {
        assertNull(KaleidoscopeChestLayout.present(recipe("pot", EXPORTED,
                List.of(input(1)), List.of(result(41)))));
        var custom = new RecipeLayout(6, null, -1, -1, -1, -1, -1, EMPTY,
                false, null, LocalizedText.plain("<image:pack:custom>Pot"));
        assertNull(KaleidoscopeChestLayout.present(recipe("pot", custom,
                List.of(input(5)), List.of(result(41)))));
    }

    private static RecipeIngredient input(int slot) {
        return new RecipeIngredient(List.of(APPLE), 3, slot, RecipeIngredient.Role.INGREDIENT, QueryPolicy.NONE);
    }

    private static RecipeResult result(int slot) {
        return new RecipeResult(APPLE, 2, slot, "chance", viewer -> List.of(), QueryPolicy.NONE);
    }

    private static DisplayRecipe recipe(String station, RecipeLayout layout, List<RecipeIngredient> inputs,
                                        List<RecipeResult> outputs) {
        return new DisplayRecipe("kc:test/" + station, new RecipeWorkstation("kc:" + station, APPLE, station),
                layout, inputs, outputs, List.of(), null, null);
    }
}
