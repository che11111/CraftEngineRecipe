package dev.che1s.craftenginerecipe.integration.common;

/**
 * 为引入扩展机制之前的来源实现保留的兼容别名。
 *
 * @deprecated 请实现 {@link dev.che1s.craftenginerecipe.api.extension.RecipeSource}。
 */
@Deprecated(forRemoval = false)
public interface RecipeSource extends dev.che1s.craftenginerecipe.api.extension.RecipeSource {
}
