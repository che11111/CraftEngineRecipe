package dev.che1s.craftenginerecipe.integration.kaleidoscope;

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
        return "net.kaleidoscope.cookery.plugin.KaleidoscopeCookeryPlugin";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        Plugin source = context.sourcePlugin();
        if (source == null) throw new IllegalStateException("KaleidoscopeCookeryPlugin is unavailable");
        return new KaleidoscopeRecipeSource(source, context.text(id()), new KaleidoscopeRecipeSource.Options(
                context.sourceOption(id(), "include-menu-recipes", false),
                context.sourceOption(id(), "expand-equivalent-foods", true),
                context.sourceOption(id(), "include-allowed-foods", true),
                context.sourceOption(id(), "include-soup-bases", true)));
    }
}
