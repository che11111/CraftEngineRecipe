package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChestPageResolverTest {
    private static final RecipeItem ITEM = RecipeItem.of("minecraft:stone");

    @Test
    void customThemeOverflowsOnEitherSideWithoutChangingTheRecipe() {
        var layout = RecipeLayout.patterned(List.of("T◀◀###▶##"), "<image:test:custom>");
        for (int[] counts : List.of(new int[]{3, 1}, new int[]{2, 2})) {
            var recipe = recipe(layout, counts[0], counts[1]);
            var themed = new ChestPresentation(recipe, "test:custom", "test:custom_info");
            var warnings = new ArrayList<DisplayRecipe>();
            var fallback = ChestPageResolver.resolve(recipe, themed, (r,p) -> warnings.add(r));
            assertEquals(List.of(recipe), warnings);
            assertEquals(DefaultRecipePage.GRID_2X2_2X2.background(), fallback.background());
            assertNull(fallback.recipe().layout().title());
            assertNull(fallback.informationItemModel());
            assertEquals(counts[0] + counts[1], ChestRecipeRenderer.plan(fallback.recipe())
                    .pages().getFirst().placements().size());
            assertSame(layout, recipe.layout());
        }
        var valid = recipe(layout, 2, 1);
        assertNull(new ChestPresentation(valid, "test:custom").informationItemModel());
        var theme = new ChestPresentation(valid, "test:custom", "test:custom_info");
        assertSame(theme, ChestPageResolver.resolve(valid, theme, (r,p) -> fail()));
        assertEquals("test:custom_info", theme.informationItemModel());
    }

    @Test
    void autoPagesAndExplicitOverflowAreDistinctEvenWhenTheyChooseTheSameTemplate() {
        var template = DefaultRecipePage.GRID_6X6_1X1;
        var explicit = recipe(template.layout(null, null, false), 71, 1);
        var warnings = new ArrayList<DefaultRecipePage>();
        var fallback = ChestPageResolver.resolve(explicit, null, (r,p) -> warnings.add(p));
        assertEquals(List.of(template), warnings);
        assertEquals(2, ChestRecipeRenderer.plan(fallback.recipe()).pages().size());
        var generic = recipe(RecipeLayout.defaults(), 71, 1);
        assertEquals(template.background(), ChestPageResolver.resolve(generic, null, (r,p) -> fail()).background());
    }

    private static DisplayRecipe recipe(RecipeLayout layout, int inputs, int outputs) {
        return new DisplayRecipe("test:stone", new RecipeWorkstation("test:bench", ITEM, "Bench"), layout,
                Collections.nCopies(inputs, new RecipeIngredient(List.of(ITEM), 1, -1, RecipeIngredient.Role.INGREDIENT)),
                Collections.nCopies(outputs, new RecipeResult(ITEM, 1, -1, null)), List.of(), null, null);
    }
}
