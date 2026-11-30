package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;

import java.util.List;
import java.util.Map;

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

    /**
     * 可选地覆盖某个工作站生成的文件名前缀，映射值不含 .yml。
     * 未声明的工作站继续使用根据工作站 ID 生成的默认文件名。
     */
    default Map<String, String> outputFileNames() {
        return Map.of();
    }

    boolean ready();

    long revision();

    List<DisplayRecipe> capture();
}
