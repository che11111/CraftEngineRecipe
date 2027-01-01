package dev.che1s.craftenginerecipe;

import dev.che1s.craftenginerecipe.gui.AdminProgress;
import dev.che1s.craftenginerecipe.command.CerCommand;
import dev.che1s.craftenginerecipe.api.CerRecipeApi;
import dev.che1s.craftenginerecipe.api.event.CerReloadCompleteEvent;
import dev.che1s.craftenginerecipe.api.event.CerReloadCompleteEvent.Scope;
import dev.che1s.craftenginerecipe.api.internal.CerRecipeApiService;
import dev.che1s.craftenginerecipe.book.RecipeBookService;
import dev.che1s.craftenginerecipe.debug.Diagnostics;
import dev.che1s.craftenginerecipe.debug.DebugService;
import dev.che1s.craftenginerecipe.listener.MenuItemSafetyListener;
import dev.che1s.craftenginerecipe.listener.RecipeBookListener;
import dev.che1s.craftenginerecipe.config.CerConfig;
import dev.che1s.craftenginerecipe.config.IntegrationSettings;
import dev.che1s.craftenginerecipe.config.MenuView;
import dev.che1s.craftenginerecipe.config.MenuConfigLoader;
import dev.che1s.craftenginerecipe.config.NavigationFolders;
import dev.che1s.craftenginerecipe.config.NavigationPersistence;
import dev.che1s.craftenginerecipe.config.WorkstationConfig;
import dev.che1s.craftenginerecipe.category.CategoryApplyPromptService;
import dev.che1s.craftenginerecipe.data.CraftEngineData;
import dev.che1s.craftenginerecipe.recipe.RecipeIndex;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeService;
import dev.che1s.craftenginerecipe.dialog.PersonalizationDialogService;
import dev.che1s.craftenginerecipe.dialog.SearchDialogService;
import dev.che1s.craftenginerecipe.dialog.UnappliedCategoryDialogService;
import dev.che1s.craftenginerecipe.dialog.ButtonEditorDialogService;
import dev.che1s.craftenginerecipe.dialog.ConfigEditorDialogService;
import dev.che1s.craftenginerecipe.dialog.PluginDialogs;
import dev.che1s.craftenginerecipe.gui.BrowserService;
import dev.che1s.craftenginerecipe.gui.GuiSessionStore;
import dev.che1s.craftenginerecipe.integration.IntegrationPromptService;
import dev.che1s.craftenginerecipe.integration.extension.BuiltInExtensionInstaller;
import dev.che1s.craftenginerecipe.integration.extension.ExtensionManager;
import dev.che1s.craftenginerecipe.listener.HotkeyListener;
import dev.che1s.craftenginerecipe.gui.GuiSession;
import dev.che1s.craftenginerecipe.metrics.MetricsService;
import dev.che1s.craftenginerecipe.preferences.PlayerPreferences;
import dev.che1s.craftenginerecipe.platform.Platform;
import dev.che1s.craftenginerecipe.scheduler.TaskDispatcher;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.resource.ResourcePackInstaller;
import dev.che1s.craftenginerecipe.resource.MenuPackManager;
import dev.che1s.craftenginerecipe.resource.BundledResourceService;
import dev.che1s.craftenginerecipe.update.UpdateChecker;
import dev.che1s.craftenginerecipe.util.CompatibilityWarnings;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.ServicePriority;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public final class CraftEngineRecipePlugin extends JavaPlugin implements Listener {

    private static volatile CraftEngineRecipePlugin instance;

    private final Diagnostics diagnostics = new Diagnostics();
    private DebugService debug;
    private TaskDispatcher tasks;
    private volatile CerConfig config;
    private volatile boolean settingsReloading;
    private final AtomicInteger activeReloads = new AtomicInteger();
    private AdminProgress progress;
    private AdminProgress.Job settingsProgress;

    public AdminProgress progress() { return this.progress; }

    private volatile boolean stopping;
    private volatile Consumer<Boolean> activeSettingsReload;
    private CompletableFuture<Boolean> settingsReloadCompletion = CompletableFuture.completedFuture(true);
    private NavigationPersistence navigationPersistence;
    private LanguageManager language;
    private CraftEngineData data;
    private RecipeIndex recipeIndex;
    private WorkstationConfig workstationConfig;
    private NavigationFolders folders;
    private IntegrationSettings integrationSettings;
    private IntegrationPromptService integrationPrompts;
    private ExtensionManager extensions;
    private CategoryApplyPromptService categoryPrompts;
    private ExternalRecipeService externalRecipes;
    private CerRecipeApiService recipeApi;
    private MenuPackManager menuPacks;
    private BundledResourceService bundledResources;
    private volatile BrowserService browserService;
    private GuiSessionStore sessions;
    private PlayerPreferences playerPreferences;
    private PluginDialogs dialogs;
    private volatile Map<String, CerConfig> menuConfigs = Map.of();
    private volatile Map<String, Map<MenuView, CerConfig>> menuViewConfigs = Map.of();
    private volatile Map<String, BrowserService> menuBrowsers = Map.of();
    private MetricsService metrics;
    private RecipeBookService recipeBook;
    private UpdateChecker updates;

    public static CraftEngineRecipePlugin get() {
        return instance;
    }

    @Override
    public void onLoad() {
        this.language = new LanguageManager(this.getDataFolder().toPath(), this::getResource, this.getLogger());
        this.saveDefaultConfig();
        BuiltInExtensionInstaller.installOnFirstRun(
                this.getDataFolder().toPath(), this::getResource, this.getLogger());
        this.extensions = new ExtensionManager(this);
        this.menuPacks = new MenuPackManager(this, () -> this.extensions == null
                ? List.of() : this.extensions.resourcePackIds());
        this.bundledResources = new BundledResourceService(
                this, this.jarPath(), this.menuPacks, this.language);
        this.extensions.load();
        this.language.setExtensionLanguageResources(this.extensions::languageResource);
        this.language.setIntegrationSources(this.extensions.languageSources());
        this.language.loadAuto();
        this.getLogger().info(this.language.text(
                "logs.language-detected", "locale", this.language.locale()));
        this.bundledResources.installExtensionPacks(this.extensions);
        this.bundledResources.install();
    }

    @Override
    public void onEnable() {
        instance = this;
        this.tasks = new TaskDispatcher(this, error -> this.getLogger().log(java.util.logging.Level.SEVERE,
                this.language.text("logs.player-task-failed"), error));
        this.progress = new AdminProgress(this);
        Platform.current().initialize(this);
        this.navigationPersistence = new NavigationPersistence(this.getLogger());
        this.loadMenuConfigs();
        this.playerPreferences = new PlayerPreferences(this.getDataFolder().toPath(), this.getLogger());
        this.reloadPlayerPreferences();
        this.sessions = new GuiSessionStore(this);
        this.saveExampleFiles();
        this.folders = new NavigationFolders(this.getDataFolder().toPath(), this.navigationPersistence, this.extensions, this.getLogger());
        this.folders.load();
        this.workstationConfig = new WorkstationConfig(this.getDataFolder().toPath(), this.getLogger(), this.folders);
        this.workstationConfig.load();
        this.integrationSettings = new IntegrationSettings(this);
        this.data = new CraftEngineData(this);
        this.externalRecipes = new ExternalRecipeService(this);
        this.integrationPrompts = new IntegrationPromptService(this);
        this.categoryPrompts = new CategoryApplyPromptService(this);
        this.recipeApi = new CerRecipeApiService(this);
        CompatibilityWarnings.install(this.getLogger(), this.language, this.data::generation);
        this.recipeIndex = new RecipeIndex(this);
        this.createBrowsers();
        this.recipeBook = new RecipeBookService(this);
        this.recipeBook.syncQueryRecipe();
        this.data.attachListener();
        this.dialogs = new PluginDialogs(
                new SearchDialogService(this),
                new PersonalizationDialogService(this),
                new UnappliedCategoryDialogService(this),
                new ButtonEditorDialogService(this),
                new ConfigEditorDialogService(this));
        this.externalRecipes.start();
        this.integrationPrompts.start();
        this.categoryPrompts.start();
        Bukkit.getServicesManager().register(CerRecipeApi.class, this.recipeApi, this, ServicePriority.Normal);
        this.debug = new DebugService(this);
        this.debug.registerGauge("menu.viewers", this::viewerCount);
        this.debug.registerGauge("menu.pending-actions", this::pendingActionCount);
        new CerCommand(this).register();
        Bukkit.getPluginManager().registerEvents(new HotkeyListener(this), this);
        Bukkit.getPluginManager().registerEvents(new RecipeBookListener(this), this);
        Bukkit.getPluginManager().registerEvents(new MenuItemSafetyListener(this), this);
        Bukkit.getPluginManager().registerEvents(this, this);
        this.metrics = new MetricsService(this);
        this.metrics.reload();
        this.updates = new UpdateChecker(this);
        this.updates.reload();
        // 同时支持在 CraftEngine 已加载完成后启用本插件。
        this.tasks.global(() -> {
            this.data.rebuild(ok -> {
                if (ok && this.externalRecipes.reexportOnReload()) {
                    this.externalRecipes.reexportConfigured(ignored ->
                            this.integrationPrompts.requestPrompt());
                } else if (ok) {
                    this.integrationPrompts.requestPrompt();
                }
            });
        });
        this.getLogger().info(this.language.text("logs.enabled"));
    }

    private void saveExampleFiles() {
        Path navigation = this.getDataFolder().toPath().resolve("navigation");
        Path examples = this.getDataFolder().toPath().resolve("example");
        try {
            Files.createDirectories(navigation);
            Files.createDirectories(examples.resolve("recipes"));
            Files.createDirectories(examples.resolve("navigation"));
        } catch (IOException error) {
            this.getLogger().warning(this.language.text("logs.config-update-failed", "error", error.getMessage()));
        }
        File categories = navigation.resolve("categories.yml").toFile();
        if (!categories.exists()) {
            this.saveResource("navigation/categories.yml", false);
        }
        this.saveExampleIfMissing("example/navigation/categories-example.yml",
                examples.resolve("navigation/categories-example.yml"));
        this.saveExampleIfMissing("example/recipes/recipes-example.yml",
                examples.resolve("recipes/recipes-example.yml"));
        File workstations = navigation.resolve("workstations.yml").toFile();
        if (!workstations.exists()) {
            this.saveResource("navigation/workstations.yml", false);
        }
    }

    /** 示例文件已存在时静默跳过，避免每次启动把正常状态记录成警告。 */
    private void saveExampleIfMissing(String resource, Path target) {
        if (Files.exists(target)) return;
        try (var input = this.getResource(resource)) {
            if (input == null) {
                this.getLogger().warning("Missing bundled example resource: " + resource);
                return;
            }
            try {
                Files.copy(input, target);
            } catch (FileAlreadyExistsException ignored) {
                // 并发初始化已经创建了文件；保持现有文件，不再重复提示。
            }
        } catch (IOException error) {
            this.getLogger().warning("Cannot save bundled example " + target + ": "
                    + error.getMessage());
        }
    }

    @Override
    public void onDisable() {
        this.stopping = true;
        if (this.progress != null) this.progress.close();
        Consumer<Boolean> pendingReload = this.activeSettingsReload;
        if (pendingReload != null) {
            try {
                pendingReload.accept(false);
            } catch (RuntimeException | LinkageError error) {
                this.getLogger().log(java.util.logging.Level.WARNING, "Cannot complete pending configuration reload", error);
            }
        }
        if (this.debug != null) this.debug.shutdown();
        if (this.recipeApi != null) Bukkit.getServicesManager().unregister(CerRecipeApi.class, this.recipeApi);
        if (this.recipeApi != null) this.recipeApi.shutdown();
        if (this.externalRecipes != null) this.externalRecipes.shutdown();
        if (this.menuPacks != null) this.menuPacks.shutdown();
        if (this.extensions != null) this.extensions.close();
        if (this.updates != null) this.updates.shutdown();
        try {
            Platform.current().shutdown();
        } catch (RuntimeException | LinkageError error) {
            this.getLogger().log(java.util.logging.Level.WARNING, "Cannot shut down platform backends", error);
        }
        // 先停止回调再清理回调可访问的状态。即使插件已禁用、无法再调度实体任务，
        // 尚未完成的清理屏障仍必须结束。
        if (this.tasks != null) this.tasks.shutdown();
        if (this.data != null) {
            this.data.detachListener();
        }
        this.shutdownBrowsers();
        if (this.navigationPersistence != null) this.navigationPersistence.close();
        if (this.playerPreferences != null) this.playerPreferences.close();
        if (this.metrics != null) this.metrics.shutdown();
        GuiSession.clearAll();
        instance = null;
        CompatibilityWarnings.clear();
        if (this.language != null) this.getLogger().info(this.language.text("logs.disabled"));
    }

    public void reloadSelf(Consumer<Boolean> completion) {
        this.runReload(Scope.ALL, completion, this::reloadAll);
    }

    public void reloadConfig(Consumer<Boolean> completion) {
        this.reloadConfigChanges(false, completion);
    }

    /**
     * 仅重载由配置驱动的运行状态；只有明确请求时才重建配方索引，
     * 普通菜单、搜索、快捷键和显示设置的变更不会触发完整索引重建。
     */
    public void reloadConfigChanges(boolean reloadRecipeIndex, Consumer<Boolean> completion) {
        this.runReload(Scope.CONFIG, completion, finish ->
            this.tasks.global(() -> this.reloadSettings(false, ok -> {
                if (!ok) {
                    finish.accept(false);
                    return;
                }
                this.reloadCraftEngineForRecipeBookResourceChange();
                if (reloadRecipeIndex) this.externalRecipes.reload(finish);
                else {
                    this.integrationPrompts.openPrompt();
                    finish.accept(true);
                }
            })));
    }

    public void reloadRecipes(Consumer<Boolean> completion) {
        if (this.extensions != null) this.extensions.checkWebPlugin();
        if (this.externalRecipes == null) {
            completion.accept(false);
            return;
        }
        this.runReload(Scope.RECIPE, completion, this.externalRecipes::reload);
    }

    /** 时间范围包括重建来源数据和发布新配方索引之间的间隔。 */
    public boolean isReloadInProgress() {
        return this.activeReloads.get() != 0;
    }

    private void runReload(Scope scope, Consumer<Boolean> completion, Consumer<Consumer<Boolean>> action) {
        this.activeReloads.incrementAndGet();
        AtomicBoolean completed = new AtomicBoolean();
        Consumer<Boolean> finish = success -> {
            if (!completed.compareAndSet(false, true)) return;
            this.activeReloads.decrementAndGet();
            try {
                // 设置应用和配方发布成功后的收尾工作均在全局调度器上执行。
                if (success && !this.stopping) Bukkit.getPluginManager().callEvent(new CerReloadCompleteEvent(scope));
            } finally {
                completion.accept(success);
            }
        };
        try {
            action.accept(finish);
        } catch (RuntimeException | LinkageError error) {
            this.getLogger().log(java.util.logging.Level.SEVERE, "Cannot start CER reload " + scope, error);
            finish.accept(false);
        }
    }

    private void reloadAll(Consumer<Boolean> completion) {
        this.tasks.global(() -> this.data.rebuild(true, ok -> {
            if (!ok) {
                completion.accept(false);
                return;
            }
            this.reloadCraftEngineForRecipeBookResourceChange();
            Consumer<Boolean> published = success -> {
                if (success) this.integrationPrompts.openPrompt();
                completion.accept(success);
            };
            if (this.externalRecipes.reexportOnReload()) {
                this.externalRecipes.reexportConfigured(report -> published.accept(report.failures().isEmpty()));
            } else {
                this.externalRecipes.reload(published);
            }
        }));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        BrowserService active = this.browser(event.getPlayer());
        if (active != null) active.rememberPlayer(event.getPlayer());
        for (BrowserService browser : this.menuBrowsers.values()) {
            browser.forgetPlayer(event.getPlayer());
            browser.recipes().cancelRotation(event.getPlayer());
        }
        GuiSession.clear(event.getPlayer());
    }

    /** 菜单清理完成后执行；资源和导航配置写入不会阻塞 tick 线程。 */
    public void reloadSettings(Consumer<Boolean> completion) {
        this.reloadSettings(true, completion);
    }

    public void reloadSettings(boolean reloadRecipeFiles, Consumer<Boolean> completion) {
        if (this.stopping) {
            completion.accept(false);
            return;
        }
        if (this.settingsReloading) {
            this.settingsReloadCompletion.whenComplete((ignored, error) ->
                    this.scheduleReloadStep(completion, () -> this.reloadSettings(reloadRecipeFiles, completion)));
            return;
        }
        this.settingsReloading = true;
        this.settingsProgress = this.progress.begin("config", "prepare");
        CompletableFuture<Boolean> running = new CompletableFuture<>();
        this.settingsReloadCompletion = running;
        java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean();
        Consumer<Boolean> finish = success -> {
            if (!completed.compareAndSet(false, true)) return;
            this.settingsProgress.finish(success);
            this.settingsReloading = false;
            this.activeSettingsReload = null;
            running.complete(success);
            completion.accept(success);
        };
        this.activeSettingsReload = finish;
        try {
            this.performSettingsReload(reloadRecipeFiles, finish);
        } catch (RuntimeException | LinkageError error) {
            this.reportReloadFailure(error, finish);
        }
    }

    private void performSettingsReload(boolean reloadRecipeFiles, Consumer<Boolean> completion) {
        long started = System.nanoTime();
        this.closeAllBrowsers().thenCompose(ignored -> this.navigationPersistence.flushAsync())
                .whenComplete((ignored, error) -> this.scheduleReloadStep(completion, () -> {
                    if (error != null) throw new IllegalStateException("Cannot close menus before reload", error);
                    this.prepareSettingsResources(reloadRecipeFiles, completion, started);
                }));
    }

    private void prepareSettingsResources(boolean reloadRecipeFiles, Consumer<Boolean> completion, long started) {
        this.settingsProgress.update("resources", 1, 3);
        CerConfig.reloadSharedSettings(this);
        boolean extensionsChanged = this.extensions != null && this.extensions.refreshIfChanged();
        if (extensionsChanged) {
            if (this.externalRecipes != null) this.externalRecipes.extensionsReloaded();
            this.language.setExtensionLanguageResources(this.extensions::languageResource);
            this.language.setIntegrationSources(this.extensions.languageSources());
        }
        this.language.loadAuto();
        var resources = this.bundledResources.prepareReload(this.extensions);
        this.tasks.async(() -> {
            try {
                if (!this.bundledResources.install(resources)) {
                    this.scheduleReloadStep(completion, () -> this.finishSettingsReload(false, completion));
                    return;
                }
                this.scheduleReloadStep(completion, () -> this.prepareMenuDocuments(
                        this.menuPacks.enabled(), reloadRecipeFiles || extensionsChanged,
                        completion, started));
            } catch (IOException | RuntimeException | LinkageError error) {
                this.scheduleReloadFailure(error, completion);
            }
        });
    }

    private void prepareMenuDocuments(List<String> packs, boolean reloadRecipeFiles,
                                      Consumer<Boolean> completion, long started) {
        this.settingsProgress.update("menus", 2, 3);
        this.tasks.async(() -> {
            try {
                MenuConfigLoader documents = new MenuConfigLoader(this);
                documents.prepare(packs, LanguageManager.supportedLocales());
                this.scheduleReloadStep(completion, () -> {
                    this.applyReloadedSettings(documents, reloadRecipeFiles);
                    this.diagnostics.record(Diagnostics.Operation.CONFIG_RELOAD, System.nanoTime() - started);
                    this.finishSettingsReload(true, completion);
                });
            } catch (RuntimeException | LinkageError error) {
                this.scheduleReloadFailure(error, completion);
            }
        });
    }

    private void scheduleReloadStep(Consumer<Boolean> completion, Runnable action) {
        if (this.stopping) {
            completion.accept(false);
            return;
        }
        try {
            this.tasks.global(() -> {
                if (this.stopping) {
                    completion.accept(false);
                    return;
                }
                try {
                    action.run();
                } catch (RuntimeException | LinkageError error) {
                    this.reportReloadFailure(error, completion);
                }
            });
        } catch (RuntimeException | LinkageError error) {
            this.reportReloadFailure(error, completion);
        }
    }

    private void scheduleReloadFailure(Throwable error, Consumer<Boolean> completion) {
        this.scheduleReloadStep(completion, () -> this.reportReloadFailure(error, completion));
    }

    private void reportReloadFailure(Throwable error, Consumer<Boolean> completion) {
        this.getLogger().log(java.util.logging.Level.SEVERE,
                "Cannot reload CraftEngineRecipe configuration", error);
        this.finishSettingsReload(false, completion);
    }

    private void finishSettingsReload(boolean success, Consumer<Boolean> completion) {
        completion.accept(success);
    }

    private void applyReloadedSettings(MenuConfigLoader documents, boolean reloadRecipeFiles) {
        Map<String, CerConfig> oldConfigs = this.menuConfigs;
        Map<String, Map<MenuView, CerConfig>> oldViews = this.menuViewConfigs;
        CerConfig oldConfig = this.config;
        try {
            this.loadMenuConfigs(documents, false);
            this.createBrowsers();
        } catch (RuntimeException | LinkageError error) {
            this.menuConfigs = oldConfigs;
            this.menuViewConfigs = oldViews;
            this.config = oldConfig;
            throw error;
        }
        if (this.workstationConfig != null) this.workstationConfig.load();
        if (this.folders != null) this.folders.load();
        if (this.integrationSettings != null) this.integrationSettings.reload();
        if (this.categoryPrompts != null) this.categoryPrompts.reloadPresets();
        this.reloadPlayerPreferences();
        if (this.recipeBook != null) this.recipeBook.syncQueryRecipe();
        if (this.externalRecipes != null) {
            this.externalRecipes.reloadPolling();
            if (reloadRecipeFiles) this.externalRecipes.reload();
        }
        this.metrics.reload();
        this.updates.reload();
        new CerCommand(this).register();
    }

    public NavigationPersistence navigationPersistence() { return this.navigationPersistence; }

    public boolean settingsReloading() { return this.settingsReloading; }

    private void reloadCraftEngineForRecipeBookResourceChange() {
        if (!this.bundledResources.consumeRecipeBookCraftingChanged()) return;
        String command = this.getConfig().getString("menu-packs.reload-command", "ce reload all");
        if (command == null || command.isBlank()) return;
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    public Diagnostics diagnostics() { return this.diagnostics; }

    public DebugService debug() { return this.debug; }

    public TaskDispatcher tasks() { return this.tasks; }

    public LanguageManager lang() {
        return this.language;
    }

    public LanguageManager.Localized lang(Player player) {
        if (player == null || this.playerPreferences == null) {
            return this.language.view(this.language.locale());
        }
        String locale = this.playerPreferences.language(player.getUniqueId(), this.language.locale());
        return this.language.view(locale);
    }

    public CerConfig config() {
        return this.config;
    }

    public CraftEngineData data() {
        return this.data;
    }

    public RecipeIndex recipeIndex() {
        return this.recipeIndex;
    }

    public NavigationFolders folders() { return this.folders; }

    public WorkstationConfig workstationConfig() {
        return this.workstationConfig;
    }

    public IntegrationSettings integrations() {
        return this.integrationSettings;
    }

    public IntegrationPromptService integrationPrompts() {
        return this.integrationPrompts;
    }

    public ExtensionManager extensions() {
        return this.extensions;
    }

    public CategoryApplyPromptService categoryPrompts() {
        return this.categoryPrompts;
    }

    public ExternalRecipeService externalRecipes() { return this.externalRecipes; }

    public CerRecipeApiService recipeApi() { return this.recipeApi; }

    public MenuPackManager menuPacks() { return this.menuPacks; }

    public Path jarPath() { return this.getFile().toPath(); }

    public BrowserService browser() {
        return this.browserService;
    }

    public BrowserService browser(Player player) {
        if (player == null || this.playerPreferences == null || !this.playerPreferences.enabled()) {
            return this.browserService;
        }
        String pack = this.playerPreferences.menuPack(player.getUniqueId());
        BrowserService selected = this.menuBrowsers.get(
                browserKey(pack, this.lang(player).locale()));
        return selected == null ? this.browserService : selected;
    }

    public BrowserService browser(String menuPack) {
        return this.browser(menuPack, this.language.locale());
    }

    public BrowserService browser(String menuPack, String locale) {
        return this.menuBrowsers.get(browserKey(menuPack, LanguageManager.supportedLocale(locale)));
    }

    public Map<String, BrowserService> browsers() {
        return Map.copyOf(this.menuBrowsers);
    }

    public GuiSessionStore sessions() {
        return this.sessions;
    }

    public PlayerPreferences playerPreferences() {
        return this.playerPreferences;
    }

    public RecipeBookService recipeBook() {
        return this.recipeBook;
    }

    public String menuPackDisplayName(String pack) {
        return this.menuPackDisplayName(pack, this.language.locale());
    }

    public String menuPackDisplayName(String pack, String locale) {
        CerConfig menu = this.menuConfigs.get(browserKey(pack, LanguageManager.supportedLocale(locale)));
        return menu == null ? pack : menu.menuDisplayName();
    }

    public CompletableFuture<Void> closeAllBrowsers() {
        List<CompletableFuture<Void>> pending = new ArrayList<>();
        for (BrowserService browser : this.menuBrowsers.values()) pending.add(browser.closeAll());
        return CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new));
    }

    private int viewerCount() {
        return this.menuBrowsers.values().stream().mapToInt(BrowserService::viewerCount).sum();
    }

    private int pendingActionCount() {
        return this.menuBrowsers.values().stream().mapToInt(BrowserService::pendingActionCount).sum();
    }

    private void loadMenuConfigs() {
        this.loadMenuConfigs(new MenuConfigLoader(this), true);
    }

    private void loadMenuConfigs(MenuConfigLoader documents, boolean reloadSharedSettings) {
        Map<String, CerConfig> defaults = new LinkedHashMap<>();
        Map<String, Map<MenuView, CerConfig>> viewConfigs = new LinkedHashMap<>();
        boolean sharedSettingsLoaded = !reloadSharedSettings;
        for (String locale : LanguageManager.supportedLocales()) {
            LanguageManager.Localized language = this.language.view(locale);
            for (String pack : this.menuPacks.enabled()) {
                String key = browserKey(pack, locale);
                try {
                    Map<MenuView, CerConfig> views = new java.util.EnumMap<>(MenuView.class);
                    for (MenuView view : MenuView.values()) {
                        CerConfig menuConfig = new CerConfig(this, pack, view, language, documents);
                        menuConfig.load(!sharedSettingsLoaded);
                        sharedSettingsLoaded = true;
                        views.put(view, menuConfig);
                    }
                    defaults.put(key, views.get(MenuView.NAMESPACES));
                    viewConfigs.put(key, Map.copyOf(views));
                } catch (RuntimeException | LinkageError error) {
                    this.getLogger().warning("Cannot load menu pack " + key + ": " + error.getMessage());
                }
            }
        }
        if (defaults.isEmpty()) {
            for (String locale : LanguageManager.supportedLocales()) {
                Map<MenuView, CerConfig> views = new java.util.EnumMap<>(MenuView.class);
                LanguageManager.Localized language = this.language.view(locale);
                for (MenuView view : MenuView.values()) {
                    CerConfig fallback = new CerConfig(this,
                            ResourcePackInstaller.MENU_CUTE_DIRECTORY, view, language, documents);
                    fallback.load(!sharedSettingsLoaded);
                    sharedSettingsLoaded = true;
                    views.put(view, fallback);
                }
                defaults.put(browserKey(ResourcePackInstaller.MENU_CUTE_DIRECTORY, locale),
                        views.get(MenuView.NAMESPACES));
                viewConfigs.put(browserKey(ResourcePackInstaller.MENU_CUTE_DIRECTORY, locale),
                        Map.copyOf(views));
            }
        }
        this.menuConfigs = java.util.Collections.unmodifiableMap(defaults);
        this.menuViewConfigs = java.util.Collections.unmodifiableMap(viewConfigs);
        String defaultPack = this.menuPacks.defaultPack();
        String defaultKey = browserKey(defaultPack, this.language.locale());
        if (!defaults.containsKey(defaultKey)) defaultKey = defaults.keySet().iterator().next();
        this.config = defaults.get(defaultKey);
    }

    private void reloadPlayerPreferences() {
        if (this.playerPreferences != null) {
            this.playerPreferences.reload(this.getConfig(), this.menuPacks.enabled());
        }
    }

    private void createBrowsers() {
        Map<String, BrowserService> browsers = new LinkedHashMap<>();
        for (var entry : this.menuConfigs.entrySet()) {
            try {
                browsers.put(entry.getKey(), new BrowserService(this,
                        this.menuViewConfigs.get(entry.getKey()), this.data, this.recipeIndex));
            } catch (RuntimeException | LinkageError error) {
                this.getLogger().warning("Cannot create menu browser " + entry.getKey() + ": " + error.getMessage());
            }
        }
        if (browsers.isEmpty()) {
            Map<MenuView, CerConfig> fallbackViews = this.menuViewConfigs.values().iterator().next();
            browsers.put(browserKey(ResourcePackInstaller.MENU_CUTE_DIRECTORY, this.language.locale()),
                    new BrowserService(this, fallbackViews, this.data, this.recipeIndex));
        }
        String defaultPack = this.menuPacks.defaultPack();
        String defaultKey = browserKey(defaultPack, this.language.locale());
        if (!browsers.containsKey(defaultKey)) defaultKey = browsers.keySet().iterator().next();
        Map<String, BrowserService> previous = this.menuBrowsers;
        this.menuBrowsers = java.util.Collections.unmodifiableMap(browsers);
        this.config = this.menuConfigs.get(defaultKey);
        this.browserService = browsers.get(defaultKey);
        for (BrowserService browser : previous.values()) browser.shutdown();
    }

    private void shutdownBrowsers() {
        for (BrowserService browser : this.menuBrowsers.values()) browser.shutdown();
        this.menuBrowsers = Map.of();
        this.menuConfigs = Map.of();
        this.menuViewConfigs = Map.of();
        this.browserService = null;
        this.config = null;
    }

    public PluginDialogs dialogs() {
        return this.dialogs;
    }

    private static String browserKey(String menuPack, String locale) {
        return menuPack + "\u0000" + LanguageManager.supportedLocale(locale);
    }

    public static MiniMessage mini() {
        return MiniMessageHolder.INSTANCE;
    }

    private static final class MiniMessageHolder {
        private static final MiniMessage INSTANCE = MiniMessage.builder().build();

        private MiniMessageHolder() {
        }
    }
}
