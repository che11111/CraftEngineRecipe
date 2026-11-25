package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;

import java.util.List;

/**
 * 可选来源扩展提供的完整只读配方快照。
 *
 * <p>实现由 {@link RecipeSourceProvider} 创建；来源报告就绪后，
 * 核心会在来源插件要求的调度器上调用数据采集方法，
 * 以遵守来源插件的线程约束。</p>
 */
public interface RecipeSource {
    String id();

    /**
     * 用于持久化此来源、相对于 plugins/CraftEngineRecipe/recipes 的目录。
     * 提供器可使用固定的来源专属目录，也可使用带版本的目录。
     */
    default String outputDirectory() {
        return id();
    }

    boolean ready();

    long revision();

    List<DisplayRecipe> capture();
}
