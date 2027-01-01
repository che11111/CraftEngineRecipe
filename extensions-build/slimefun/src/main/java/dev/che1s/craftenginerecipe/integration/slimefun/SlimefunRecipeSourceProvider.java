package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.plugin.Plugin;

/** Slimefun 配方导入器的扩展入口。 */
public final class SlimefunRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return SlimefunRecipeSource.SOURCE_ID;
    }

    @Override
    public String displayName() {
        return "Slimefun";
    }

    @Override
    public String requiredPluginName() {
        return SlimefunRecipeSource.PLUGIN_NAME;
    }

    @Override
    public String requiredPluginMainClass() {
        return SlimefunRecipeSource.PLUGIN_MAIN_CLASS;
    }

    @Override
    public RecipeSource create(SourceContext context) {
        Plugin source = context.sourcePlugin();
        if (source == null) throw new IllegalStateException("Slimefun is unavailable");
        return new SlimefunRecipeSource(context, source);
    }
}
