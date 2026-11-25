package dev.che1s.craftenginerecipe.integration.privatealchemy;

import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;

/**
 * 最小化的私有来源扩展模板。
 *
 * <p>只有下方指定的私有插件名称与主类都存在时，模板才会启用。
 * 使用时请将此提供器和来源实现替换为实际的私有数据适配器。</p>
 */
public final class PrivateAlchemyRecipeSourceProvider implements RecipeSourceProvider {
    @Override
    public String id() {
        return "private_alchemy";
    }

    @Override
    public String displayName() {
        return "Private Alchemy";
    }

    @Override
    public String requiredPluginName() {
        return "PrivateAlchemy";
    }

    @Override
    public String requiredPluginMainClass() {
        return "com.example.privatealchemy.PrivateAlchemyPlugin";
    }

    @Override
    public RecipeSource create(SourceContext context) {
        return new PrivateAlchemyRecipeSource();
    }
}
