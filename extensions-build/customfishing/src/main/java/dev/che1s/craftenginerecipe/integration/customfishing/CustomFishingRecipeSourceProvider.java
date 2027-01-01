package dev.che1s.craftenginerecipe.integration.customfishing;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.plugin.Plugin;

/** CustomFishing 钓鱼掉落来源的扩展入口。 */
public final class CustomFishingRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return CustomFishingRecipeSource.SOURCE_ID;
    }

    @Override
    public String displayName() {
        return "CustomFishing";
    }

    @Override
    public String requiredPluginName() {
        return CustomFishingRecipeSource.PLUGIN_NAME;
    }

    @Override
    public String requiredPluginMainClass() {
        return CustomFishingRecipeSource.PLUGIN_MAIN_CLASS;
    }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return FishingChest.present(recipe);
    }

    @Override
    public RecipeSource create(SourceContext context) {
        Plugin source = context.sourcePlugin();
        if (source == null) throw new IllegalStateException("CustomFishing is unavailable");
        return new CustomFishingRecipeSource(context, source);
    }
}
