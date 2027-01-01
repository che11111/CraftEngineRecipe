package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;

import java.util.List;

/** 游戏内和导出的配方浏览器使用相同的槽位安排。 */
public final class RecipeSlotMap {
    private RecipeSlotMap() {}

    public record Slot(boolean result, int index, int slot) {}

    public record BrewingSlots(int reagent, int bottle, int fuel) {}

    public static BrewingSlots brewing(DisplayRecipe recipe) {
        int reagent = -1, bottle = -1, fuel = -1;
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            switch (recipe.ingredients().get(i).role()) {
                case INGREDIENT -> { if (reagent < 0) reagent = i; }
                case CONTAINER -> { if (bottle < 0) bottle = i; }
                case FUEL -> { if (fuel < 0) fuel = i; }
                default -> {}
            }
        }
        return new BrewingSlots(reagent, bottle, fuel);
    }

    public static List<List<Slot>> chestPages(DisplayRecipe recipe) {
        return ChestRecipeRenderer.plan(recipe).pages().stream()
                .map(
                        page ->
                                page.placements().stream()
                                        .map(p -> new Slot(p.output(), p.index(), p.slot()))
                                        .toList())
                .toList();
    }
}
