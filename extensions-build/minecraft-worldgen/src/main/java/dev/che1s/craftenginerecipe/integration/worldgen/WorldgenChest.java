package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;

import java.util.ArrayList;
import java.util.List;

final class WorldgenChest {
    static final int BLOCK_SLOT = 6;
    static final int TOOL_SLOT = 24;
    static final List<Integer> DROP_SLOTS = List.of(42, 43, 51, 52);
    private static final String BACKGROUND = "cer_minecraft_worldgen_gui:recipe_world";

    private WorldgenChest() {
    }

    static RecipeLayout layout(String title) {
        return new RecipeLayout(6, title, -1, -1, -1, -1, -1);
    }

    static ChestPresentation present(DisplayRecipe recipe, String source) {
        return present(recipe, source, BACKGROUND);
    }

    static ChestPresentation present(DisplayRecipe recipe, String source, String background) {
        RecipeLayout layout = recipe.layout();
        if (!MinecraftWorldgenProvider.STATION.equals(recipe.workstation().id())
                || !recipe.id().startsWith(source + ":")
                || layout.rows() != 6 || layout.nativeUi() || layout.page() != null
                || layout.workstationSlot() >= 0 || layout.informationSlot() >= 0
                || layout.previousSlot() >= 0 || layout.backSlot() >= 0 || layout.nextSlot() >= 0
                || customTitle(layout.title()) || layout.titleTranslations() != null
                    && layout.titleTranslations().translations().values().stream().anyMatch(WorldgenChest::customTitle)
                || recipe.ingredients().stream().anyMatch(item -> item.slot() != BLOCK_SLOT && item.slot() != TOOL_SLOT)
                || !matchesOutputSlots(recipe)) {
            return null;
        }
        List<RecipeIngredient> items = new ArrayList<>(recipe.ingredients());
        if (!recipe.description().isEmpty()) {
            // 地形图覆盖前五行和前五列的交叉区域。
            RecipeItem panel = RecipeItem.of("cer_api", "note")
                    .withName("<!i><lang:selectWorld.world>").withLore(recipe.description());
            for (int row = 0; row < 5; row++) {
                for (int column = 0; column < 5; column++) {
                    items.add(new RecipeIngredient(List.of(panel), 1, row * 9 + column, RecipeIngredient.Role.INFO));
                }
            }
        }
        DisplayRecipe display = new DisplayRecipe(recipe.id(), recipe.workstation(), layout, items,
                recipe.results(), List.of(), recipe.permission(), recipe.visibility());
        return new ChestPresentation(display, background);
    }

    private static boolean matchesOutputSlots(DisplayRecipe recipe) {
        // 仅展示生成位置的页面会在上方槽位显示可找到的方块。
        if (recipe.results().size() == 1 && recipe.results().getFirst().slot() == BLOCK_SLOT) return true;
        return recipe.results().stream().allMatch(item -> DROP_SLOTS.contains(item.slot()));
    }

    private static boolean customTitle(String title) {
        return title != null && (title.startsWith(RecipeLayout.JSON_TITLE_PREFIX) || title.contains("<image:"));
    }
}
