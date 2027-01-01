package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.gui.AdminProgress;
import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.platform.Platform;
import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import net.momirealms.craftengine.core.util.Key;
import dev.che1s.craftenginerecipe.api.internal.ApiRecipeCompiler;
import dev.che1s.craftenginerecipe.config.IntegrationSettings;
import dev.che1s.craftenginerecipe.recipe.io.CustomRecipeLoader;
import dev.che1s.craftenginerecipe.recipe.io.ItemAliasMappings;
import dev.che1s.craftenginerecipe.recipe.io.RecipeFileExporter;
import dev.che1s.craftenginerecipe.recipe.io.RecipeFiles;
import dev.che1s.craftenginerecipe.util.ItemBridge;
import dev.che1s.craftenginerecipe.debug.Diagnostics;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * 发布 recipes/ 中的配方。受支持的集成交互只在生成缺失来源目录时读取一次；
 * 生成后绝不会继续把来源插件的实时管理器作为运行时配方来源。
 *
 * <p>文件监视在异步定时器上比较轻量指纹；YAML 读取和解析也留在异步线程，
 * Bukkit 物品转换在全局线程按时间预算分批执行，纯文本索引异步编译后原子发布。连续两次轮询看到相同
 * 指纹后才重载，以减少编辑器保存时产生的重复刷新。</p>
 */
public final class ExternalRecipeService implements Listener {
    private final CraftEngineRecipePlugin plugin;
    private final RecipeExportCoordinator exports;
    private final Path sourceDirectoryRegistry;
    private final Map<String, Adapter> adapters = new ConcurrentHashMap<>();
    private final Map<String, String> failures = new ConcurrentHashMap<>();
    private volatile ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.EMPTY;
    private volatile ItemAliasMappings itemAliasMappings = ItemAliasMappings.empty();
    private volatile Set<String> itemNamespaces = Set.of();
    private volatile long generation;
    private volatile boolean stopped;
    private volatile Map<String, String> lastFileState = Map.of();
    private volatile CustomRecipeLoader.PreparedDocuments parsedDocuments =
            CustomRecipeLoader.PreparedDocuments.EMPTY;
    private volatile Map<String, String> sourceDirectories = Map.of();
    private volatile Set<String> enabledSourceDirectories = Set.of();
    private Map<String, String> pendingFileState;
    private ScheduledTask pollTask;
    private volatile boolean automaticReload;
    private final AtomicBoolean sourceCheckScheduled = new AtomicBoolean();
    private final AtomicBoolean sourcesSettled = new AtomicBoolean();
    private final AtomicInteger sourceCheckTicks = new AtomicInteger();
    private final AtomicBoolean reloadScheduled = new AtomicBoolean();
    private final AtomicBoolean loadInProgress = new AtomicBoolean();
    private final AtomicLong loadRevision = new AtomicLong();
    private final AtomicBoolean apiRefreshScheduled = new AtomicBoolean();
    private final Set<Runnable> pendingLoads = ConcurrentHashMap.newKeySet();

