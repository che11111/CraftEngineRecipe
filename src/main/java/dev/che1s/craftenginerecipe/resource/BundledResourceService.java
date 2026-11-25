package dev.che1s.craftenginerecipe.resource;

import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.integration.extension.ExtensionManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 安装并补齐内置的 CraftEngine 资源包。 */
public final class BundledResourceService {
    private final JavaPlugin plugin;
    private final Path jarPath;
    private final MenuPackManager menuPacks;
    private final LanguageManager language;

    public record ExtensionPack(Path jar, String pack, String owner, String version) {}

    public record ResourcePlan(MenuPackManager.InstallPlan menuPlan, List<ExtensionPack> extensionPacks) {
        public ResourcePlan { extensionPacks = List.copyOf(extensionPacks); }
    }

    public BundledResourceService(JavaPlugin plugin, Path jarPath,
                                  MenuPackManager menuPacks, LanguageManager language) {
        this.plugin = plugin;
        this.jarPath = jarPath;
        this.menuPacks = menuPacks;
        this.language = language;
    }

    public void install() {
        try {
            this.install(this.prepareReload(null));
            this.menuPacks.consumeRecipeBookCraftingChanged();
        } catch (IOException error) {
            this.plugin.getLogger().severe(this.language.text(
                    "logs.pack-install-failed", "error", error.getMessage()));
        }
    }

    /** 开始 I/O 前，先在全局调度器上采集扩展声明和配置快照。 */
    public ResourcePlan prepareReload(ExtensionManager extensions) {
        List<ExtensionPack> packs = new ArrayList<>();
        if (extensions != null) {
            for (var provider : extensions.providers()) {
                var loaded = extensions.extension(provider.id());
                if (loaded == null) continue;
                for (String pack : extensions.resourcePacks(provider.id())) {
                    packs.add(new ExtensionPack(loaded.jar(), pack,
                            loaded.jar().getFileName().toString(), loaded.version()));
                }
            }
        }
        return new ResourcePlan(this.menuPacks.prepareInstall(), packs);
    }

    /** 所有资源 I/O 与管理页面修改共用同一个写入器。 */
    public boolean install(ResourcePlan plan) throws IOException {
        var menu = plan.menuPlan();
        return this.menuPacks.install(menu, current -> {
            List<String> corePacks = new ArrayList<>(ResourcePackInstaller.REQUIRED_CORE_PACKS);
            corePacks.addAll(ResourcePackInstaller.bundledMenuPacks(menu.jar()));
            for (String pack : corePacks) {
                if (!current.getAsBoolean()) return;
                ResourcePackInstaller.replenishBundled(menu.jar(), menu.localRoot().resolve(pack), pack,
                        menu.owner(), menu.version());
            }
            for (ExtensionPack pack : plan.extensionPacks()) {
                if (!current.getAsBoolean()) return;
                ResourcePackInstaller.replenishPrefix(pack.jar(), menu.localRoot().resolve(pack.pack()),
                        "resourcepack/" + pack.pack(), pack.owner(), pack.version());
            }
        }, true);
    }

    /** 保留的同步兼容入口；运行时重载应异步执行已准备的计划。 */
    public void replenish() {
        try {
            this.install(this.prepareReload(null));
        } catch (IOException error) {
            this.plugin.getLogger().severe(this.language.text(
                    "logs.pack-install-failed", "error", error.getMessage()));
        }
    }

    public boolean consumeRecipeBookCraftingChanged() {
        return this.menuPacks.consumeRecipeBookCraftingChanged();
    }

    public void installExtensionPacks(ExtensionManager extensions) {
        if (extensions == null) return;
        Path localRoot = this.localRoot();
        for (var extension : extensions.providers()) {
            String id = extension.id();
            ExtensionManager.LoadedExtension loaded = extensions.extension(id);
            if (loaded == null) continue;
            for (String pack : extensions.resourcePacks(id)) {
                Path local = localRoot.resolve(pack);
                try {
                    int count = ResourcePackInstaller.replenishPrefix(
                            loaded.jar(), local, "resourcepack/" + pack,
                            loaded.jar().getFileName().toString(), loaded.version());
                    this.logCopy(local, count);
                } catch (IOException error) {
                    this.plugin.getLogger().warning("Cannot install resource pack " + pack
                            + " from extension " + loaded.jar().getFileName() + ": "
                            + error.getMessage());
                }
            }
        }
    }

    private void logCopy(Path local, int count) {
        this.plugin.getLogger().info(this.language.text(
                "logs.pack-copy-ready", "path", local.toString(), "count", String.valueOf(count)));
    }

    private Path localRoot() {
        return this.plugin.getDataFolder().toPath().resolve(ResourcePackInstaller.RESOURCES_DIRECTORY);
    }

}
