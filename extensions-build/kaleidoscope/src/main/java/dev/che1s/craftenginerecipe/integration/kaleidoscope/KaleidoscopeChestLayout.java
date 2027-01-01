package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** 将已保存配方的槽位和标题映射到各工作站的标准界面。 */
final class KaleidoscopeChestLayout {
    private static final Grid EXPORT_GRID = new Grid(
            List.of(5, 6, 7, 8, 14, 15, 16, 17, 23, 24, 25, 26),
            List.of(41, 42, 43, 44, 50, 51, 52, 53));
    private static final Map<String, Station> STATIONS = Map.of(
            "kc:pot", new Station("cer_kc_gui:standard_pot_gui",
                    new Grid(List.of(3, 4, 5, 12, 13, 14), List.of(7))),
            "kc:stockpot", new Station("cer_kc_gui:standard_stockpot_gui",
                    new Grid(List.of(2, 3, 4, 5, 11, 12, 13, 14), List.of(7))),
            "kc:chopping_board", new Station("cer_kc_gui:standard_chopping_board_gui",
                    new Grid(List.of(13, 14), List.of(16))),
            "kc:teapot", new Station("cer_kc_gui:standard_teapot_gui",
                    new Grid(List.of(4, 5), List.of(7))),
            "kc:steamer", new Station("cer_kc_gui:standard_steamer_full_lid",
                    new Grid(List.of(14), List.of(16))),
            "kc:shawarma", new Station("cer_kc_gui:standard_shawarma_spit_gui",
                    new Grid(List.of(12), List.of(14, 15, 23, 24))),
            "kc:millstone", new Station("cer_kc_gui:standard_millstone_gui",
                    new Grid(List.of(13), List.of(15, 16, 24, 25))));

    private KaleidoscopeChestLayout() {
    }

    private record Station(String image, Grid grid) {}

    static String backgroundImage(String workstationId) {
        Station station = workstationId == null ? null : STATIONS.get(workstationId);
        return station == null ? null : station.image();
    }

    static List<String> exportPattern() {
        return EXPORT_GRID.pattern('A', 'B');
    }

    static ChestPresentation present(DisplayRecipe recipe) {
        Station station = STATIONS.get(recipe.workstation().id());
        RecipeLayout layout = recipe.layout();
        if (station == null || !recipe.id().startsWith("kc:") || layout.rows() != 6
                || layout.nativeUi() || layout.page() != null || layout.workstationSlot() >= 0
                || layout.informationSlot() >= 0 || layout.previousSlot() >= 0
                || layout.backSlot() >= 0 || layout.nextSlot() >= 0) return null;

        List<RecipeIngredient> materials = recipe.ingredients().stream()
                .filter(i -> !KaleidoscopeRecipeSource.isInformationIngredient(recipe.id(), i)).toList();
        Grid grid = station.grid();
        if (!EXPORT_GRID.matches(recipe, materials) && !grid.matches(recipe, materials)) return null;

        String image = station.image();
        String currentTag = "<image:" + image + ">";
        String aliasTag = currentTag.replace("cer_kc_gui:standard_", "cer_kc_gui:");
        if (customTitle(layout.title(), aliasTag, currentTag)
                || layout.titleTranslations() != null && layout.titleTranslations().translations().values().stream()
                    .anyMatch(title -> customTitle(title, aliasTag, currentTag))) return null;

        boolean pageInputs = materials.size() > grid.inputs.size();
        boolean pageResults = recipe.results().size() > grid.outputs.size();
        boolean paginated = pageInputs || pageResults;
        // 每页重复显示固定内容，只有超出布局容量的角色才使用对应类型的自动槽位。
        List<RecipeIngredient> inputs = new ArrayList<>();
        int materialIndex = 0;
        for (RecipeIngredient item : recipe.ingredients()) {
            if (KaleidoscopeRecipeSource.isInformationIngredient(recipe.id(), item)) {
                inputs.add(item);
            } else {
                int slot = pageInputs ? -1 : grid.inputs.get(materialIndex);
                inputs.add(new RecipeIngredient(item.choices(), item.amount(), slot, item.role(), item.query()));
                materialIndex++;
            }
        }
        List<RecipeResult> outputs = new ArrayList<>();
        for (RecipeResult item : recipe.results()) {
            int slot = pageResults ? -1 : grid.outputs.get(outputs.size());
            outputs.add(new RecipeResult(item.item(), item.amount(), slot, item.note(), item.viewerLore(), item.query()));
        }
        var displayLayout = new RecipeLayout(6, layout.title(), -1, -1, paginated ? 45 : -1, -1,
                paginated ? 53 : -1, grid.pattern(RecipeLayout.INGREDIENT_MARKER, RecipeLayout.RESULT_MARKER),
                false, null, layout.titleTranslations());
        var display = new DisplayRecipe(recipe.id(), recipe.workstation(), displayLayout, inputs, outputs,
                recipe.description(), recipe.permission(), recipe.visibility());
        return new ChestPresentation(display, image);
    }

    private static boolean customTitle(String title, String oldTag, String newTag) {
        return title != null && (title.startsWith(RecipeLayout.JSON_TITLE_PREFIX)
                || title.replace(oldTag, "").replace(newTag, "").contains("<image:"));
    }

    private record Grid(List<Integer> inputs, List<Integer> outputs) {
        List<String> pattern(char inputMarker, char outputMarker) {
            char[] cells = new char[54];
            Arrays.fill(cells, ' ');
            for (int slot : inputs) cells[slot] = inputMarker;
            for (int slot : outputs) cells[slot] = outputMarker;
            List<String> rows = new ArrayList<>(6);
            for (int offset = 0; offset < 54; offset += 9) rows.add(new String(cells, offset, 9));
            return List.copyOf(rows);
        }

        boolean matches(DisplayRecipe recipe, List<RecipeIngredient> materials) {
            for (int index = 0; index < materials.size(); index++) {
                if (!matchesSlot(inputs, index, materials.get(index).slot())) return false;
            }
            for (int index = 0; index < recipe.results().size(); index++) {
                if (!matchesSlot(outputs, index, recipe.results().get(index).slot())) return false;
            }
            for (int slot = 0; slot < 54; slot++) {
                char symbol = recipe.layout().symbolAt(slot);
                if (symbol == ' ' || symbol == '#' || inputs.contains(slot) || outputs.contains(slot)
                        || slot == KaleidoscopeRecipeSource.INFORMATION_SLOT_LEFT
                        || slot == KaleidoscopeRecipeSource.INFORMATION_SLOT_RIGHT) continue;
                return false;
            }
            return true;
        }

        private static boolean matchesSlot(List<Integer> slots, int index, int slot) {
            return slot < 0 || index < slots.size() && slots.get(index) == slot;
        }
    }
}
