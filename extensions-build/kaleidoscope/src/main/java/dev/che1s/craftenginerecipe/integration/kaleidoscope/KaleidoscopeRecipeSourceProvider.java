package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.plugin.Plugin;

/** Kaleidoscope Cookery 配方导入器的扩展入口。 */
public final class KaleidoscopeRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return "kaleidoscope";
    }

    @Override
    public String displayName() {
        return "Kaleidoscope Cookery";
    }

    @Override
    public String requiredPluginName() {
        return KaleidoscopeRecipeSource.PLUGIN_NAME;
    }

    @Override
    public String requiredPluginMainClass() {
        return KaleidoscopeRecipeSource.PLUGIN_MAIN;
    }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return KaleidoscopeChestLayout.present(recipe);
    }

    @Override
    public RecipeSource create(SourceContext context) {
        Plugin source = context.sourcePlugin();
        if (source == null) throw new IllegalStateException("KaleidoscopeLib is unavailable");
        return new KaleidoscopeLibSource(source, context.text(id()), new KaleidoscopeRecipeSource.Options(
                context.sourceOption(id(), "include-menu-recipes", false),
                context.sourceOption(id(), "expand-equivalent-foods", true),
                context.sourceOption(id(), "include-allowed-foods", true),
                context.sourceOption(id(), "include-soup-bases", true),
                context.sourceOption(id(), "require-browse-permission", true)));
    }
}
