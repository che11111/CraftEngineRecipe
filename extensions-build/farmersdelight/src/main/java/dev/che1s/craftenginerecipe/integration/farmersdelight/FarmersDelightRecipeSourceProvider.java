package dev.che1s.craftenginerecipe.integration.farmersdelight;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

/** Farmer's Delight 配方导入器的扩展入口。 */
public final class FarmersDelightRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return "farmersdelight";
    }

    @Override
    public String displayName() {
        return "Farmer's Delight";
    }

    @Override
    public String requiredPluginName() {
        return FarmersDelightRecipeSource.PLUGIN_NAME;
    }

    @Override
    public String requiredPluginMainClass() {
        return "com.huidu.farmersdelight.FarmersDelightPlugin";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new FarmersDelightRecipeSource(context);
    }
}
