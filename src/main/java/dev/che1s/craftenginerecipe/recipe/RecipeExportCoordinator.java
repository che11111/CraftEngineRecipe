package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.gui.AdminProgress;
import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.debug.Diagnostics;
import dev.che1s.craftenginerecipe.recipe.io.RecipeFileExporter;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** 按顺序导出，YAML 渲染和磁盘写入不在 tick 线程中执行。 */
final class RecipeExportCoordinator implements AutoCloseable {
    interface Sources {
        boolean enabled(String id);
        RecipeSource source(String id);
        String outputDirectory(RecipeSource source) throws IOException;
        boolean directoryEnabled(String directory);
        void exported(String id, RecipeSource source, RecipeFileExporter.Result result);
        void failed(String id, Throwable error);
    }

    /** 提供调度和不可变生命周期读取接口，使注入式测试无需启动 Bukkit 服务器。 */
    interface Runtime {
        Path directory();
        boolean ready();
        long generation();
        void global(Runnable action);
        void later(Runnable action);
        void warning(String message, Throwable error);
        default AdminProgress.Job startProgress() { return null; }
        default boolean splitFiles() { return false; }
        default void snapshotNanos(long nanos) {}
        default void writeNanos(long nanos) {}
    }

    private final Runtime runtime;
    private final Sources sources;
    private final Path directory;
    private final ArrayDeque<Request> queue = new ArrayDeque<>();
    private final ExecutorService writer;
    private final AtomicLong epoch = new AtomicLong();
    private volatile boolean stopped;
    private volatile Request active;

