package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class PylonRecipeSourceProvider implements RecipeSourceProvider {
    @Override public String id() { return "pylon"; }
    @Override public String displayName() { return "Pylon"; }
    @Override public String requiredPluginName() { return "Pylon"; }
    @Override public String requiredPluginMainClass() { return "io.github.pylonmc.pylon.Pylon"; }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return PylonPage.presentation(recipe);
    }

    @Override
    public RecipeSource create(SourceContext context) {
        Plugin pylon = context.sourcePlugin();
        if (pylon == null) throw new IllegalStateException("Pylon is unavailable");
        if (!(pylon instanceof JavaPlugin javaPlugin)) {
            throw new IllegalStateException("Pylon is not a JavaPlugin");
        }
        return new PylonRecipeSource(context, javaPlugin);
    }
}
