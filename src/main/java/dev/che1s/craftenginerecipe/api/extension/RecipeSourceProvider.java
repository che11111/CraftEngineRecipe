package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;

/**
 * 每个 CraftEngineRecipe 扩展 JAR 都需要实现的入口。
 *
 * <p>清单中的 {@code CraftEngineRecipe-Provider-Class} 字段指定提供器类。
 * 提供器必须具有公共无参构造器，并且可能在可选来源插件就绪前创建。
 * 只有依赖和配置检查都通过后，核心才会调用
 * {@link #create(SourceContext)}。扩展 JAR 还可包含 {@code extension.yml}，
 * 用于声明适配按钮候选图标的优先顺序。</p>
 */
public interface RecipeSourceProvider {
    /** 此扩展契约的二进制兼容版本和语义版本。 */
    int API_VERSION = 1;

    /** 此扩展接受的来源 API 版本（包含边界版本）。 */
    default int requiredApiVersion() {
        return API_VERSION;
    }

    /** 稳定的提供器 ID，同时用作 plugins/CraftEngineRecipe/recipes 下的子目录名。 */
    String id();

    /** 供管理员诊断信息显示的可读提供器名称。 */
    default String displayName() {
        return id();
    }

    /** 来源可选依赖的 Bukkit 插件完整名称。 */
    default String requiredPluginName() {
        return "";
    }

    /** 可选的主类完整名称，用于排除仅名称相同的其他插件。 */
    default String requiredPluginMainClass() {
        return "";
    }

    /**
     * 此提供器拥有的 recipes/ 相对目录。
     *
     * <p>在提供器层声明目录后，即使来源插件运行时不可用，
     * 核心仍可过滤已停用的来源；允许使用带版本的目录。</p>
     */
    default String outputDirectory() {
        return id();
    }

    /** 新发现的提供器在自己的 integration.yml 中使用的初始模式。 */
    default String defaultMode() {
        return "ask";
    }

    /** 此提供器是否提供核心默认内容，并应从适配提示中隐藏。 */
    default boolean promptable() {
        return !defaultMode().equalsIgnoreCase("enabled");
    }

    /** 为展示配方选择箱子布局，也适用于由其他来源展示的已保存配方。返回 null 将沿用现有布局。玩家打开配方时调用，来源插件可以离线。配方数据仍取自索引及已保存的文件。 */
    default ChestPresentation chestPresentation(DisplayRecipe recipe,
                                                SourceContext context) {
        return null;
    }

    RecipeSource create(SourceContext context);
}
