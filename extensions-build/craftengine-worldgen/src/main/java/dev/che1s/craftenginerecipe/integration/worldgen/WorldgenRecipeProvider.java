package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

public final class WorldgenRecipeProvider implements RecipeSourceProvider {
    static final String ID = "craftengine_worldgen";
    static final String STATION = "minecraft_worldgen:natural_generation";

    @Override public String id() { return ID; }
    @Override public String displayName() { return "CraftEngine World Generation"; }
    @Override public String requiredPluginName() { return "CraftEngine"; }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return WorldgenChest.present(recipe, WorldgenRecipeProvider.ID);
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new WorldgenRecipeSource(context);
    }
}
