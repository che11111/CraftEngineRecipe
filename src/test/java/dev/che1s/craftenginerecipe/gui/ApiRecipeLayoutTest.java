package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.internal.ApiRecipeCompiler;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApiRecipeLayoutTest {
    @Test
    void compilesRequiredAndOptionalFieldsIntoTheCerApiLayout() {
        ApiRecipe recipe = new ApiRecipe("tomato_soup",
                new ApiItem("minecraft:cauldron",
                        LocalizedText.of(Map.of("zh_CN", "炖锅", "en_US", "Pot")),
                        List.of(LocalizedText.of(Map.of("zh_CN", "工作站说明", "en_US", "Station lore")))),
                List.of(new ApiItem("garden:tomato",
                        LocalizedText.of(Map.of("zh_CN", "番茄", "en_US", "Tomato")),
                        List.of(LocalizedText.plain("新鲜")), 2)),
                List.of(new ApiItem("garden:soup",
                        LocalizedText.of(Map.of("zh_CN", "番茄汤", "en_US", "Tomato soup")),
                        List.of(LocalizedText.plain("热饮")), 4)),
                new ApiNote(LocalizedText.of(Map.of("zh_CN", "备注", "en_US", "Note")),
                        List.of(LocalizedText.of(Map.of("zh_CN", "小火慢炖", "en_US", "Simmer gently")))));

        DisplayRecipe chinese = ApiRecipeCompiler.compile("test_plugin", recipe, "zh_CN").display();
        assertEquals("cer_api:test_plugin/tomato_soup", chinese.id());
        assertTrue(chinese.layout().automatic());
        assertEquals(4, chinese.layout().workstationSlot());
        assertEquals(31, chinese.ingredients().getLast().slot());
        assertEquals(-1, chinese.layout().informationSlot());
        assertEquals(-1, chinese.layout().previousSlot());
        assertEquals(-1, chinese.layout().backSlot());
        assertEquals(-1, chinese.layout().nextSlot());
        assertEquals(DefaultRecipePage.GRID_2X2_2X2, DefaultRecipePage.fromLayout(chinese.layout()));
        assertEquals("炖锅", chinese.workstation().name());
        assertEquals("工作站说明", chinese.workstation().icon().lore().getFirst());
        assertEquals("番茄", chinese.ingredients().getFirst().choices().getFirst().name());
        assertEquals(2, chinese.ingredients().getFirst().amount());
        assertEquals("番茄汤", chinese.results().getFirst().item().name());
        assertEquals(4, chinese.results().getFirst().amount());
        assertEquals(List.of("番茄汤"), chinese.results().stream()
                .map(result -> result.item().name()).toList());
        assertEquals("备注", chinese.ingredients().getLast().choices().getFirst().name());
        assertEquals("小火慢炖", chinese.ingredients().getLast().choices().getFirst().lore().getFirst());
        assertEquals("cer_api", chinese.ingredients().getLast().choices().getFirst().provider());
        assertEquals("note", chinese.ingredients().getLast().choices().getFirst().id());

        DisplayRecipe english = ApiRecipeCompiler.compile("test_plugin", recipe, "en_US").display();
        assertEquals("Pot", english.workstation().name());
        assertEquals("Tomato", english.ingredients().getFirst().choices().getFirst().name());
        assertEquals("Simmer gently", english.ingredients().getLast().choices().getFirst().lore().getFirst());
        assertEquals("cer_api_gui:recipe_default_2x2_2x2",
                DefaultRecipePage.fromLayout(english.layout()).background());
    }

    @Test
    void fixedRegionsPaginateIndependentlyAndKeepTheNoteOnEveryPage() {
        List<ApiItem> ingredients = new ArrayList<>();
        for (int i = 0; i < 17; i++) ingredients.add(new ApiItem("minecraft:stone"));
        List<ApiItem> results = new ArrayList<>();
        for (int i = 0; i < 17; i++) results.add(new ApiItem("minecraft:crafting_table"));
        ApiRecipe recipe = new ApiRecipe("many",
                new ApiItem("minecraft:crafting_table"),
                ingredients,
                results,
                new ApiNote(LocalizedText.plain("备注"), LocalizedText.plain("说明")));
        DisplayRecipe display = ApiRecipeCompiler.compile("test_plugin", recipe, "zh_CN").display();

        var plan = ChestRecipeRenderer.plan(display);
        assertEquals(2, plan.pages().size());
        var first = plan.pages().getFirst();
        var second = plan.pages().getLast();
        assertEquals(DefaultRecipePage.GRID_3X3_3X3, DefaultRecipePage.fromLayout(display.layout()));
        assertEquals(19, placement(first, false, 0).slot());
        assertEquals(39, placement(first, false, 8).slot());
        assertEquals(23, placement(first, true, 0).slot());
        assertEquals(43, placement(first, true, 8).slot());
        assertEquals(31, placement(first, false, 17).slot());
        assertEquals(19, placement(second, false, 9).slot());
        assertEquals(23, placement(second, true, 9).slot());
        assertEquals(31, placement(second, false, 17).slot());
        assertEquals(19, first.placements().size());
        assertEquals(17, second.placements().size());
    }

    @Test
    void explicitAndAutomaticLayoutsReserveTheActualArtworkSlots() {
        ApiItem item = new ApiItem("minecraft:stone");
        var example = new ApiRecipe("example", item, List.of(item), List.of(item),
                new ApiNote(LocalizedText.plain("Note"), List.of()));
        for (var page : DefaultRecipePage.values()) {
            var informationLayout = page.layout(null, null, true);
            assertEquals(page.noteSlot(), informationLayout.informationSlot());
            assertEquals('I', informationLayout.symbolAt(page.noteSlot()));

            var full = new ApiRecipe("full", item, java.util.Collections.nCopies(page.inputCapacity(), item),
                    java.util.Collections.nCopies(page.resultCapacity(), item), example.note()).withTemplate(page);
            var display = ApiRecipeCompiler.compile("test", full, "en_US").display();
            assertFalse(display.layout().automatic());
            assertEquals(page, DefaultRecipePage.fromLayout(display.layout()));
            assertEquals(page, DefaultRecipePage.select(display));
            var plan = ChestRecipeRenderer.plan(display);
            assertEquals(1, plan.pages().size());
            var placements = plan.pages().getFirst().placements();
            for (var placement : placements) {
                char expected = placement.output() ? RecipeLayout.RESULT_MARKER : RecipeLayout.INGREDIENT_MARKER;
                if (!placement.output() && placement.index() == page.inputCapacity()) {
                    assertEquals(page.noteSlot(), placement.slot());
                    assertEquals('#', display.layout().symbolAt(placement.slot()));
                } else assertEquals(expected, display.layout().symbolAt(placement.slot()));
            }
            assertEquals(page.inputCapacity() + page.resultCapacity() + 1,
                    placements.stream().map(ChestRecipeRenderer.Placement::slot).distinct().count());
        }

        RecipeLayout custom = RecipeLayout.patterned(List.of("TI#◀#▶###"), "Hand drawn");
        var display = ApiRecipeCompiler.compile("test", example.withLayout(custom), "en_US").display();
        var placements = ChestRecipeRenderer.plan(display).pages().getFirst();
        assertNull(DefaultRecipePage.fromLayout(display.layout()));
        assertEquals("Hand drawn", display.layout().title());
        assertEquals(1, placement(placements, false, 1).slot());
        assertEquals(3, placement(placements, false, 0).slot());
        assertEquals(5, placement(placements, true, 0).slot());
    }

    private static ChestRecipeRenderer.Placement placement(
            ChestRecipeRenderer.Page page, boolean output, int index) {
        return page.placements().stream()
                .filter(placement -> placement.output() == output && placement.index() == index)
                .findFirst()
                .orElseThrow();
    }
}
