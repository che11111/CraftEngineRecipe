package dev.che1s.craftenginerecipe.api.extension;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * 扩展构建配方来源时可使用的服务。
 *
 * <p>此上下文仅向扩展提供来源插件、显示名称回调和本地化能力，
 * 核心内部服务不向外暴露；索引和 GUI 渲染继续由
 * 核心统一管理。</p>
 */
public interface SourceContext {
    /** 核心选中的来源插件实例；无需依赖插件时为 null。 */
    Plugin sourcePlugin();

    Path coreDataFolder();

    Path extensionJar();

    Path extensionDataFolder();

    String extensionVersion();

    String minecraftVersion();

    Logger logger();

    SourceText text(String integrationId);

    Function<String, String> resourcePackTranslation();

    Function<String, String> itemDisplayName();

    /** 核心可以解析时，返回所有已安装界面语言的显示名称。 */
    default Map<String, String> localizedItemNames(String id) {
        String name = itemDisplayName().apply(id);
        return name == null || name.isBlank() ? Map.of() : Map.of("en_US", name);
    }

    long translationRevision();

    boolean chinese();

    boolean sourceEnabled(String sourceId);

    /** 读取所选来源在其 integration.yml 中的布尔选项。 */
    default boolean sourceOption(String sourceId, String option, boolean fallback) {
        return fallback;
    }

    /** 读取所选来源在其 integration.yml 中的字符串选项；嵌套选项使用点分路径。 */
    default String sourceOption(String sourceId, String option, String fallback) {
        return fallback;
    }

    /** 读取核心 config.yml 中的布尔选项，同时隐藏内部实现。 */
    default boolean coreOption(String path, boolean fallback) {
        return fallback;
    }

    /** 核心的不可变 CraftEngine 数据快照是否已就绪。 */
    default boolean craftEngineDataReady() {
        return true;
    }

    /** 核心 CraftEngine 数据快照单调递增的修订号。 */
    default long craftEngineDataGeneration() {
        return 0L;
    }

    /** 按照核心支持的配方格式加载配方文档。 */
    default List<DisplayRecipe> loadRecipes(Path dataFolder) throws IOException {
        throw new UnsupportedOperationException("Recipe document loading is unavailable");
    }

    /**
     * 在核心的全局区域线程上执行任务。来源实现需要重试读取或等待来源插件
     * 完成一次全局线程状态变更时，应使用此方法，无需依赖 Paper/Folia 的内部调度类。
     */
    default void runOnGlobalThread(Runnable action) {
        throw new UnsupportedOperationException("Global scheduling is unavailable");
    }

    Function<String, String> coreText();
}
