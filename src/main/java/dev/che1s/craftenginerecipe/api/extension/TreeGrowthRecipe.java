package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;

import java.util.ArrayList;
import java.util.List;

/** Shared presentation for planted saplings. Soil is a condition and outputs describe the grown tree. */
public final class TreeGrowthRecipe {
    public static final String STATION_ID = "minecraft:tree_growth";
    private static final List<Integer> RESULT_SLOTS = List.of(5, 6, 14, 15);

    private TreeGrowthRecipe() {}

    public static DisplayRecipe create(SourceContext context, String recipeId, RecipeItem sapling, int saplingCount,
                                       List<RecipeItem> soils, List<RecipeItem> products, List<String> notes) {
        if (products.isEmpty() || products.size() > RESULT_SLOTS.size()) {
            throw new IllegalArgumentException("A tree growth page must have one to four output types: " + recipeId);
        }
        SourceText text = context.text("cultivation");
        String title = text.deferred("tree.station", "Vanilla·Trees");
        RecipeWorkstation station = new RecipeWorkstation(STATION_ID, RecipeItem.of("minecraft:oak_sapling"), title);
        List<RecipeIngredient> ingredients = new ArrayList<>();
        ingredients.add(new RecipeIngredient(List.of(named(context, sapling)), saplingCount, 1, RecipeIngredient.Role.INGREDIENT));
        if (!soils.isEmpty()) {
            ingredients.add(new RecipeIngredient(soils.stream().map(item -> named(context, item)).toList(),
                    1, 3, RecipeIngredient.Role.INFO));
        }
        List<RecipeResult> results = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            results.add(new RecipeResult(named(context, products.get(i)), 1, RESULT_SLOTS.get(i), null));
        }
        List<String> description = new ArrayList<>(notes);
        description.add(text.deferred("tree.outputs", "Icons show the blocks a tree can grow. Their quantities vary with its shape."));
        return new DisplayRecipe(recipeId, station, new RecipeLayout(6, title, -1, -1, -1, -1, -1),
                ingredients, results, description, null, null);
    }

    private static RecipeItem named(SourceContext context, RecipeItem item) {
        if (!item.localizedNames().isEmpty() || item.name() != null) return item;
        var names = context.localizedItemNames(item.id());
        String name = names.get("en_US");
        if (name == null) name = context.itemDisplayName().apply(item.id());
        return new RecipeItem(item.provider(), item.id(), item.icon(), name, item.lore(), names, item.localizedLore());
    }
}
