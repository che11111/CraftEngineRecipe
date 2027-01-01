package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeLayout;

import java.util.HashSet;
import java.util.Set;

/** 只计算当前箱子页面可同时显示的内容，不把纹理留白算作图案槽位。 */
final class CustomRecipeCapacity {
    private CustomRecipeCapacity() {}

    static boolean fits(DisplayRecipe recipe) {
        Set<Integer> occupied = reservedSlots(recipe);
        int inputs = 0;
        int outputs = 0;
        for (var ingredient : recipe.ingredients()) {
            if (ingredient.slot() < 0) inputs++;
            else if (!occupied.add(ingredient.slot())) return false;
        }
        for (var result : recipe.results()) {
            if (result.slot() < 0) outputs++;
            else if (!occupied.add(result.slot())) return false;
        }
        Slots available = availableSlots(recipe.layout(), occupied);
        return available.neededSharedInputs(inputs) + available.neededSharedOutputs(outputs) <= available.shared();
    }

    static Set<Integer> reservedSlots(DisplayRecipe recipe) {
        RecipeLayout layout = recipe.layout();
        Set<Integer> reserved = new HashSet<>();
        for (int slot : new int[]{layout.workstationSlot(), layout.informationSlot(), layout.previousSlot(),
                layout.backSlot(), layout.nextSlot()}) {
            if (slot >= 0) reserved.add(slot);
        }
        if (recipe.workstation().displayIcon() != null) {
            reserved.addAll(ChestRecipeRenderer.workstationAreaSlots(layout.workstationSlot(), layout.rows()));
        }
        return reserved;
    }

    static Slots availableSlots(RecipeLayout layout, Set<Integer> occupied) {
        if (layout.pattern().isEmpty()) return new Slots(0, 0, layout.rows() * 9 - occupied.size());
        int inputs = 0;
        int outputs = 0;
        int shared = 0;
        for (int slot = 0; slot < layout.rows() * 9; slot++) {
            if (occupied.contains(slot)) continue;
            switch (layout.symbolAt(slot)) {
                case RecipeLayout.INGREDIENT_MARKER -> inputs++;
                case RecipeLayout.RESULT_MARKER -> outputs++;
                case ' ', '#' -> { }
                default -> shared++;
            }
        }
        return new Slots(inputs, outputs, shared);
    }

    record Slots(int inputs, int outputs, int shared) {
        int neededSharedInputs(int pending) { return Math.max(0, pending - inputs); }
        int neededSharedOutputs(int pending) { return Math.max(0, pending - outputs); }
    }
}