    public ExternalRecipeService(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
        this.sourceDirectoryRegistry = plugin.getDataFolder().toPath().resolve("extdata/common/source-directories.yml");
        this.sourceDirectories = this.readSourceDirectories();
        this.exports = new RecipeExportCoordinator(plugin, new RecipeExportCoordinator.Sources() {
            @Override public boolean enabled(String id) {
                var provider = plugin.extensions().provider(id);
                return sourceEnabled(id) && provider != null && plugin.extensions().isInstalled(provider);
            }
            @Override public RecipeSource source(String id) { return recipeSource(id); }
            @Override public String outputDirectory(RecipeSource source) throws IOException {
                return safeOutputDirectory(source);
            }
            @Override public boolean directoryEnabled(String output) {
                return enabledSourceDirectories.contains(output);
            }
            @Override public void failed(String id, Throwable error) { warn(id, error); }
            @Override public void exported(String id, RecipeSource source, RecipeFileExporter.Result result) {
                adapters.computeIfPresent(id, (key, adapter) -> adapter.source() == source ? null : adapter);
                failures.remove(id);
                if (result.installed()) plugin.getLogger().info(plugin.lang().text("logs.recipe-source-exported",
                        "source", plugin.extensions().displayName(id),
                        "files", String.valueOf(result.files()), "count", String.valueOf(result.recipes())));
            }
        });
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, this.plugin);
        this.discover();
        // 来源插件和 CraftEngine 可能晚于 CER 启用。下方首次就绪的
        // 来源检查会完成首次发布，即使已关闭文件监听也是如此。
        this.startPolling();
    }

    /** 手动执行 /cer reload recipe 时重载文件，并只重试仍然缺失的来源导出。 */
    public void reload() {
        this.reload(ignored -> {});
    }

    /** 重载配方文件，并报告本次最新索引是否成功发布。 */
    public void reload(Consumer<Boolean> completion) {
        this.plugin.tasks().global(() -> {
            if (this.stopped) {
                completion.accept(false);
                return;
            }
            this.sourcesSettled.set(false);
            this.sourceCheckTicks.set(0);
            this.exports.invalidate();
            this.discover();
            this.exportMissingSources(() -> this.reloadFiles(true, List.of(), completion));
        });
    }

    /** API 注册集合变化时的轻量刷新；文件加载和快照发布仍受同一套校验保护。 */
    public void reloadApi() {
        if (this.stopped || !this.apiRefreshScheduled.compareAndSet(false, true)) return;
        try {
            this.plugin.tasks().globalLater(() -> {
                this.apiRefreshScheduled.set(false);
                if (!this.stopped) this.reloadFiles(false);
            }, 1);
        } catch (IllegalPluginAccessException ignored) {
            this.apiRefreshScheduled.set(false);
        }
    }

    public boolean reexportOnReload() {
        // 首份快照应读取磁盘上已有的文件。在首次构建期间导出
        // 在线来源会改写这些文件，进而导致
        // 索引反复重建，使浏览器长时间显示零条配方。
        return !this.snapshot.entries().isEmpty() && !this.reexportSources(true).isEmpty();
    }

    public void reexportConfigured(Consumer<ExportReport> completion) {
        this.reexport(this.availableForReexport(this.reexportSources(true)), completion);
    }

    /** CraftEngine 重载完成后，仅刷新配置允许自动重建的来源。 */
    public void reexportAfterCraftEngineReload() {
        if (this.snapshot.entries().isEmpty()) return;
        List<String> requested = this.availableForReexport(this.reexportSources(false));
        if (!requested.isEmpty()) this.reexport(requested, ignored -> {});
    }

    /** 配置中的启用状态变化后，重新读取现有 recipes/，不强制执行来源导出。 */
    public void reloadIndex() {
        this.plugin.tasks().global(() -> {
            this.exports.invalidate();
            this.discover();
            this.reloadFiles(false);
        });
    }

    /**
     * 扩展类加载器已经整体替换后，丢弃所有旧 Provider/Source 句柄并重新绑定。
     * 调用方应在全局区域线程执行，并在返回后重建配方索引。
     */
    public void extensionsReloaded() {
        if (this.stopped) return;
        this.exports.invalidate();
        this.adapters.clear();
        this.failures.clear();
        this.sourcesSettled.set(false);
        this.sourceCheckTicks.set(0);
        this.discover();
    }

    /** 指令入口：先采集数据，再仅替换调用方请求的来源目录。 */
    public void reexport(Collection<String> requested, Consumer<ExportReport> completion) {
        this.plugin.tasks().global(() -> {
            this.discover();
            this.exports.export(requested, false, report ->
                    this.reloadFiles(false, List.of(), published -> {
                        if (published) {
                            completion.accept(report);
                        } else {
                            Map<String, String> errors = new LinkedHashMap<>(report.failures());
                            errors.put("recipes", "Recipe index was not published");
                            completion.accept(new ExportReport(report.sources(), report.files(), report.recipes(),
                                    report.bySource(), Map.copyOf(errors)));
                        }
                    }));
        });
    }

    private List<String> reexportSources(boolean onPluginReload) {
        LinkedHashSet<String> requested = new LinkedHashSet<>();
        for (String source : this.plugin.extensions().ids()) {
            if (!this.sourceEnabled(source)) continue;
            boolean enabled = onPluginReload
                    ? this.plugin.integrations().reexportOnReload(source)
                    : this.plugin.integrations().reexportOnCeReload(source);
            if (enabled) requested.add(source);
        }
        return List.copyOf(requested);
    }

    /** 即使对应插件未加载，已配置的适配仍可提供先前保存的配方。 */
    private List<String> availableForReexport(List<String> configured) {
        List<String> available = new ArrayList<>();
        for (String id : configured) {
            String problem = this.plugin.extensions().installationProblem(id);
            if (problem == null) available.add(id);
            else this.plugin.getLogger().info(this.plugin.lang().text(
                    "logs.recipe-source-export-skipped", "source", id, "reason", problem));
        }
        return available;
    }

    static int workstationCount(Collection<DisplayRecipe> recipes) {
        return (int) recipes.stream().map(recipe -> recipe.workstation().id()).distinct().count();
    }

    private Adapter adapter(String sourceId) {
        return this.adapters.get(sourceId);
    }

    private RecipeSource recipeSource(String sourceId) {
        Adapter adapter = this.adapter(sourceId);
        if (adapter != null && this.sourceEnabled(sourceId)) return adapter.source();
        return null;
    }

    private String safeOutputDirectory(RecipeSource source) throws IOException {
        String output = source.outputDirectory();
        if (output == null || output.isBlank() || output.startsWith(".")
                || output.contains("..") || output.contains("/")
                || output.contains("\\")) {
            throw new IOException("invalid source output directory: " + output);
        }
        Path target = this.recipesDirectory().resolve(output).normalize();
        if (!target.startsWith(this.recipesDirectory().normalize())) {
            throw new IOException("invalid source output directory: " + output);
        }
        String owner = this.sourceDirectories.get(output);
        if (owner != null && !owner.equals(source.id())) {
            throw new IOException("source output directory " + output + " is owned by " + owner);
        }
        return output;
    }

    private void startPolling() {
        this.automaticReload = this.plugin.getConfig().getBoolean("recipes.auto-reload", true);
        long interval = Math.max(10, Math.min(200,
                this.plugin.getConfig().getLong("recipes.poll-interval", 20)));
        this.pollTask = this.plugin.tasks().asyncTimer(this::pollAsync,
                interval * 50L, interval * 50L, TimeUnit.MILLISECONDS);
    }

    /** 应用修改后的文件监视间隔，无需重载配方数据。 */
    public void reloadPolling() {
        if (this.stopped) return;
        if (this.pollTask != null) this.pollTask.cancel();
        this.startPolling();
    }

    private boolean readyToPoll() {
        return !this.stopped && this.plugin.isEnabled() && this.plugin.data().isReady()
                && !this.exports.inProgress() && !this.loadInProgress.get();
    }

    private void pollAsync() {
        if (!this.readyToPoll()) return;
        long revision = this.loadRevision.get();
        if (!this.sourcesSettled.get()
                && Math.floorMod(this.sourceCheckTicks.getAndIncrement(), 20) == 0
                && this.sourceCheckScheduled.compareAndSet(false, true)) {
            this.plugin.tasks().global(() -> {
                if (this.readyToPoll() && !this.sourcesSettled.get() && this.loadRevision.get() == revision)
                    this.exportMissingSources(() -> this.sourceCheckScheduled.set(false), true);
                else this.sourceCheckScheduled.set(false);
            });
            return;
        }
        if (!this.automaticReload || this.sourceCheckScheduled.get() || this.generation == 0 && !this.sourcesSettled.get()) return;
        Map<String, String> next = this.fileState();
        if (next.equals(this.lastFileState)) {
            this.pendingFileState = null;
            return;
        }
        // 合并编辑器连续写入产生的事件。在全局线程重新检查修订号，
        // 因为计算文件指纹期间可能已有导出或加载任务开始。
        if (next.equals(this.pendingFileState) && this.reloadScheduled.compareAndSet(false, true)) {
            this.plugin.tasks().global(() -> {
                if (this.readyToPoll() && !this.sourceCheckScheduled.get() && this.loadRevision.get() == revision
                        && !next.equals(this.lastFileState)) {
                    this.reloadFiles(false, changedFiles(this.lastFileState, next), ignored -> this.reloadScheduled.set(false));
                } else this.reloadScheduled.set(false);
            });
        }
        this.pendingFileState = next;
    }

    private void exportMissingSources(Runnable completion) {
        this.exportMissingSources(completion, false);
    }

    private void exportMissingSources(Runnable completion, boolean reloadExportedFiles) {
        if (this.stopped || !this.plugin.data().isReady()) {
            completion.run();
            return;
        }
        List<String> missingCandidates = List.copyOf(this.adapters.keySet()).stream()
                .filter(this::sourceEnabled).filter(this::exportMissing).toList();
        this.exports.export(missingCandidates, true, report -> {
            this.sourcesSettled.set(report.failures().isEmpty() && this.plugin.data().isReady());
            if (reloadExportedFiles && (report.sources() > 0 || this.generation == 0)) {
                this.reloadFiles(this.generation == 0, List.of(), ignored -> completion.run());
            } else completion.run();
        });
    }

    static boolean hasExportedRecipeFiles(Path directory) throws IOException {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return false;
        try (var paths = Files.walk(directory)) {
            return paths.anyMatch(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    && RecipeFiles.isRecipe(directory.relativize(path)));
        }
    }

    private void reloadFiles(boolean initial) {
        this.reloadFiles(initial, List.of(), null);
    }

    private void reloadFiles(boolean initial, List<String> changedFiles) {
        this.reloadFiles(initial, changedFiles, null);
    }

    /**
     * 异步读取 YAML，回到全局线程创建 Bukkit 物品并发布完整快照。
     * 调用入口只需完成轻量的配置/文件准备；completion 在本次加载结束或失效后执行。
     */
    private void reloadFiles(boolean initial, List<String> changedFiles, Consumer<Boolean> completion) {
        if (this.stopped) {
            if (completion != null) completion.accept(false);
            return;
        }
        Set<String> enabledDirectories = this.enabledSourceDirectories;
        CustomRecipeLoader loader = new CustomRecipeLoader(this.plugin.getDataFolder().toPath(),
                this.sourceDirectories, enabledDirectories::contains);
        long revision = this.loadRevision.incrementAndGet();
        var progress = this.plugin.progress().begin("recipes", "read");
        this.loadInProgress.set(true);
        AtomicBoolean completed = new AtomicBoolean();
        Runnable[] handle = new Runnable[1];
        Consumer<Boolean> finish = success -> this.completeLoad(revision, completed, handle, ok -> {
            progress.finish(ok);
            if (completion != null) completion.accept(ok);
        }, success);
        handle[0] = () -> finish.accept(false);
        this.pendingLoads.add(handle[0]);
        String locale = this.plugin.lang().locale();
        var api = this.plugin.recipeApi();
        try {
            this.plugin.tasks().async(() -> {
                if (!this.isCurrentLoad(revision)) {
                    finish.accept(false);
                    return;
                }
                Map<String, String> nextFileState = this.fileState();
                Set<String> actualChanges = new LinkedHashSet<>(
                        changedFiles(this.lastFileState, nextFileState));
                actualChanges.addAll(changedFiles);
                CustomRecipeLoader.PreparedDocuments nextDocuments;
                List<ApiRecipeCompiler.CompiledRecipe> apiRecipes;
                try {
                    try (var timing = this.plugin.diagnostics().measure(
                            Diagnostics.Operation.RECIPE_PARSE)) {
                        nextDocuments = loader.readDocuments(actualChanges,
                                initial ? null : this.parsedDocuments);
                        // API 模型仅包含 ID 和不可变文本，编译过程无需占用 Bukkit 线程。
                        apiRecipes = api == null ? List.of() : api.compile(locale);
                    }
                } catch (IOException | RuntimeException | LinkageError error) {
                    this.finishFailedLoad(revision, nextFileState, error, finish);
                    return;
                }
                if (!this.isCurrentLoad(revision)) {
                    finish.accept(false);
                    return;
                }
                try {
                    this.plugin.tasks().global(() -> {
                        if (!this.isCurrentLoad(revision)) {
                            finish.accept(false);
                            return;
                        }
                        try {
                            new Publication(revision, initial, List.copyOf(actualChanges), nextFileState,
                                    loader.beginBuild(nextDocuments), nextDocuments, apiRecipes, finish, progress).run();
                        } catch (RuntimeException | LinkageError error) {
                            finishFailedLoad(revision, nextFileState, error, finish);
                        }
                    });
                } catch (IllegalPluginAccessException ignored) {
                    finish.accept(false);
                }
            });
        } catch (IllegalPluginAccessException ignored) {
            finish.accept(false);
        }
    }

    private void completeLoad(long revision, AtomicBoolean completed, Runnable[] handle,
                              Consumer<Boolean> completion, boolean success) {
        if (!this.stopped && !Platform.current().capabilities().isGlobalTickThread()) {
            try {
                boolean result = success;
                this.plugin.tasks().global(() -> this.completeLoad(revision, completed, handle, completion, result));
                return;
            } catch (IllegalPluginAccessException ignored) {
                success = false;
            }
        }
        if (!completed.compareAndSet(false, true)) return;
        this.pendingLoads.remove(handle[0]);
        if (this.loadRevision.get() == revision) this.loadInProgress.set(false);
        if (completion != null) {
            try {
                completion.accept(success && !this.stopped);
            } catch (RuntimeException | LinkageError error) {
                this.plugin.getLogger().log(java.util.logging.Level.WARNING,
                        "Cannot complete recipe reload callback", error);
            }
        }
    }

    private void finishFailedLoad(long revision, Map<String, String> fileState,
                                  Throwable error, Consumer<Boolean> completion) {
        if (!this.isCurrentLoad(revision)) {
            completion.accept(false);
            return;
        }
        try {
            this.plugin.tasks().global(() -> {
                if (this.isCurrentLoad(revision)) {
                    this.lastFileState = fileState;
                    this.warn("recipes", error);
                }
                completion.accept(false);
            });
        } catch (IllegalPluginAccessException ignored) {
            completion.accept(false);
        }
    }

    /** 在全局调度器上处理注册表与物品，在 tick 线程之外建立文本索引。 */
    private final class Publication implements Runnable {
        private final long revision;
        private final boolean initial;
        private final List<String> changedFiles;
        private final Map<String, String> fileState;
        private final CustomRecipeLoader.BuildCursor files;
        private final CustomRecipeLoader.PreparedDocuments parsed;
        private final Iterator<ApiRecipeCompiler.CompiledRecipe> api;
        private final Consumer<Boolean> finish;
        private final ExternalRecipeSnapshot.Builder indexes = new ExternalRecipeSnapshot.Builder(ItemBridge::sourceStack);
        private final long started = System.nanoTime();
        private long captureNanos;
        private int fileRecipes;
        private final AdminProgress.Job progress;
        private final int apiCount;
        private int processedApi;

        private Publication(long revision, boolean initial, List<String> changedFiles,
                            Map<String, String> fileState, CustomRecipeLoader.BuildCursor files,
                            CustomRecipeLoader.PreparedDocuments parsed,
                            List<ApiRecipeCompiler.CompiledRecipe> api, Consumer<Boolean> finish,
                            AdminProgress.Job progress) {
            this.progress = progress;
            this.apiCount = api.size();
            this.revision = revision;
            this.initial = initial;
            this.changedFiles = changedFiles;
            this.fileState = fileState;
            this.files = files;
            this.parsed = parsed;
            this.api = api.iterator();
            this.finish = finish;
        }

        @Override
        public void run() {
            if (!isCurrentLoad(this.revision)) {
                this.finish.accept(false);
                return;
            }
            long batchStarted = System.nanoTime();
            try {
                int remaining = 32;
                do {
                    if (!this.files.complete()) {
                        for (var loaded : this.files.advanceEntries(1, 2_000_000L)) {
                            this.indexes.add(new RecipeEntry(loaded.owner(), null, loaded.display(), () -> !stopped,
                                    loaded.stationOwner()));
                            ++this.fileRecipes;
                        }
                    } else if (this.api.hasNext()) {
                        ApiRecipeCompiler.CompiledRecipe recipe = this.api.next();
                        ++this.processedApi;
                        this.indexes.add(new RecipeEntry("api:" + recipe.source(), null,
                                this.files.itemAliasMappings().resolveRecipe(recipe.display()), () -> !stopped));
                    } else {
                        this.captureNanos += System.nanoTime() - batchStarted;
                        this.compile();
                        return;
                    }
                } while (--remaining > 0 && System.nanoTime() - batchStarted < 2_000_000L);
                this.captureNanos += System.nanoTime() - batchStarted;
                this.progress.update("index", this.files.processed() + this.processedApi, this.files.total() + this.apiCount);
                plugin.tasks().globalLater(this, 1);
            } catch (IOException | RuntimeException | LinkageError error) {
                finishFailedLoad(this.revision, this.fileState, error, this.finish);
            }
        }

        private void compile() {
            this.progress.update("compile", 0, 0);
            plugin.tasks().async(() -> {
                if (!isCurrentLoad(this.revision)) {
                    this.finish.accept(false);
                    return;
                }
                long indexStarted = System.nanoTime();
                try {
                    ExternalRecipeSnapshot.Prepared prepared = this.indexes.prepare(plugin.data()::localizedItemNames);
                    ExternalRecipeSnapshot next = prepared.compile();
                    try {
                        ItemDataRegistry.persist(plugin.getDataFolder().toPath().resolve("item"), prepared.itemDataRecords(),
                                () -> isCurrentLoad(this.revision));
                    } catch (IOException error) {
                        plugin.getLogger().warning("Could not save item data registry: " + error.getMessage());
                    }
                    Set<String> namespaces = new LinkedHashSet<>();
                    next.items().values().forEach(item -> namespaces.add(itemNamespace(item)));
                    Set<String> nextNamespaces = Set.copyOf(namespaces);
                    long indexNanos = System.nanoTime() - indexStarted;
                    plugin.tasks().global(() -> {
                        boolean published = false;
                        try {
                            if (!isCurrentLoad(this.revision)) return;
                            boolean namespacesChanged = !itemNamespaces.equals(nextNamespaces);
                            itemAliasMappings = this.files.itemAliasMappings();
                            snapshot = next;
                            itemNamespaces = nextNamespaces;
                            lastFileState = this.fileState;
                            parsedDocuments = this.parsed;
                            ++generation;
                            if (plugin.recipeIndex() != null) plugin.recipeIndex().syncWorkstations();
                            if (namespacesChanged && plugin.categoryPrompts() != null) plugin.categoryPrompts().requestPrompt();
                            failures.remove("recipes");
                            plugin.diagnostics().record(Diagnostics.Operation.RECIPE_INDEX_PUBLISH,
                                    this.captureNanos + indexNanos);
                            plugin.diagnostics().record(Diagnostics.Operation.SOURCE_REFRESH,
                                    System.nanoTime() - this.started);
                            String files = this.changedFiles.isEmpty() ? "-" : summarizeFiles(this.changedFiles);
                            plugin.getLogger().info(plugin.lang().text(this.initial
                                            ? "logs.recipe-source-ready" : "logs.recipe-files-reloaded",
                                    "source", "recipes", "count", String.valueOf(this.fileRecipes), "files", files));
                            published = true;
                        } catch (RuntimeException | LinkageError error) {
                            warn("recipes", error);
                        } finally {
                            this.finish.accept(published);
                        }
                    });
                } catch (IllegalPluginAccessException ignored) {
                    this.finish.accept(false);
                } catch (RuntimeException | LinkageError error) {
                    finishFailedLoad(this.revision, this.fileState, error, this.finish);
                }
            });
        }
    }

    private boolean isCurrentLoad(long revision) {
        return !this.stopped && this.loadRevision.get() == revision;
    }

    private Map<String, String> fileState() {
        Path directory = this.recipesDirectory();
        if (!Files.isDirectory(directory)) return Map.of();
        Map<String, String> state = new LinkedHashMap<>();
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(this::isRecipeFile).sorted().toList()) {
                state.put(directory.relativize(path).toString().replace('\\', '/'),
                        // 修改时间与大小足以识别正常编辑；内容哈希会在每次轮询时造成不必要的 I/O。
                        Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS).toMillis()
                                + ":" + Files.size(path));
            }
        } catch (IOException error) {
            this.warn("recipes-watch", error);
        }
        return Map.copyOf(state);
    }

    private static List<String> changedFiles(Map<String, String> before, Map<String, String> after) {
        LinkedHashSet<String> changed = new LinkedHashSet<>();
        before.forEach((path, state) -> {
            if (!state.equals(after.get(path))) changed.add(path);
        });
        after.keySet().forEach(path -> {
            if (!before.containsKey(path)) changed.add(path);
        });
        return List.copyOf(changed);
    }

    private static String summarizeFiles(List<String> files) {
        if (files.size() <= 20) return String.join(", ", files);
        return String.join(", ", files.subList(0, 20)) + " (+" + (files.size() - 20) + ")";
    }

    private boolean isRecipeFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (!name.endsWith(".yml") && !name.endsWith(".yaml")) return false;
        Path relative = this.recipesDirectory().relativize(path);
        if (relative.getNameCount() > 1) {
            String source = relative.getName(0).toString().toLowerCase(java.util.Locale.ROOT);
            if (this.sourceDirectories.containsKey(source)
                    && !this.enabledSourceDirectories.contains(source)) {
                return false;
            }
        }
        return RecipeFiles.isRecipe(relative);
    }

    private Path recipesDirectory() {
        return this.plugin.getDataFolder().toPath().resolve("recipes");
    }

    private void discover() {
        if (this.stopped) return;
        try {
            this.registerSourceDirectories();
        } catch (RuntimeException error) {
            this.warn("source-directories", error);
        }
        this.enabledSourceDirectories = Set.copyOf(this.sourceDirectories.keySet().stream()
                .filter(this::sourceDirectoryEnabled).toList());
        this.adapters.entrySet().removeIf(entry -> !this.sourceEnabled(entry.getKey()));
        this.attachProviders();
    }

    private void attachProviders() {
        for (RecipeSourceProvider provider : this.plugin.extensions().providers()) {
            String sourceId = provider.id();
            if (this.adapters.containsKey(sourceId) || !this.sourceEnabled(sourceId)) continue;
            Plugin source = this.plugin.extensions().requiredPlugin(provider);
            if (source == null && !provider.requiredPluginName().isBlank()) continue;
            try {
                RecipeSource adapter = provider.create(this.plugin.extensions().context(sourceId, source));
                if (adapter == null) {
                    throw new IllegalStateException("provider returned no source");
                }
                if (!sourceId.equals(adapter.id())) {
                    throw new IllegalStateException("provider id '" + sourceId
                            + "' returned source id '" + adapter.id() + "'");
                }
                String declaredDirectory = provider.outputDirectory();
                if (!declaredDirectory.equals(adapter.outputDirectory())) {
                    this.registerAdapterDirectory(sourceId, adapter.outputDirectory());
                }
                this.adapters.put(sourceId, new Adapter(source, adapter));
            } catch (RuntimeException | LinkageError error) {
                this.warn(sourceId, error);
            }
        }
    }

    private boolean sourceEnabled(String sourceId) {
        return this.plugin.extensions().sourceEnabled(sourceId);
    }

    private void registerSourceDirectories() {
        List<RecipeSourceProvider> providers = this.plugin.extensions().providers();
        Map<String, String> discovered = sourceDirectoryIndex(providers);
        LinkedHashMap<String, String> merged = new LinkedHashMap<>(this.sourceDirectories);
        for (var entry : discovered.entrySet()) {
            String previous = merged.putIfAbsent(entry.getKey(), entry.getValue());
            if (previous != null && !previous.equals(entry.getValue())) {
                throw new IllegalStateException("recipe output directory '" + entry.getKey()
                        + "' is owned by both " + previous + " and " + entry.getValue());
            }
        }
        Map<String, String> next = Map.copyOf(merged);
        if (!next.equals(this.sourceDirectories)) {
            this.sourceDirectories = next;
            this.persistSourceDirectories(next);
        }
    }

    private void registerAdapterDirectory(String sourceId, String outputDirectory) {
        if (outputDirectory == null || outputDirectory.isBlank()
                || outputDirectory.startsWith(".") || outputDirectory.contains("..")
                || outputDirectory.contains("/") || outputDirectory.contains("\\")) {
            throw new IllegalArgumentException("invalid source output directory: "
                    + outputDirectory + " for " + sourceId);
        }
        String owner = this.sourceDirectories.get(outputDirectory);
        if (owner != null && !owner.equals(sourceId)) {
            throw new IllegalStateException("recipe output directory '" + outputDirectory
                    + "' is owned by both " + owner + " and " + sourceId);
        }
        if (owner != null) return;
        LinkedHashMap<String, String> merged = new LinkedHashMap<>(this.sourceDirectories);
        merged.put(outputDirectory, sourceId);
        this.sourceDirectories = Map.copyOf(merged);
        LinkedHashSet<String> enabled = new LinkedHashSet<>(this.enabledSourceDirectories);
        enabled.add(outputDirectory);
        this.enabledSourceDirectories = Set.copyOf(enabled);
        this.persistSourceDirectories(this.sourceDirectories);
    }

    static Map<String, String> sourceDirectoryIndex(
            Collection<RecipeSourceProvider> providers) {
        LinkedHashMap<String, String> directories = new LinkedHashMap<>();
        for (RecipeSourceProvider provider : providers) {
            String sourceId = provider.id();
            String outputDirectory = provider.outputDirectory();
            if (outputDirectory == null || outputDirectory.isBlank()
                    || outputDirectory.startsWith(".") || outputDirectory.contains("..")
                    || outputDirectory.contains("/") || outputDirectory.contains("\\")) {
                throw new IllegalArgumentException("invalid source output directory: "
                        + outputDirectory + " for " + sourceId);
            }
            String previous = directories.putIfAbsent(outputDirectory, sourceId);
            if (previous != null && !previous.equals(sourceId)) {
                throw new IllegalArgumentException("source output directory '" + outputDirectory
                        + "' is declared by both " + previous + " and " + sourceId);
            }
        }
        return Map.copyOf(directories);
    }

    private Map<String, String> readSourceDirectories() {
        Path file = this.sourceDirectoryRegistry;
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return Map.of();
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(file.toFile());
            LinkedHashMap<String, String> directories = new LinkedHashMap<>();
            var section = yaml.getConfigurationSection("directories");
            if (section != null) {
                for (String source : section.getKeys(false)) {
                    String directory = section.getString(source, "").trim();
                    if (directory.isBlank() || directory.startsWith(".")
                            || directory.contains("..") || directory.contains("/")
                            || directory.contains("\\")) continue;
                    directories.put(directory, source);
                }
            }
            return Map.copyOf(directories);
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            this.plugin.getLogger().warning("Cannot read source directory registry " + file
                    + ": " + error.getMessage());
            return Map.of();
        }
    }

    private void persistSourceDirectories(Map<String, String> directories) {
        Path file = this.sourceDirectoryRegistry;
        try {
            Files.createDirectories(file.getParent());
            YamlConfiguration yaml = new YamlConfiguration();
            directories.entrySet().stream()
                    .sorted(Map.Entry.comparingByValue())
                    .forEach(entry -> yaml.set("directories." + entry.getValue(), entry.getKey()));
            Path temporary = Files.createTempFile(file.getParent(), ".source-directories-", ".tmp");
            try {
                Files.writeString(temporary, yaml.saveToString(), StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException error) {
            this.warn("source-directories", error);
        }
    }

    private boolean sourceDirectoryEnabled(String directory) {
        String source = this.sourceDirectories.get(directory);
        return source != null && this.sourceEnabled(source);
    }

    private boolean exportMissing(String sourceId) {
        return this.plugin.integrations().exportMissing(sourceId);
    }

    private void warn(String source, Throwable error) {
        this.plugin.diagnostics().increment(Diagnostics.Counter.RECIPE_LOAD_FAILED);
        String message = error.getMessage() == null ? error.toString() : error.getMessage();
        if (!message.equals(this.failures.put(source, message))) {
            this.plugin.getLogger().warning(this.plugin.lang().text("logs.recipe-source-failed",
                    "source", source, "error", message));
        }
    }

    @EventHandler
    public void onEnable(PluginEnableEvent event) {
        if (event.getPlugin() == this.plugin) return;
        this.plugin.tasks().global(() -> {
            this.attachProviders();
            this.sourcesSettled.set(false);
            this.sourceCheckTicks.set(0);
        });
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        this.exports.invalidate();
        this.adapters.entrySet().removeIf(entry -> entry.getValue().plugin() == event.getPlugin());
        if (this.plugin.recipeApi() != null) this.plugin.recipeApi().removeOwner(event.getPlugin());
    }

    /** 用于确定目录位置的命名空间。第三方来源仍使用各自的标识域。 */
    public static String itemNamespace(dev.che1s.craftenginerecipe.api.RecipeItem item) {
        if (!item.provider().equals("minecraft") && !item.provider().equals("craftengine")) return item.provider();
        int split = item.id().indexOf(':');
        return split < 0 ? item.provider() : item.id().substring(0, split);
    }

    public Set<String> itemNamespaces() {
        return this.itemNamespaces;
    }

    public Key resolveItemAddress(String address) {
        var item = this.itemAliasMappings.resolve(CerItemId.parse(address));
        return this.snapshot.canonicalItemKey(ExternalRecipeSnapshot.key(item));
    }

    public Key resolveItemKey(Key key) {
        return this.snapshot.canonicalItemKey(this.itemAliasMappings.resolveKey(key));
    }

    public ExternalRecipeSnapshot snapshot() {
        return this.snapshot;
    }

    public boolean loadInProgress() {
        return this.loadInProgress.get();
    }

    public boolean initialLoadPending() {
        return this.snapshot.entries().isEmpty() && this.loadInProgress.get();
    }

    public boolean sourcesSettled() {
        return this.sourcesSettled.get() && !this.exports.inProgress();
    }

    public Map<String, String> failures() {
        return Map.copyOf(this.failures);
    }

    /** Both a provider's declared directory and a live adapter's export path can belong to one source. */
    public Set<String> sourceDirectories(String sourceId) {
        return this.sourceDirectories.entrySet().stream()
                .filter(entry -> entry.getValue().equals(sourceId))
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public Set<String> enabledSourceDirectories() {
        return this.enabledSourceDirectories;
    }

    public long generation() {
        return this.generation;
    }

    public void shutdown() {
        this.stopped = true;
        this.exports.close();
        this.loadRevision.incrementAndGet();
        this.loadInProgress.set(false);
        this.apiRefreshScheduled.set(false);
        for (Runnable finish : List.copyOf(this.pendingLoads)) finish.run();
        if (this.pollTask != null) this.pollTask.cancel();
        HandlerList.unregisterAll(this);
        this.adapters.clear();
        this.parsedDocuments = CustomRecipeLoader.PreparedDocuments.EMPTY;
        this.snapshot = ExternalRecipeSnapshot.EMPTY;
        this.itemAliasMappings = ItemAliasMappings.empty();
        this.itemNamespaces = Set.of();
        ++this.generation;
    }

    private record Adapter(Plugin plugin, RecipeSource source) {
    }

    public record SourceReport(int files, int recipes, int workstations) {}

    public record ExportReport(int sources, int files, int recipes,
                               Map<String, SourceReport> bySource,
                               Map<String, String> failures) {}
}
