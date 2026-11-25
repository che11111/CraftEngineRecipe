package dev.che1s.craftenginerecipe.integration.craftengine;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

/** 核心默认提供的 CraftEngine 栽培元数据扩展。 */
public final class CraftEngineCultivationSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return CraftEngineCultivationSource.SOURCE_ID;
    }

    @Override
    public String displayName() {
        return "CraftEngine cultivation";
    }

    @Override
    public String requiredPluginName() {
        return "CraftEngine";
    }

    @Override
    public String defaultMode() {
        return "enabled";
    }

    @Override
    public String outputDirectory() {
        return "craftengine-cultivation";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new CraftEngineCultivationSource(context);
    }
}
