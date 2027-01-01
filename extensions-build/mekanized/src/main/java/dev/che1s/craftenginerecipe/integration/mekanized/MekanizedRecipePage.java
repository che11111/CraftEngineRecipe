package dev.che1s.craftenginerecipe.integration.mekanized;

import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;

import java.util.ArrayList;
import java.util.Locale;

/** A read-only machine diagram selected from the number of independent inputs and outputs. */
final class MekanizedRecipePage {
    // Coordinates in the originally exported YAML. Only move these slots when applying a machine skin.
    private static final int[] SOURCE_INPUTS = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    private static final int[] SOURCE_OUTPUTS = {24, 25, 26, 33, 34, 35, 42, 43};
    private static final int[][] INPUTS = {{}, {29}, {20, 38}, {20, 29, 38}};
    private static final int[][] OUTPUTS = {{}, {33}, {24, 42}};

    private MekanizedRecipePage() {}

    static int sourceInputSlot(int index) { return index < SOURCE_INPUTS.length ? SOURCE_INPUTS[index] : -1; }
    static int sourceOutputSlot(int index) { return index < SOURCE_OUTPUTS.length ? SOURCE_OUTPUTS[index] : -1; }

    static ChestPresentation presentation(DisplayRecipe source) {
        RecipeLayout layout = source.layout();
        if (!source.id().startsWith("mekanized:") || !source.workstation().id().startsWith("mekanized:")
                || layout.rows() != 6 || layout.nativeUi() || layout.page() != null || layout.automatic()
                || layout.workstationSlot() != 4 || source.workstation().displayIcon() != null
                || layout.informationSlot() >= 0 || layout.backSlot() >= 0 || layout.previousSlot() >= 0
                || layout.nextSlot() >= 0 || graphicTitle(layout.title()) || layout.titleTranslations() != null
                && layout.titleTranslations().translations().values().stream().anyMatch(MekanizedRecipePage::graphicTitle))
            return null;

        int inputs = source.ingredients().size();
        int outputs = source.results().size();
        for (int i = 0; i < inputs; i++) if (source.ingredients().get(i).slot() != sourceInputSlot(i)) return null;
        for (int i = 0; i < outputs; i++) if (source.results().get(i).slot() != sourceOutputSlot(i)) return null;
        if (inputs == 0 || outputs == 0 || inputs >= INPUTS.length || outputs >= OUTPUTS.length) {
            var generic = DefaultRecipePage.select(source);
            return new ChestPresentation(generic.apply(source), generic.background());
        }

        var ingredients = new ArrayList<RecipeIngredient>(inputs);
        for (int i = 0; i < inputs; i++) {
            var entry = source.ingredients().get(i);
            ingredients.add(new RecipeIngredient(entry.choices(), entry.amount(), INPUTS[inputs][i], entry.role(), entry.query()));
        }
        var results = new ArrayList<RecipeResult>(outputs);
        for (int i = 0; i < outputs; i++) {
            var entry = source.results().get(i);
            results.add(new RecipeResult(entry.item(), entry.amount(), OUTPUTS[outputs][i], entry.note(),
                    entry.viewerLore(), entry.query()));
        }
        // Each machine uses fixed slots within this grid. CER supplies its transparent information
        // item at the center arrow, with the same tooltip in both the chest and web renderers.
        var page = DefaultRecipePage.GRID_3X3_3X3.layout(layout.title(), layout.titleTranslations(),
                !source.description().isEmpty());
        var view = new DisplayRecipe(source.id(), source.workstation(), page, ingredients, results,
                source.description(), source.permission(), source.visibility());
        return new ChestPresentation(view, "cer_mekanized:recipe_machine_" + inputs + "x" + outputs);
    }

    private static boolean graphicTitle(String title) {
        if (title == null) return false;
        String lower = title.toLowerCase(Locale.ROOT);
        return lower.startsWith(RecipeLayout.JSON_TITLE_PREFIX) || lower.contains("<image:") || lower.contains("<shift:");
    }
}
