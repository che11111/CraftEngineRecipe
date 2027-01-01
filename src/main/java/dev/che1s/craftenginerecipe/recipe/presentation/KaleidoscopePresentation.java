package dev.che1s.craftenginerecipe.recipe.presentation;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;

import java.util.ArrayList;
import java.util.List;

/** 与可选 Kaleidoscope 来源扩展共享的核心渲染规则。 */
public final class KaleidoscopePresentation {
    public static final String INFORMATION_PROVIDER = "cer";
    public static final String INFORMATION_ITEM_MODEL = "cer_kc_gui:note";
    public static final int INFORMATION_SLOT_LEFT = 33;
    public static final int INFORMATION_SLOT_RIGHT = 34;

    private KaleidoscopePresentation() {
    }

    public static boolean isInformationIngredient(String recipeId, RecipeIngredient ingredient) {
        if (recipeId == null || !recipeId.startsWith("kc:")
                || ingredient == null || ingredient.role() != RecipeIngredient.Role.INFO
                || ingredient.slot() != INFORMATION_SLOT_LEFT
                && ingredient.slot() != INFORMATION_SLOT_RIGHT
                || ingredient.choices().size() != 1) return false;
        RecipeItem item = ingredient.choices().getFirst();
        return item.provider().equals(INFORMATION_PROVIDER) && item.id().equals("minecraft:paper");
    }

    /** 仅在高汤锅模板的两个说明槽均为空时填入注意事项。 */
    public static DisplayRecipe withStockpotInformation(DisplayRecipe recipe) {
        var layout = recipe.layout();
        if (!recipe.id().startsWith("kc:fd-stockpot/") || !"kc:stockpot".equals(recipe.workstation().id())
                || recipe.description().isEmpty() || layout.rows() != 6 || layout.nativeUi()
                || layout.pattern().isEmpty() || layout.informationSlot() >= 0
                || layout.symbolAt(INFORMATION_SLOT_LEFT) != ' ' || layout.symbolAt(INFORMATION_SLOT_RIGHT) != ' ') {
            return recipe;
        }
        for (var ingredient : recipe.ingredients()) {
            if (isNoteSlot(ingredient.slot())) return recipe;
        }
        for (var result : recipe.results()) {
            if (isNoteSlot(result.slot())) return recipe;
        }
        for (int control : new int[]{layout.workstationSlot(), layout.previousSlot(), layout.backSlot(), layout.nextSlot()}) {
            if (isNoteSlot(control)) return recipe;
        }
        var ingredients = new ArrayList<>(recipe.ingredients());
        var marker = List.of(RecipeItem.of(INFORMATION_PROVIDER, "minecraft:paper"));
        for (int slot : List.of(INFORMATION_SLOT_LEFT, INFORMATION_SLOT_RIGHT)) {
            ingredients.add(new RecipeIngredient(marker, 1, slot, RecipeIngredient.Role.INFO));
        }
        return new DisplayRecipe(recipe.id(), recipe.workstation(), layout, ingredients, recipe.results(),
                recipe.description(), recipe.permission(), recipe.visibility());
    }

    private static boolean isNoteSlot(int slot) {
        return slot == INFORMATION_SLOT_LEFT || slot == INFORMATION_SLOT_RIGHT;
    }

    public static String itemNoteKey(String recipeId, RecipeIngredient.Role role) {
        if (recipeId == null || !recipeId.startsWith("kc:")) return null;
        return switch (role) {
            case CONTAINER -> "flex.container";
            case TOOL -> recipeId.startsWith("kc:chopping/") ? "chopping.knife_note" : null;
            case INFO -> {
                if (recipeId.startsWith("kc:flex/")) yield "flex.liquid_item";
                if (recipeId.startsWith("kc:teapot/")) yield "teapot.liquid";
                yield null;
            }
            default -> null;
        };
    }
}
