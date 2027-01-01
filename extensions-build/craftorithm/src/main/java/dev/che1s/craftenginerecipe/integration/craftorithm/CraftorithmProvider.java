package dev.che1s.craftenginerecipe.integration.craftorithm;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

public final class CraftorithmProvider implements RecipeSourceProvider {
    static final String ID = "craftorithm";

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Craftorithm"; }
    @Override public String defaultMode() { return "enabled"; }
    @Override public String requiredPluginName() { return "Craftorithm"; }
    @Override public String requiredPluginMainClass() { return "pers.yufiria.craftorithm.Craftorithm"; }

    @Override
    public RecipeSource create(SourceContext context) {
        try {
            return new CraftorithmSource(context);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot open the Craftorithm recipe API", ex);
        }
    }
}
