package dev.che1s.craftenginerecipe.integration.trailtalesdelight;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

/** TrailTalesDelight 专用陶制烹饪锅配方的扩展入口。 */
public final class TrailTalesDelightRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return "trailandtalesdelight";
    }

    @Override
    public String displayName() {
        return "Trail & Tales Delight";
    }

    @Override
    public String requiredPluginName() {
        return TrailTalesDelightRecipeSource.PLUGIN_NAME;
    }

    @Override
    public String requiredPluginMainClass() {
        return TrailTalesDelightRecipeSource.PLUGIN_MAIN;
    }

    @Override
    public String defaultMode() {
        return "enabled";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new TrailTalesDelightRecipeSource(context);
    }
}