    RecipeExportCoordinator(CraftEngineRecipePlugin plugin, Sources sources) {
        this(new Runtime() {
            @Override public Path directory() { return plugin.getDataFolder().toPath().resolve("recipes"); }
            @Override public boolean ready() { return plugin.data().isReady(); }
            @Override public long generation() { return plugin.data().generation(); }
            @Override public void global(Runnable action) { plugin.tasks().global(action); }
            @Override public void later(Runnable action) { plugin.tasks().globalLater(action, 1); }
            @Override public void warning(String message, Throwable error) {
                plugin.getLogger().warning(message + (error == null ? "" : ": " + error));
            }
            @Override public AdminProgress.Job startProgress() {
                return plugin.progress().begin("export", "sources");
            }
            @Override public boolean splitFiles() { return plugin.getConfig().getBoolean("recipes.split-export", false); }
            @Override public void snapshotNanos(long nanos) {
                plugin.diagnostics().record(Diagnostics.Operation.EXPORT_SNAPSHOT, nanos);
            }
            @Override public void writeNanos(long nanos) {
                plugin.diagnostics().record(Diagnostics.Operation.EXPORT_WRITE, nanos);
            }
        }, sources, Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "CraftEngineRecipe-Recipe-Export");
            thread.setDaemon(true);
            return thread;
        }));
    }

    RecipeExportCoordinator(Runtime runtime, Sources sources, ExecutorService writer) {
        this.runtime = runtime;
        this.sources = sources;
        this.directory = runtime.directory();
        this.writer = writer;
    }

    /** 在全局调度器上调用；前序导出移除适配器之前先保存来源句柄。 */
    void export(Collection<String> requested, boolean missingOnly,
                Consumer<ExternalRecipeService.ExportReport> completion) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        requested.stream().filter(id -> id != null).map(id -> id.trim().toLowerCase(Locale.ROOT))
                .filter(id -> !id.isBlank()).forEach(ids::add);
        Request request = new Request(List.copyOf(ids), missingOnly, completion, this.epoch.get());
        if (this.stopped) {
            request.failures.put("sources", "recipe exporter is stopped");
            request.complete();
            return;
        }
        for (String id : request.ids) {
            try {
                RecipeSource source = this.sources.enabled(id) ? this.sources.source(id) : null;
                if (source == null) throw new IllegalStateException("source plugin is missing or disabled");
                request.handles.put(id, new SourceHandle(source, this.sources.outputDirectory(source),
                        source.outputFileNames()));
            } catch (IOException | RuntimeException | LinkageError error) {
                request.captureFailures.put(id, error);
            }
        }
        this.queue.add(request);
        this.startNext();
    }

    /** 文件监听器须等本批次的所有来源写入完成。 */
    boolean inProgress() { return this.active != null; }

    private void startNext() {
        if (this.active != null || this.stopped) return;
        this.active = this.queue.poll();
        if (this.active != null) this.active.next();
    }

    private void global(Request request, Runnable continuation) {
        if (this.stopped || request.completed) return;
        try {
            this.runtime.global(() -> {
                if (this.stopped || request.completed) return;
                try {
                    continuation.run();
                } catch (RuntimeException | LinkageError error) {
                    request.failed(request.currentId, error);
                }
            });
        } catch (IllegalPluginAccessException ignored) {
            // 正式运行的停用流程会先关闭此协调器，再停止调度器。
        }
    }

    /** 配置或来源变化时，使旧类加载器或旧模式下采集的全部句柄失效。 */
    void invalidate() {
        this.epoch.incrementAndGet();
        this.retire("recipe sources changed before export completed; retry the request");
    }

    private void retire(String reason) {
        List<Request> queued = List.copyOf(this.queue);
        this.queue.clear();
        Request running = this.active;
        this.active = null;
        if (running != null) {
            running.failures.put("sources", reason);
            running.complete();
        }
        for (Request request : queued) {
            request.failures.put("sources", reason);
            request.complete();
        }
    }

    @Override
    public void close() {
        if (this.stopped) return;
        this.stopped = true;
        this.epoch.incrementAndGet();
        this.retire("recipe exporter stopped before completion");
        this.writer.shutdown();
        try {
            if (!this.writer.awaitTermination(5, TimeUnit.SECONDS)) {
                this.warning("Recipe export cleanup is still finishing after shutdown", null);
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    private void warning(String message, Throwable error) {
        try {
            this.runtime.warning(message, error);
        } catch (RuntimeException | LinkageError ignored) {
            // 日志回调不能中断停用时的请求队列清理。
        }
    }

    private record SourceHandle(RecipeSource source, String output,
                                Map<String, String> outputFileNames) {}

    private final class Request {
        private final List<String> ids;
        private final boolean missingOnly;
        private final Consumer<ExternalRecipeService.ExportReport> completion;
        private final long sourceEpoch;
        private final Map<String, SourceHandle> handles = new LinkedHashMap<>();
        private final Map<String, Throwable> captureFailures = new LinkedHashMap<>();
        private final Map<String, String> failures = new LinkedHashMap<>();
        private final Map<String, ExternalRecipeService.SourceReport> reports = new LinkedHashMap<>();
        private int index;
        private AdminProgress.Job progress;
        private int files;
        private int recipes;
        private String currentId = "sources";
        private volatile boolean completed;

        private Request(List<String> ids, boolean missingOnly,
                        Consumer<ExternalRecipeService.ExportReport> completion, long sourceEpoch) {
            this.ids = ids;
            this.missingOnly = missingOnly;
            this.completion = completion;
            this.sourceEpoch = sourceEpoch;
        }

        private void next() {
            if (this.completed || stopped) return;
            if (this.sourceEpoch != epoch.get()) {
                this.failures.put("sources", "recipe source handles are no longer current; retry the request");
                this.complete();
                return;
            }
            if (this.index >= this.ids.size()) {
                this.complete();
                return;
            }
            if (!runtime.ready()) {
                if (!this.missingOnly) this.failures.put("sources", "CraftEngineRecipe data is not ready");
                this.complete();
                return;
            }
            String id = this.ids.get(this.index++);
            this.currentId = id;
            try {
                Throwable captureFailure = this.captureFailures.get(id);
                if (captureFailure != null) { this.failed(id, captureFailure); return; }
                SourceHandle handle = this.handles.get(id);
                RecipeSource source = handle.source();
                if (!sources.enabled(id)) throw new IllegalStateException("source plugin is missing or disabled");
                String output = handle.output();
                if (this.missingOnly) {
                    writer.execute(() -> {
                        try {
                            boolean exists = ExternalRecipeService.hasExportedRecipeFiles(directory.resolve(output));
                            global(this, () -> {
                                if (exists) {
                                    sources.exported(id, source, new RecipeFileExporter.Result(false, 0, 0));
                                    this.later();
                                } else this.capture(id, source, output, handle.outputFileNames());
                            });
                        } catch (IOException | RuntimeException | LinkageError error) {
                            global(this, () -> this.failed(id, error));
                        }
                    });
                } else this.capture(id, source, output, handle.outputFileNames());
            } catch (RuntimeException | LinkageError error) {
                this.failed(id, error);
            }
        }

        private void capture(String id, RecipeSource source, String output,
                             Map<String, String> outputFileNames) {
            if (this.progress == null) this.progress = runtime.startProgress();
            if (this.progress != null) this.progress.update("sources", this.index - 1, this.ids.size());
            long started = System.nanoTime();
            long generation;
            int workstations;
            RecipeFileExporter.Preparation preparation;
            try {
                if (!sources.enabled(id) || !runtime.ready() || !source.ready()) {
                    this.failed(id, new IllegalStateException("source plugin is not ready"));
                    return;
                }
                generation = runtime.generation();
                var captured = List.copyOf(source.capture());
                workstations = ExternalRecipeService.workstationCount(captured);
                preparation = RecipeFileExporter.beginPrepare(id, captured, outputFileNames, source.itemAliases());
            } catch (RuntimeException | LinkageError error) {
                this.failed(id, error);
                return;
            } finally {
                runtime.snapshotNanos(System.nanoTime() - started);
            }
            this.prepare(id, source, output, generation, workstations, preparation);
        }

        private boolean current(long generation, String output) {
            return !stopped && !this.completed && this.sourceEpoch == epoch.get() && runtime.ready()
                    && runtime.generation() == generation && sources.directoryEnabled(output);
        }

        private void prepare(String id, RecipeSource source, String output, long generation,
                             int workstations, RecipeFileExporter.Preparation preparation) {
            long started = System.nanoTime();
            try {
                if (!this.current(generation, output)) throw new CancellationException("source changed during export");
                if (!preparation.advance(32, 2_000_000L)) {
                    runtime.later(() -> {
                        if (!stopped && !this.completed) this.prepare(id, source, output, generation, workstations, preparation);
                    });
                    return;
                }
                var prepared = preparation.prepared();
                boolean splitFiles = runtime.splitFiles();
                writer.execute(() -> {
                    long writeStarted = System.nanoTime();
                    try {
                        RecipeFileExporter.Result result = RecipeFileExporter.exportPreparedReplacing(
                                directory, output, prepared, () -> this.current(generation, output), splitFiles);
                        global(this, () -> {
                            this.files += result.files();
                            this.recipes += result.recipes();
                            this.reports.put(id, new ExternalRecipeService.SourceReport(
                                    result.files(), result.recipes(), workstations));
                            sources.exported(id, source, result);
                            this.later();
                        });
                    } catch (IOException | RuntimeException | LinkageError error) {
                        global(this, () -> this.failed(id, error));
                    } finally {
                        runtime.writeNanos(System.nanoTime() - writeStarted);
                    }
                });
            } catch (RuntimeException | LinkageError error) {
                this.failed(id, error);
            } finally {
                runtime.snapshotNanos(System.nanoTime() - started);
            }
        }

        private void failed(String id, Throwable error) {
            if (this.completed) return;
            this.failures.put(id, error.getMessage() == null ? error.toString() : error.getMessage());
            try {
                sources.failed(id, error);
            } catch (RuntimeException | LinkageError callbackError) {
                warning("Recipe export error callback failed", callbackError);
            }
            this.later();
        }

        private void later() {
            if (stopped || this.completed) return;
            try {
                runtime.later(this::next);
            } catch (RuntimeException | LinkageError error) {
                this.failures.put("scheduler", error.toString());
                this.complete();
            }
        }

        private void complete() {
            if (this.completed) return;
            this.completed = true;
            if (this.progress != null) this.progress.finish(this.failures.isEmpty());
            if (active == this) active = null;
            try {
                this.completion.accept(new ExternalRecipeService.ExportReport(this.reports.size(),
                        this.files, this.recipes, Map.copyOf(this.reports), Map.copyOf(this.failures)));
            } catch (RuntimeException | LinkageError callbackError) {
                warning("Recipe export completion callback failed", callbackError);
            } finally {
                startNext();
            }
        }
    }
}
