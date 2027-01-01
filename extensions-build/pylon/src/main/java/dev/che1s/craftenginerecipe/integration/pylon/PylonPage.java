package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The slot patterns are saved with the recipe so CER and CER Web use the same background. */
enum PylonPage {
    FLOW(22, 24, List.of(19), List.of(25)),
    EXCHANGE(22, 23, List.of(10, 28), List.of(16, 34)),
    GRID(18, 23, List.of(11, 12, 13, 20, 21, 22, 29, 30, 31), List.of(24, 25, 26, 33, 34, 35)),
    CRAFTING(19, 24, List.of(12, 13, 14, 21, 22, 23, 30, 31, 32), List.of(25)),
    SMELTERY(22, 23, List.of(19, 20), List.of(24, 25, 33, 34)),
    ASSEMBLY(22, 23, List.of(10, 11, 19, 20, 28, 29), List.of(15, 16, 24, 25, 33, 34)),
    MILLING(21, 22, List.of(19), List.of(14, 15, 16, 23, 24, 25, 32, 33, 34)),
    ALTAR(18, 25, List.of(11, 12, 13, 22, 31, 30, 29, 20, 21), List.of(26));

    private final List<Integer> inputs;
    private final List<Integer> outputs;
    private final List<String> pattern;
    private final List<String> withoutInfo;
    private final String background;

    PylonPage(int station, int info, List<Integer> inputs, List<Integer> outputs) {
        this.inputs = inputs;
        this.outputs = outputs;
        char[] cells = new char[54];
        Arrays.fill(cells, '#');
        inputs.forEach(slot -> cells[slot] = RecipeLayout.INGREDIENT_MARKER);
        outputs.forEach(slot -> cells[slot] = RecipeLayout.RESULT_MARKER);
        cells[station] = 'T';
        cells[info] = 'I';
        this.pattern = java.util.stream.IntStream.range(0, 6)
                .mapToObj(row -> new String(cells, row * 9, 9)).toList();
        this.withoutInfo = pattern.stream().map(row -> row.replace('I', '#')).toList();
        this.background = "cer_pylon_gui:" + name().toLowerCase(Locale.ROOT);
    }

    static PylonPage select(String type, int inputs, int outputs) {
        PylonPage preferred = switch (type) {
            case "crafting_shaped", "crafting_shapeless" -> CRAFTING;
            case "mixing_pot", "condensation_separator" -> GRID;
            case "smeltery" -> SMELTERY;
            case "assembling" -> ASSEMBLY;
            case "shimmer_altar" -> ALTAR;
            case "grindstone" -> MILLING;
            case "heat_exchanger", "kiln" -> EXCHANGE;
            default -> FLOW;
        };
        if (preferred.fits(inputs, outputs)) return preferred;
        if (EXCHANGE.fits(inputs, outputs)) return EXCHANGE;
        return GRID;
    }

    private boolean fits(int inputCount, int outputCount) {
        return inputCount <= inputs.size() && outputCount <= outputs.size();
    }

    RecipeLayout layout(String title, boolean hasDescription) {
        return RecipeLayout.patterned(hasDescription ? pattern : withoutInfo, title);
    }

    int inputSlot(int index) { return index < inputs.size() ? inputs.get(index) : -1; }
    int outputSlot(int index) { return index < outputs.size() ? outputs.get(index) : -1; }

    static ChestPresentation presentation(DisplayRecipe recipe) {
        if (!recipe.workstation().id().startsWith("pylon:")) return null;
        for (var page : values()) {
            if (page.pattern.equals(recipe.layout().pattern()) || page.withoutInfo.equals(recipe.layout().pattern()))
                return new ChestPresentation(recipe, page.background, DefaultRecipePage.INFORMATION_ITEM_MODEL);
        }
        return null;
    }
}
