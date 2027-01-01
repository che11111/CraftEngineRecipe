package dev.che1s.craftenginerecipe.gui;

import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;

import java.util.function.BiConsumer;

/** 应用工作站主题后，选择与槽位布局匹配的贴图。 */
public final class ChestPageResolver {
    private ChestPageResolver() {}

    public static ChestPresentation resolve(DisplayRecipe source, ChestPresentation theme,
                                            BiConsumer<DisplayRecipe, DefaultRecipePage> overflow) {
        DisplayRecipe view = theme == null ? source : theme.recipe();
        RecipeLayout layout = view.layout();
        DefaultRecipePage preset = DefaultRecipePage.fromLayout(layout);
        if (theme == null && layout.automatic()) {
            return standard(view, DefaultRecipePage.select(view));
        }
        if (theme == null && preset != null && preset.fits(view)) return standard(view, preset);
        if ((preset == null || preset.fits(view)) && CustomRecipeCapacity.fits(view)) return theme;
        return fallback(view, overflow);
    }

    public static ChestPresentation fallback(DisplayRecipe recipe, BiConsumer<DisplayRecipe, DefaultRecipePage> overflow) {
        DefaultRecipePage page = DefaultRecipePage.select(recipe);
        overflow.accept(recipe, page);
        return standard(recipe, page);
    }

    private static ChestPresentation standard(DisplayRecipe recipe, DefaultRecipePage page) {
        return new ChestPresentation(page.apply(recipe), page.background());
    }
}
