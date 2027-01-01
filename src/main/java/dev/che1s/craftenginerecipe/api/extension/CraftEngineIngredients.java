package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.VanillaEnchantedBook;
import dev.che1s.craftenginerecipe.api.VanillaPotion;
import dev.che1s.craftenginerecipe.util.ItemBridge;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.core.item.recipe.*;
import net.momirealms.craftengine.core.item.recipe.result.CustomRecipeResult;
import net.momirealms.craftengine.core.util.Key;

import java.util.ArrayList;
import java.util.List;

/** CraftEngine 固定产物配方使用的物品标识和布局槽位。 */
public final class CraftEngineIngredients {
    private CraftEngineIngredients() {}

    private static final List<Integer> CRAFTING_SLOTS = List.of(10, 11, 12, 19, 20, 21, 28, 29, 30);

    public record Slot(int slot, Ingredient ingredient, RecipeIngredient.Role role) {}

    public static List<RecipeIngredient> read(Recipe recipe) {
        var out = new ArrayList<RecipeIngredient>();
        for (Slot binding : slots(recipe)) {
            // items() 包含 CraftEngine 实际接受的标识，也包括可替代的原版物品。
            var choices = binding.ingredient().items().stream()
                    .map(key -> choice(binding.ingredient(), key.key())).distinct().toList();
            if (!choices.isEmpty()) out.add(new RecipeIngredient(choices,
                    Math.max(1, binding.ingredient().count()), binding.slot(), binding.role()));
        }
        return List.copyOf(out);
    }

    private static RecipeItem choice(Ingredient ingredient, Key key) {
        String id = key.toString();
        if (ingredient.predicate() == null || !(VanillaPotion.isBottle(id) || VanillaEnchantedBook.MATERIAL.equals(id))) return RecipeItem.of(id);
        return variantItem(id, ingredient.applyPredicateLooks(Item.byId(key)));
    }

    /** 构建真实产物，提取由 CraftEngine 的配方产物组件指定的物品变体。 */
    public static RecipeItem resultItem(CustomRecipeResult result) {
        String id = result.item().id().toString();
        if (!(VanillaPotion.isBottle(id) || VanillaEnchantedBook.MATERIAL.equals(id))) return RecipeItem.of(id);
        return variantItem(id, result.buildItem(ItemBuildContext.empty()));
    }

    private static RecipeItem variantItem(String material, Item built) {
        var stack = ItemBridge.fromCeItem(built, null);
        String id = VanillaEnchantedBook.MATERIAL.equals(material) ? VanillaEnchantedBook.itemId(stack) : VanillaPotion.itemId(stack);
        return RecipeItem.of(id == null ? material : id);
    }

    public static List<Slot> slots(Recipe recipe) {
        var out = new ArrayList<Slot>();
        if (recipe instanceof CustomShapedRecipe shaped) {
            String[] pattern = shaped.pattern().pattern();
            int offsetY = (3 - Math.min(3, pattern.length)) / 2;
            for (int row = 0; row < pattern.length && row < 3; row++) {
                String line = pattern[row];
                int offsetX = (3 - Math.min(3, line.length())) / 2;
                for (int col = 0; col < line.length() && col < 3; col++) {
                    Ingredient ingredient = shaped.pattern().ingredients().get(line.charAt(col));
                    if (ingredient != null) out.add(new Slot(CRAFTING_SLOTS.get((row + offsetY) * 3 + col + offsetX),
                            ingredient, RecipeIngredient.Role.INGREDIENT));
                }
            }
        } else if (recipe instanceof CustomSmithingTransformRecipe smithing) {
            if (smithing.template() != null) out.add(new Slot(19, smithing.template(), RecipeIngredient.Role.INGREDIENT));
            out.add(new Slot(20, smithing.base(), RecipeIngredient.Role.INGREDIENT));
            if (smithing.addition() != null) out.add(new Slot(21, smithing.addition(), RecipeIngredient.Role.INGREDIENT));
        } else if (recipe instanceof CustomBrewingRecipe brewing) {
            out.add(new Slot(19, brewing.container(), RecipeIngredient.Role.CONTAINER));
            out.add(new Slot(20, brewing.ingredient(), RecipeIngredient.Role.INGREDIENT));
        } else {
            var ingredients = recipe.ingredientsInUse();
            for (int i = 0; i < ingredients.size(); i++) {
                int slot = recipe.type() == RecipeType.CRAFTING ? CRAFTING_SLOTS.get(i) : 19 + i;
                out.add(new Slot(slot, ingredients.get(i), RecipeIngredient.Role.INGREDIENT));
            }
        }
        return out;
    }
}
