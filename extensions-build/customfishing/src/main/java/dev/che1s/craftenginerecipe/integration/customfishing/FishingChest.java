package dev.che1s.craftenginerecipe.integration.customfishing;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;

import java.util.List;
import java.util.Map;

/** 按照六行钓鱼界面的槽位显示钓点、鱼竿和掉落物。 */
final class FishingChest {
    private static final String BACKGROUND = "cer_cf_gui:recipe_ocean_fishing";
    private static final int LOCATION_SLOT = 6;
    static final int ROD_SLOT = 24;
    static final List<Integer> DROP_SLOTS = List.of(42, 43, 51, 52);

    private FishingChest() {}

    static RecipeIngredient location(Map<String, ?> conditions) {
        RecipeItem item = RecipeItem.of("minecraft:map");
        boolean water = positive(conditions, "in-water");
        boolean lava = positive(conditions, "in-lava");
        boolean voidFishing = positive(conditions, "in-void");
        if (water && !lava && !voidFishing) {
            item = RecipeItem.of("minecraft:water_bucket").withName("<lang:block.minecraft.water>");
        } else if (lava && !water && !voidFishing) {
            item = RecipeItem.of("minecraft:lava_bucket").withName("<lang:block.minecraft.lava>");
        } else if (voidFishing && !water && !lava) {
            item = RecipeItem.of("minecraft:ender_eye").withName("<lang:biome.minecraft.the_void>");
        }
        return new RecipeIngredient(List.of(item), 1, LOCATION_SLOT, RecipeIngredient.Role.INFO);
    }

    private static boolean positive(Map<String, ?> conditions, String key) {
        return "true".equalsIgnoreCase(String.valueOf(conditions.get(key)));
    }

    static ChestPresentation present(DisplayRecipe recipe) {
        RecipeLayout layout = recipe.layout();
        if (!recipe.id().startsWith("customfishing:") || !recipe.workstation().id().equals("customfishing:fishing")
                || layout.rows() != 6 || layout.nativeUi() || layout.page() != null
                || layout.previousSlot() >= 0 || layout.backSlot() >= 0 || layout.nextSlot() >= 0
                || customTitle(layout.title()) || layout.titleTranslations() != null
                    && layout.titleTranslations().translations().values().stream().anyMatch(FishingChest::customTitle)) {
            return null;
        }
        if (layout.workstationSlot() == ROD_SLOT && layout.informationSlot() < 0
                && recipe.ingredients().size() == 1 && recipe.ingredients().getFirst().slot() == LOCATION_SLOT
                && recipe.ingredients().getFirst().role() == RecipeIngredient.Role.INFO
                && !recipe.results().isEmpty()
                && recipe.results().stream().allMatch(result -> DROP_SLOTS.contains(result.slot()))) {
            return new ChestPresentation(recipe, BACKGROUND);
        }

        return null;
    }

    private static boolean customTitle(String title) {
        return title != null && (title.startsWith(RecipeLayout.JSON_TITLE_PREFIX) || title.contains("<image:"));
    }
}
