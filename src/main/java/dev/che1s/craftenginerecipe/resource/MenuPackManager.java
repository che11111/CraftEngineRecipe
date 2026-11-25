package dev.che1s.craftenginerecipe.resource;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.platform.Platform;
import dev.che1s.craftenginerecipe.platform.ModelResources;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** 发现并安装 config.yml 中启用的菜单包。 */
public final class MenuPackManager {
    private static final String DEFAULT_PACK = ResourcePackInstaller.MENU_CUTE_DIRECTORY;
    private static final String BOOK_RECIPE = "recipes.cer_recipe_book:crafting/recipe_book";
    private final CraftEngineRecipePlugin plugin;
    private final Supplier<Collection<String>> extensionPacks;
    private final ResourceInstallCoordinator installer = new ResourceInstallCoordinator();
    private final AtomicBoolean changing = new AtomicBoolean();
    private volatile List<String> availablePacks = List.of();
    private final AtomicBoolean recipeBookCraftingChanged = new AtomicBoolean();
    private volatile ResourceChange pendingChange;
    private volatile boolean stopped;

    /** 在全局调度器上采集；执行时仅访问文件和不可变值。 */
    public record InstallPlan(long request, Path jar, Path localRoot, Path targetRoot,
                              String owner, String version, List<String> configuredEnabled,
                              String configuredDefault, List<String> extensionPacks,
                              boolean recipeBookCrafting) {
        public InstallPlan {
            configuredEnabled = List.copyOf(configuredEnabled);
            extensionPacks = List.copyOf(extensionPacks);
        }
    }

    record ManagementToggle(List<String> enabled, String defaultPack, boolean turnedOn) {
    }

    public MenuPackManager(CraftEngineRecipePlugin plugin) {
        this(plugin, List::of);
    }

    public MenuPackManager(CraftEngineRecipePlugin plugin,
                           Supplier<Collection<String>> extensionPacks) {
        this.plugin = plugin;
        this.extensionPacks = extensionPacks == null ? List::of : extensionPacks;
    }

    public List<String> available() {
        return this.availablePacks;
    }

