package dev.che1s.craftenginerecipe.integration.minecraft;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

/** 核心默认提供的原版栽培数据扩展。 */
public final class MinecraftCultivationSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return MinecraftCultivationSource.SOURCE_ID;
    }

    @Override
    public String displayName() {
        return "Minecraft cultivation";
    }

    @Override
    public String defaultMode() {
        return "enabled";
    }

    @Override
    public String outputDirectory() {
        return "minecraft-cultivation";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new MinecraftCultivationSource(context);
    }
}
