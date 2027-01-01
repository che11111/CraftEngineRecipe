package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;

import java.util.List;
import java.util.Map;

/**
 * 可选来源扩展提供的完整只读配方快照。
 *
 * <p>实现由 {@link RecipeSourceProvider} 创建。核心始终在 Paper/Folia
 * 的全局区域线程上调用 {@link #ready()}、{@link #revision()} 和
 * {@link #capture()}；实现不得把这些方法切换到其他线程后异步返回结果。
 * 需要稍后在全局线程继续处理时，使用 {@link SourceContext#runOnGlobalThread(Runnable)}。</p>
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

    /** 记录来源提供的物品别名及其对应的规范物品地址。 */
    default Map<String, String> itemAliases() {
        return Map.of();
    }

    boolean ready();

    /** 来源数据修订号；在同一次全局线程采集期间应保持稳定。 */
    long revision();

    /** 在全局区域线程上同步返回完整只读配方列表。 */
    List<DisplayRecipe> capture();
}