    /** 由资源写入器在启动或重载时调用，玩家菜单渲染不会调用此方法。 */
    private static List<String> discover(Path root) throws IOException {
        if (!Files.isDirectory(root)) return List.of();
        try (var paths = Files.list(root)) {
            return paths.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.matches("cer_menu_[a-z0-9_-]+"))
                    .filter(name -> hasMenuDefinitions(root.resolve(name).resolve("menu")))
                    .sorted().toList();
        }
    }

    private static boolean hasMenuDefinitions(Path directory) {
        if (!Files.isDirectory(directory)) return false;
        try (var files = Files.list(directory)) {
            return files.anyMatch(path -> {
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                return Files.isRegularFile(path) && (name.endsWith(".yml") || name.endsWith(".yaml"));
            });
        } catch (IOException error) {
            return false;
        }
    }

    public String defaultPack() {
        return defaultPack(this.available(), plugin.getConfig().getString("menu-packs.default", DEFAULT_PACK));
    }

    private static String defaultPack(List<String> packs, String configured) {
        if (configured != null && packs.contains(configured.toLowerCase(Locale.ROOT))) {
            return configured.toLowerCase(Locale.ROOT);
        }
        if (packs.contains(DEFAULT_PACK)) return DEFAULT_PACK;
        return packs.isEmpty() ? DEFAULT_PACK : packs.getFirst();
    }

    /** 默认菜单包始终启用，并在配置列表为空时排在首位。 */
    public List<String> enabled() {
        return enabled(this.available(), plugin.getConfig().getStringList("menu-packs.enabled"),
                plugin.getConfig().getString("menu-packs.default", DEFAULT_PACK));
    }

    private static List<String> enabled(List<String> packs, List<String> configuredPacks, String configuredDefault) {
        Set<String> available = Set.copyOf(packs);
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        for (String configured : configuredPacks) {
            if (configured == null) continue;
            String id = configured.trim().toLowerCase(Locale.ROOT);
            if (available.contains(id)) selected.add(id);
        }
        String defaultPack = defaultPack(packs, configuredDefault);
        if (available.isEmpty() || available.contains(defaultPack)) selected.add(defaultPack);
        if (selected.isEmpty() && !packs.isEmpty()) selected.add(packs.getFirst());
        return List.copyOf(selected);
    }

    /** 使用 FD、KC 及全部已启用菜单包重建受管子包集合。 */
    public void installEnabled() throws IOException {
        this.install(this.prepareInstall());
    }

    public InstallPlan prepareInstall() {
        return new InstallPlan(this.installer.request(), this.plugin.jarPath(), this.localRoot(),
                this.targetResourcesRoot(), this.plugin.getName(), this.plugin.getDescription().getVersion(),
                this.plugin.getConfig().getStringList("menu-packs.enabled"),
                this.plugin.getConfig().getString("menu-packs.default", DEFAULT_PACK),
                List.copyOf(this.extensionPacks.get()),
                this.plugin.getConfig().getBoolean("recipe-book.enabled", true)
                        && this.plugin.getConfig().getBoolean("recipe-book.crafting-enabled", true));
    }

    /** 可安全地在异步工作线程中执行；被更新请求或停用流程替代时返回 false。 */
    public boolean install(InstallPlan plan) throws IOException {
        return this.install(plan, ignored -> {}, false);
    }

    boolean install(InstallPlan plan, ResourceInstallCoordinator.Work preparation, boolean preparedAll) throws IOException {
        return this.installer.write(plan.request(), current -> {
            boolean recipeWasPresent = publishedBookRecipe(plan.targetRoot());
            preparation.run(current);
            if (!current.getAsBoolean()) return;
            List<String> discovered = installFiles(plan, current, preparedAll);
            if (current.getAsBoolean()) {
                this.availablePacks = List.copyOf(discovered);
                if (recipeWasPresent != publishedBookRecipe(plan.targetRoot())) this.recipeBookCraftingChanged.set(true);
            }
        });
    }

    static List<String> installFiles(InstallPlan plan, BooleanSupplier current, boolean preparedAll) throws IOException {
        List<String> discovered = discover(plan.localRoot());
        List<String> menus = enabled(discovered, plan.configuredEnabled(), plan.configuredDefault());
        if (!preparedAll) {
            for (String id : selectedPacks(ResourcePackInstaller.REQUIRED_CORE_PACKS, menus, List.of())) {
                if (!current.getAsBoolean()) return discovered;
                ResourcePackInstaller.replenishBundled(plan.jar(), plan.localRoot().resolve(id), id,
                        plan.owner(), plan.version());
            }
        }
        List<String> selected = selectedPacks(ResourcePackInstaller.REQUIRED_CORE_PACKS, menus, plan.extensionPacks());
        for (String id : menus) ResourcePackInstaller.removeLegacyMenuLayouts(plan.localRoot().resolve(id));
        // 仅修改发布副本，保留可编辑的本地文件及无关配方。
        ModelResources modelResources = Platform.current().items().resources();
        java.util.concurrent.atomic.AtomicReference<ModelResources.Prepared> preparedModels =
                new java.util.concurrent.atomic.AtomicReference<>();
        ResourcePackInstaller.installBundle(plan.localRoot(), plan.targetRoot(), selected, plan.version(), current,
                staging -> {
                    Path subpacks = staging.resolve("subpacks");
                    applyRecipeBookPolicy(subpacks, plan.recipeBookCrafting());
                    preparedModels.set(modelResources.prepare(subpacks));
                });
        if (current.getAsBoolean() && preparedModels.get() != null) modelResources.publish(preparedModels.get());
        return discover(plan.localRoot());
    }

    static void applyRecipeBookPolicy(Path subpacks, boolean enabled) throws IOException {
        if (enabled) return;
        Path file = recipeBookRecipe(subpacks);
        if (!Files.isRegularFile(file)) return;
        YamlConfiguration yaml = readYaml(file);
        yaml.set(BOOK_RECIPE, null);
        var recipes = yaml.getConfigurationSection("recipes");
        if (recipes != null && recipes.getKeys(false).isEmpty()) yaml.set("recipes", null);
        if (yaml.getKeys(false).isEmpty()) Files.deleteIfExists(file);
        else Files.writeString(file, yaml.saveToString(), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static boolean publishedBookRecipe(Path targetRoot) throws IOException {
        Path file = recipeBookRecipe(targetRoot.resolve(ResourcePackInstaller.BUNDLE_DIRECTORY).resolve("subpacks"));
        return Files.isRegularFile(file) && readYaml(file).contains(BOOK_RECIPE);
    }

    private static YamlConfiguration readYaml(Path file) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (InvalidConfigurationException error) {
            throw new IOException("Invalid resource YAML: " + file, error);
        }
        return yaml;
    }

    private static Path recipeBookRecipe(Path localRoot) {
        return localRoot.resolve(ResourcePackInstaller.RECIPE_BOOK_PACK_DIRECTORY)
                .resolve("configuration/recipes.yml");
    }

    public boolean consumeRecipeBookCraftingChanged() {
        return this.recipeBookCraftingChanged.getAndSet(false);
    }

    public void shutdown() {
        this.stopped = true;
        ResourceChange pending = this.pendingChange;
        if (pending != null) this.finishChange(pending, false);
        if (!this.installer.shutdown()) {
            this.plugin.getLogger().warning("Resource writer did not finish within 5 seconds; pending publication was invalidated");
        }
    }

    static List<String> selectedPacks(Collection<String> required, Collection<String> menus,
                                      Collection<String> extensionPacks) {
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        addManagedPacks(selected, required);
        addManagedPacks(selected, menus);
        addManagedPacks(selected, extensionPacks);
        return List.copyOf(selected);
    }

    private static void addManagedPacks(Set<String> target, Collection<String> packs) {
        if (packs == null) return;
        for (String pack : packs) {
            if (pack == null || !pack.matches("[a-z0-9_-]+")) continue;
            target.add(pack);
        }
    }

    public boolean setDefault(String requested) {
        String id = normalize(requested);
        if (id == null || !available().contains(id)) return false;
        LinkedHashSet<String> enabled = new LinkedHashSet<>(enabled());
        enabled.add(id);
        return applyEnabled(enabled, id);
    }

    public boolean enableAll() {
        return applyEnabled(new LinkedHashSet<>(available()));
    }

    public boolean enable(String requested) {
        String id = normalize(requested);
        if (id == null || !available().contains(id)) return false;
        LinkedHashSet<String> selected = new LinkedHashSet<>(enabled());
        selected.add(id);
        return applyEnabled(selected);
    }

    public boolean disable(String requested) {
        String id = normalize(requested);
        if (id == null || id.equals(defaultPack())) return false;
        LinkedHashSet<String> selected = new LinkedHashSet<>(enabled());
        if (!selected.remove(id)) return false;
        return applyEnabled(selected);
    }

    public boolean switchTo(String requested) {
        return setDefault(requested);
    }

    /**
     * 从管理页面切换菜单包，并立即准备资源文件；
     * 全部修改完成后，提示管理员执行
     * {@code /ce reload all}，此处不自动重载 CraftEngine。
     */
    public boolean toggleFromManagement(String requested) {
        return this.toggleFromManagement(requested, ignored -> {});
    }

    public boolean toggleFromManagement(String requested, Consumer<Boolean> completion) {
        ManagementToggle toggle = planManagementToggle(
                available(), enabled(), requested, defaultPack());
        if (toggle == null) return false;
        return this.changeSelection(toggle.enabled(), toggle.defaultPack(), completion);
    }

    static ManagementToggle planManagementToggle(Collection<String> available,
                                                 Collection<String> enabled,
                                                 String requested,
                                                 String defaultPack) {
        String id = normalize(requested);
        if (id == null || available == null || !available.contains(id)) return null;
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        if (enabled != null) {
            for (String pack : enabled) {
                String normalized = normalize(pack);
                if (normalized != null && available.contains(normalized)) selected.add(normalized);
            }
        }
        boolean wasEnabled = selected.remove(id);
        if (!wasEnabled) {
            selected.add(id);
        } else if (selected.isEmpty()) {
            return null;
        }
        String normalizedDefault = normalize(defaultPack);
        String nextDefault = normalizedDefault != null && selected.contains(normalizedDefault)
                ? normalizedDefault : selected.getFirst();
        return new ManagementToggle(List.copyOf(selected), nextDefault, !wasEnabled);
    }

    private boolean applyEnabled(Collection<String> requested) {
        return this.applyEnabled(requested, this.defaultPack());
    }

    private boolean applyEnabled(Collection<String> requested, String defaultPack) {
        Set<String> available = Set.copyOf(available());
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        for (String raw : requested) {
            String id = normalize(raw);
            if (id != null && available.contains(id)) selected.add(id);
        }
        if (selected.isEmpty()) return false;
        String reload = plugin.getConfig().getString("menu-packs.reload-command", "ce reload all");
        return this.changeSelection(List.copyOf(selected), defaultPack, installed -> {
            if (!installed) return;
            if (reload != null && !reload.isBlank()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), reload);
            }
            plugin.reloadSelf(ok -> {});
        });
    }

    private boolean changeSelection(List<String> selected, String nextDefault, Consumer<Boolean> completion) {
        if (this.stopped || !this.changing.compareAndSet(false, true)) return false;
        ResourceChange change = new ResourceChange(() -> {
            this.pendingChange = null;
            this.changing.set(false);
        }, completion);
        this.pendingChange = change;
        if (this.stopped) {
            this.finishChange(change, false);
            return false;
        }
        try {
            this.plugin.tasks().global(() -> this.beginChange(change, selected, nextDefault));
            return true;
        } catch (RuntimeException | LinkageError error) {
            this.failChange(change, error);
            return false;
        }
    }

    private void beginChange(ResourceChange change, List<String> selected, String nextDefault) {
        if (change.completed()) return;
        Selection previous = null;
        InstallPlan plan = null;
        try {
            previous = new Selection(this.plugin.getConfig().getStringList("menu-packs.enabled"),
                    this.plugin.getConfig().getString("menu-packs.default", DEFAULT_PACK));
            this.plugin.getConfig().set("menu-packs.enabled", selected);
            this.plugin.getConfig().set("menu-packs.default", nextDefault);
            this.plugin.saveConfig();
            plan = this.prepareInstall();
            Selection restore = previous;
            InstallPlan prepared = plan;
            this.plugin.tasks().async(() -> this.runChange(change, prepared, selected, nextDefault, restore));
        } catch (RuntimeException | LinkageError error) {
            try {
                this.rollbackChange(change, plan, selected, nextDefault, previous);
            } catch (RuntimeException | LinkageError rollbackError) {
                error.addSuppressed(rollbackError);
            } finally {
                this.failChange(change, error);
            }
        }
    }

    private void runChange(ResourceChange change, InstallPlan plan, List<String> selected,
                           String nextDefault, Selection previous) {
        if (change.completed()) return;
        boolean installed = false;
        try (var timing = this.plugin.diagnostics().measure(
                dev.che1s.craftenginerecipe.debug.Diagnostics.Operation.RESOURCE_PACK_INSTALL)) {
            installed = this.install(plan);
        } catch (IOException | RuntimeException | LinkageError error) {
            this.logChangeFailure(error);
        } finally {
            boolean success = installed;
            try {
                this.plugin.tasks().global(() -> {
                    try {
                        if (!success) this.rollbackChange(change, plan, selected, nextDefault, previous);
                    } catch (RuntimeException | LinkageError error) {
                        this.logChangeFailure(error);
                    } finally {
                        this.finishChange(change, success);
                    }
                });
            } catch (RuntimeException | LinkageError stoppedScheduler) {
                this.finishChange(change, false);
            }
        }
    }

    private void rollbackChange(ResourceChange change, InstallPlan plan, List<String> selected,
                                String nextDefault, Selection previous) {
        // 状态已归更新的重载流程所有；旧请求失败时不得将其回滚。
        if (previous == null || change.completed()
                || plan != null && !this.installer.current(plan.request())) return;
        if (selected.equals(this.plugin.getConfig().getStringList("menu-packs.enabled"))
                && nextDefault.equals(this.plugin.getConfig().getString("menu-packs.default"))) {
            this.plugin.getConfig().set("menu-packs.enabled", previous.enabled());
            this.plugin.getConfig().set("menu-packs.default", previous.defaultPack());
            this.plugin.saveConfig();
        }
    }

    private void failChange(ResourceChange change, Throwable error) {
        try {
            this.logChangeFailure(error);
        } finally {
            this.finishChange(change, false);
        }
    }

    private void finishChange(ResourceChange change, boolean success) {
        try {
            change.complete(success);
        } catch (RuntimeException | LinkageError callbackError) {
            this.logChangeFailure(callbackError);
        }
    }

    private void logChangeFailure(Throwable error) {
        this.plugin.getLogger().warning("Cannot install selected menu packs: " + error.getMessage());
    }

    private record Selection(List<String> enabled, String defaultPack) {
        private Selection { enabled = List.copyOf(enabled); }
    }

    private static String normalize(String requested) {
        if (requested == null || requested.isBlank()) return null;
        String id = requested.trim().toLowerCase(Locale.ROOT);
        return id.startsWith("cer_menu_") ? id : "cer_menu_" + id;
    }

    private Path localRoot() {
        return plugin.getDataFolder().toPath().resolve(ResourcePackInstaller.RESOURCES_DIRECTORY);
    }

    private Path targetResourcesRoot() {
        return plugin.getDataFolder().toPath().resolveSibling("CraftEngine")
                .resolve(ResourcePackInstaller.RESOURCES_DIRECTORY);
    }
}
