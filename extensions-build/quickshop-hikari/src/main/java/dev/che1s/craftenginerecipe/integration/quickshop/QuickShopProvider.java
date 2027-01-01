package dev.che1s.craftenginerecipe.integration.quickshop;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

public final class QuickShopProvider implements RecipeSourceProvider {
    static final String ID = "quickshop_hikari";

    @Override public String id() { return ID; }
    @Override public String displayName() { return "QuickShop-Hikari"; }
    @Override public String requiredPluginName() { return "QuickShop-Hikari"; }
    @Override public String requiredPluginMainClass() { return "com.ghostchu.quickshop.QuickShopBukkit"; }
    @Override public String defaultMode() { return "enabled"; }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return recipe.id().startsWith(ID + ":shop/")
                ? new ChestPresentation(recipe, "cer_quickshop_gui:recipe_chest_shop") : null;
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new QuickShopSource(context);
    }
}
