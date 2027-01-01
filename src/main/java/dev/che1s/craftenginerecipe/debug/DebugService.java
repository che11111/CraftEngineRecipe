package dev.che1s.craftenginerecipe.debug;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.config.IntegrationSettings;
import dev.che1s.craftenginerecipe.integration.extension.ExtensionManager;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import net.momirealms.craftengine.core.util.Key;
import dev.che1s.craftenginerecipe.scheduler.TaskDispatcher;
import net.momirealms.craftengine.core.item.recipe.Recipe;
import net.momirealms.craftengine.core.item.recipe.RecipeType;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.logging.Level;

/** 管理员诊断功能。配方访问在全局线程进行，只有普通 JSON 值会进入 I/O 工作线程。 */
public final class DebugService {
    private static final long EXPORT_COOLDOWN = TimeUnit.SECONDS.toNanos(30);
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
    private final CraftEngineRecipePlugin plugin;
    private final AtomicBoolean exporting = new AtomicBoolean();
    private final AtomicBoolean reporting = new AtomicBoolean();
    private final Map<String, LongSupplier> gauges = new LinkedHashMap<>();
    private long lastExport;
    private boolean hasExported;
    private volatile boolean stopped;

    public DebugService(CraftEngineRecipePlugin plugin) { this.plugin = plugin; }

    /** 在启动期间注册固定且线程安全的计数器。取值函数不得访问玩家背包。 */
    public synchronized void registerGauge(String name, LongSupplier gauge) {
        if (!this.gauges.containsKey(name) && this.gauges.size() >= 32) throw new IllegalStateException("Too many diagnostic gauges");
        this.gauges.put(java.util.Objects.requireNonNull(name), java.util.Objects.requireNonNull(gauge));
    }

    public void execute(CommandSender sender, String[] arguments) {
        if (!sender.hasPermission("craftenginerecipe.admin")) {
            this.reply(sender, "messages.no-permission");
            return;
        }
        if (arguments.length < 1) {
            this.reply(sender, "messages.debug-usage");
            return;
        }
        String subcommand = arguments[0].toLowerCase(Locale.ROOT);
        if (arguments.length == 1 && subcommand.equals("recipes")) {
            this.exportRecipes(sender);
        } else if (arguments.length == 1 && subcommand.equals("status")) {
            this.global(() -> this.status(sender));
        } else if (arguments.length == 1 && subcommand.equals("sources")) {
            this.global(() -> this.sources(sender));
        } else if (arguments.length == 1 && subcommand.equals("integrity")) {
            this.global(() -> this.integrity(sender));
        } else if (arguments.length == 1 && subcommand.equals("report")) {
            this.exportReport(sender);
        } else if (subcommand.equals("performance")
                && (arguments.length == 1 || arguments.length == 2 && arguments[1].equalsIgnoreCase("reset"))) {
            if (arguments.length == 2) {
                this.plugin.diagnostics().reset();
                this.reply(sender, "messages.debug-performance-reset");
            } else this.global(() -> this.performance(sender));
        } else this.reply(sender, "messages.debug-usage");
    }

    private void exportRecipes(CommandSender sender) {
        synchronized (this) {
            if (this.exporting.get()) {
                this.reply(sender, "messages.debug-export-busy");
                return;
            }
            long now = System.nanoTime();
            long elapsed = now - this.lastExport;
            if (this.hasExported && elapsed < EXPORT_COOLDOWN) {
                this.reply(sender, "messages.debug-export-cooldown", "seconds",
                        Long.toString(Math.max(1, TimeUnit.NANOSECONDS.toSeconds(EXPORT_COOLDOWN - elapsed) + 1)));
                return;
            }
            this.exporting.set(true);
            this.lastExport = now;
            this.hasExported = true;
        }
        this.reply(sender, "messages.debug-export-start");
        this.global(() -> {
            try { new Capture(sender).run(); }
            catch (RuntimeException | LinkageError error) { this.fail(sender, error); }
        });
    }

    private void status(CommandSender sender) {
        JsonObject status = this.statusData();
        JsonObject environment = status.getAsJsonObject("environment");
        JsonObject runtime = status.getAsJsonObject("runtime");
        JsonObject data = status.getAsJsonObject("data");
        JsonObject resources = status.getAsJsonObject("resources");
        this.reply(sender, "messages.debug-status-environment",
                "cer", environment.get("cerVersion").getAsString(),
                "craftEngine", environment.get("craftEngineVersion").getAsString(),
                "paper", environment.get("serverVersion").getAsString(),
                "java", environment.get("javaVersion").getAsString());
        this.reply(sender, "messages.debug-status-runtime",
                "ready", runtime.get("dataReady").getAsString(),
                "loading", runtime.get("recipesLoading").getAsString(),
                "settled", runtime.get("sourcesSettled").getAsString(),
                "folia", runtime.get("folia").getAsString(),
                "memory", runtime.get("usedMemoryMiB").getAsString(),
                "maxMemory", runtime.get("maxMemoryMiB").getAsString());
        this.reply(sender, "messages.debug-status-index",
                "dataGeneration", data.get("dataGeneration").getAsString(),
                "externalGeneration", data.get("externalGeneration").getAsString(),
                "indexGeneration", data.get("indexGeneration").getAsString(),
                "items", data.get("items").getAsString(),
                "categories", data.get("categories").getAsString(),
                "native", data.get("nativeRecipes").getAsString(),
                "external", data.get("externalRecipes").getAsString(),
                "externalItems", data.get("externalItems").getAsString());
        this.reply(sender, "messages.debug-status-resources",
                "extensions", resources.get("loadedExtensions").getAsString(),
                "unavailable", resources.get("unavailableExtensions").getAsString(),
                "language", this.plugin.lang().locale(),
                "defaultPack", this.plugin.menuPacks().defaultPack(),
                "menuPacks", resources.get("enabledMenuPacks").getAsString(),
                "browsers", resources.get("menuBrowsers").getAsString(),
                "failures", resources.get("sourceFailures").getAsString());
    }

    private void sources(CommandSender sender) {
        JsonObject report = this.sourcesData();
        JsonArray sources = report.getAsJsonArray("sources");
        this.reply(sender, "messages.debug-sources-header",
                "count", Integer.toString(sources.size()));
        for (var element : sources) {
            JsonObject source = element.getAsJsonObject();
            String problem = source.has("problem") ? source.get("problem").getAsString() : "";
            this.reply(sender, "messages.debug-source",
                    "id", source.get("id").getAsString(),
                    "version", source.get("version").getAsString(),
                    "mode", source.get("mode").getAsString(),
                    "installed", source.get("installed").getAsString(),
                    "files", source.get("recipeFiles").getAsString(),
                    "problem", problem.isBlank() ? "-" : problem);
        }
        JsonArray unavailable = report.getAsJsonArray("unavailable");
        for (var element : unavailable) {
            JsonObject source = element.getAsJsonObject();
            this.reply(sender, "messages.debug-source-unavailable",
                    "id", source.get("id").getAsString(),
                    "version", source.get("version").getAsString(),
                    "problem", source.get("problem").getAsString());
        }
    }

    private void integrity(CommandSender sender) {
        JsonObject integrity = this.integrityData();
        this.reply(sender, "messages.debug-integrity",
                "entries", integrity.get("entries").getAsString(),
                "duplicates", integrity.get("duplicateRecipeIds").getAsString(),
                "noResults", integrity.get("entriesWithoutResults").getAsString(),
                "noIngredients", integrity.get("entriesWithoutIngredients").getAsString(),
                "resultKeys", integrity.get("resultKeys").getAsString(),
                "usageKeys", integrity.get("usageKeys").getAsString(),
                "missingResults", integrity.get("missingResultCatalogKeys").getAsString(),
                "missingUsages", integrity.get("missingUsageCatalogKeys").getAsString(),
                "workstations", integrity.get("workstations").getAsString(),
                "failures", integrity.get("sourceFailures").getAsString());
    }

    private void exportReport(CommandSender sender) {
        if (!this.reporting.compareAndSet(false, true)) {
            this.reply(sender, "messages.debug-report-busy");
            return;
        }
        this.reply(sender, "messages.debug-report-start");
        this.global(() -> {
            JsonObject document;
            try {
                document = new JsonObject();
                document.addProperty("schemaVersion", 1);
                document.addProperty("generatedAtUtc", Instant.now().toString());
                document.add("status", this.statusData());
                document.add("sources", this.sourcesData());
                document.add("integrity", this.integrityData());
                document.add("performance", this.performanceData());
                document.add("config", this.configData());
            } catch (RuntimeException | LinkageError error) {
                this.reporting.set(false);
                this.failReport(sender, error);
                return;
            }
            Path directory = this.plugin.getDataFolder().toPath().resolve("debug");
            this.plugin.tasks().async(() -> {
                try {
                    Path file = writeDocument(directory, "diagnostics", document);
                    this.reply(sender, "messages.debug-report-success",
                            "path", file.toAbsolutePath().toString());
                } catch (IOException | RuntimeException | LinkageError error) {
                    this.failReport(sender, error);
                } finally {
                    this.reporting.set(false);
                }
            });
        });
    }

    private void failReport(CommandSender sender, Throwable error) {
        this.plugin.getLogger().log(Level.WARNING,
                this.plugin.lang().text("logs.debug-report-failed"), error);
        this.reply(sender, "messages.debug-report-failed",
                "error", RecipeDump.error(error));
    }

    private JsonObject statusData() {
        JsonObject root = new JsonObject();
        JsonObject environment = new JsonObject();
        environment.addProperty("cerVersion", this.plugin.getPluginMeta().getVersion());
        environment.addProperty("craftEngineVersion", CraftEngine.instance().pluginVersion());
        environment.addProperty("serverVersion", Bukkit.getVersion());
        environment.addProperty("minecraftVersion", Bukkit.getMinecraftVersion());
        environment.addProperty("javaVersion", System.getProperty("java.version", "unknown"));
        environment.addProperty("javaVendor", System.getProperty("java.vendor", "unknown"));
        environment.addProperty("os", System.getProperty("os.name", "unknown") + " "
                + System.getProperty("os.arch", "unknown"));
        root.add("environment", environment);

        Runtime memory = Runtime.getRuntime();
        JsonObject runtime = new JsonObject();
        runtime.addProperty("dataReady", this.plugin.data().isReady());
        runtime.addProperty("recipesLoading", this.plugin.externalRecipes().loadInProgress());
        runtime.addProperty("sourcesSettled", this.plugin.externalRecipes().sourcesSettled());
        runtime.addProperty("folia", TaskDispatcher.isFolia());
        runtime.addProperty("onlinePlayers", Bukkit.getOnlinePlayers().size());
        runtime.addProperty("usedMemoryMiB", (memory.totalMemory() - memory.freeMemory()) / 1024 / 1024);
        runtime.addProperty("maxMemoryMiB", memory.maxMemory() / 1024 / 1024);
        root.add("runtime", runtime);

        int nativeRecipes = 0;
        for (RecipeType type : RecipeType.values()) {
            nativeRecipes += this.plugin.data().recipeSnapshot().byType(type).size();
        }
        var external = this.plugin.externalRecipes().snapshot();
        JsonObject data = new JsonObject();
        data.addProperty("dataGeneration", this.plugin.data().generation());
        data.addProperty("externalGeneration", this.plugin.externalRecipes().generation());
        data.addProperty("indexGeneration", this.plugin.recipeIndex().generation());
        data.addProperty("items", this.plugin.data().items().size());
        data.addProperty("categories", this.plugin.data().categoriesById().size());
        data.addProperty("nativeRecipes", nativeRecipes);
        data.addProperty("externalRecipes", external.entries().size());
        data.addProperty("externalItems", external.items().size());
        data.addProperty("workstations", external.workstations().size());
        root.add("data", data);

        JsonObject resources = new JsonObject();
        resources.addProperty("loadedExtensions", this.plugin.extensions().ids().size());
        resources.addProperty("unavailableExtensions",
                this.plugin.extensions().unavailableExtensions().size());
        resources.addProperty("enabledMenuPacks",
                String.join(",", this.plugin.menuPacks().enabled()));
        resources.addProperty("availableMenuPacks",
                String.join(",", this.plugin.menuPacks().available()));
        resources.addProperty("menuBrowsers", this.plugin.browsers().size());
        resources.addProperty("sourceFailures", this.plugin.externalRecipes().failures().size());
        root.add("resources", resources);

        return root;
    }

    private JsonObject sourcesData() {
        JsonObject root = new JsonObject();
        JsonArray sources = new JsonArray();
        Set<String> loadedIds = new LinkedHashSet<>(this.plugin.extensions().ids());
        Map<String, String> failures = this.plugin.externalRecipes().failures();
        for (String id : loadedIds) {
            ExtensionManager.LoadedExtension extension = this.plugin.extensions().extension(id);
            JsonObject source = new JsonObject();
            source.addProperty("id", id);
            source.addProperty("displayName", this.plugin.extensions().displayName(id));
            source.addProperty("version", extension == null ? "-" : extension.version());
            source.addProperty("mode", effectiveMode(id).name().toLowerCase(Locale.ROOT));
            source.addProperty("installed", extension != null
                    && this.plugin.extensions().isInstalled(extension.provider()));
            source.addProperty("recipeFiles", extension == null ? 0
                    : this.recipeFileCount(id, extension.provider().outputDirectory()));
            String problem = extension == null ? "extension not loaded"
                    : this.plugin.extensions().installationProblem(extension.provider());
            if (problem == null) problem = failures.get(id);
            if (problem != null && !problem.isBlank()) source.addProperty("problem", problem);
            sources.add(source);
        }
        root.add("sources", sources);
        JsonArray unavailable = new JsonArray();
        for (ExtensionManager.UnavailableExtension extension
                : this.plugin.extensions().unavailableExtensions()) {
            if (loadedIds.contains(extension.id())) continue;
            JsonObject source = new JsonObject();
            source.addProperty("id", extension.id());
            source.addProperty("displayName", extension.displayName());
            source.addProperty("version", extension.version());
            source.addProperty("problem", extension.reason());
            unavailable.add(source);
        }
        root.add("unavailable", unavailable);
        return root;
    }

    private IntegrationSettings.Mode effectiveMode(String id) {
        return this.plugin.extensions().effectiveMode(id);
    }

    private int recipeFileCount(String sourceId, String declaredDirectory) {
        var directories = new LinkedHashSet<>(this.plugin.externalRecipes().sourceDirectories(sourceId));
        directories.add(declaredDirectory);
        int total = 0;
        for (var directory : directories) {
            int files = this.recipeFileCount(directory);
            if (files < 0) return -1;
            total += files;
        }
        return total;
    }

    private int recipeFileCount(String outputDirectory) {
        Path directory = this.plugin.getDataFolder().toPath().resolve("recipes")
                .resolve(outputDirectory);
        if (!Files.isDirectory(directory)) return 0;
        try (var paths = Files.walk(directory)) {
            return (int) paths.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.endsWith(".yml") || name.endsWith(".yaml");
                    }).count();
        } catch (IOException | RuntimeException ignored) {
            return -1;
        }
    }

    static long missingCatalogKeys(ExternalRecipeSnapshot snapshot, Set<Key> keys) {
        // The indexes retain aliases for lookups, while the catalog stores each item only once.
        return keys.stream().filter(key -> !snapshot.items().containsKey(snapshot.canonicalItemKey(key))).count();
    }

    private JsonObject integrityData() {
        var snapshot = this.plugin.externalRecipes().snapshot();
        Set<String> ids = new HashSet<>();
        int duplicates = 0;
        int noResults = 0;
        int noIngredients = 0;
        for (RecipeEntry entry : snapshot.entries()) {
            if (entry.display() == null) continue;
            if (!ids.add(entry.display().id())) duplicates++;
            if (entry.display().results().isEmpty()) noResults++;
            if (entry.display().ingredients().isEmpty()) noIngredients++;
        }
        JsonObject integrity = new JsonObject();
        integrity.addProperty("entries", snapshot.entries().size());
        integrity.addProperty("duplicateRecipeIds", duplicates);
        integrity.addProperty("entriesWithoutResults", noResults);
        integrity.addProperty("entriesWithoutIngredients", noIngredients);
        integrity.addProperty("resultKeys", snapshot.results().size());
        integrity.addProperty("usageKeys", snapshot.usages().size());
        integrity.addProperty("missingResultCatalogKeys", missingCatalogKeys(snapshot, snapshot.results().keySet()));
        integrity.addProperty("missingUsageCatalogKeys", missingCatalogKeys(snapshot, snapshot.usages().keySet()));
        integrity.addProperty("stations", snapshot.stations().size());
        integrity.addProperty("workstations", snapshot.workstations().size());
        integrity.addProperty("sourceFailures", this.plugin.externalRecipes().failures().size());
        integrity.addProperty("recipeFileSources",
                this.plugin.externalRecipes().enabledSourceDirectories().size());
        return integrity;
    }

    private JsonObject performanceData() {
        Diagnostics.Snapshot snapshot = this.plugin.diagnostics().snapshot();
        JsonObject performance = new JsonObject();
        String tps = "N/A";
        String mspt = "N/A";
        try {
            double[] values = Bukkit.getTPS();
            if (values.length >= 3) {
                tps = number(values[0]) + "/" + number(values[1]) + "/" + number(values[2]);
            }
            mspt = number(Bukkit.getAverageTickTime());
        } catch (RuntimeException | LinkageError ignored) {
        }
        performance.addProperty("tps", tps);
        performance.addProperty("mspt", mspt);
        performance.addProperty("elapsedSeconds",
                snapshot.elapsedNanos() / 1_000_000_000.0);
        JsonArray timings = new JsonArray();
        for (var timing : snapshot.timings()) {
            JsonObject value = new JsonObject();
            value.addProperty("operation", timing.operation().name());
            value.addProperty("count", timing.count());
            value.addProperty("totalMillis", timing.totalMillis());
            value.addProperty("averageMillis", timing.averageMillis());
            value.addProperty("maximumMillis", timing.maximumMillis());
            timings.add(value);
        }
        performance.add("timings", timings);
        JsonArray recent = new JsonArray();
        for (var timing : snapshot.recent()) {
            JsonObject value = new JsonObject();
            value.addProperty("operation", timing.operation().name());
            value.addProperty("windowMinutes", timing.windowMinutes());
            value.addProperty("samples", timing.stats().samples());
            value.addProperty("p50Millis", timing.stats().p50Millis());
            value.addProperty("p95Millis", timing.stats().p95Millis());
            value.addProperty("p99Millis", timing.stats().p99Millis());
            value.addProperty("maximumMillis", timing.stats().maximumMillis());
            recent.add(value);
        }
        performance.add("recent", recent);
        JsonObject counters = new JsonObject();
        snapshot.counters().forEach((counter, value) ->
                counters.addProperty(counter.name(), value));
        performance.add("counters", counters);
        return performance;
    }

    private JsonObject configData() {
        JsonObject config = new JsonObject();
        config.addProperty("language", this.plugin.lang().locale());
        config.addProperty("menuPackDefault", this.plugin.menuPacks().defaultPack());
        config.addProperty("menuPacksEnabled", String.join(",",
                this.plugin.menuPacks().enabled()));
        config.addProperty("searchMaxLength", this.plugin.getConfig()
                .getInt("search.max-length", 32));
        config.addProperty("searchMaxResults", this.plugin.getConfig()
                .getInt("search.max-results", 200));
        config.addProperty("recipePollInterval", this.plugin.getConfig()
                .getInt("recipes.poll-interval", 20));
        return config;
    }

    private void performance(CommandSender sender) {
        Diagnostics.Snapshot report = this.plugin.diagnostics().snapshot();
        JsonObject status = this.statusData();
        JsonObject environment = status.getAsJsonObject("environment");
        this.reply(sender, "messages.debug-performance-environment",
                "cer", environment.get("cerVersion").getAsString(),
                "craftEngine", environment.get("craftEngineVersion").getAsString(),
                "paper", environment.get("serverVersion").getAsString(),
                "java", environment.get("javaVersion").getAsString());
        this.reply(sender, "messages.debug-performance-header", "seconds", number(report.elapsedNanos() / 1_000_000_000.0));
        String tps = "N/A", mspt = "N/A";
        try {
            var values = Bukkit.getTPS();
            if (values.length >= 3) tps = number(values[0]) + "/" + number(values[1]) + "/" + number(values[2]);
            mspt = number(Bukkit.getAverageTickTime());
        } catch (RuntimeException | LinkageError ignored) {
            // 并非所有平台的 Folia 都提供有意义的全服统一 tick 时间。
        }
        this.reply(sender, "messages.debug-performance-server", "tps", tps, "mspt", mspt,
                "folia", Boolean.toString(dev.che1s.craftenginerecipe.scheduler.TaskDispatcher.isFolia()));
        int nativeRecipes = 0;
        for (RecipeType type : RecipeType.values()) nativeRecipes += this.plugin.data().recipeSnapshot().byType(type).size();
        var external = this.plugin.externalRecipes().snapshot();
        this.reply(sender, "messages.debug-performance-data", "ready", Boolean.toString(this.plugin.data().isReady()),
                "generation", Long.toString(this.plugin.recipeIndex().generation()),
                "items", Integer.toString(this.plugin.data().items().size()),
                "categories", Integer.toString(this.plugin.data().categoriesById().size()),
                "native", Integer.toString(nativeRecipes), "external", Integer.toString(external.entries().size()),
                "externalItems", Integer.toString(external.items().size()));
        this.reply(sender, "messages.debug-performance-status",
                "dataGeneration", Long.toString(this.plugin.data().generation()),
                "externalGeneration", Long.toString(this.plugin.externalRecipes().generation()),
                "loading", Boolean.toString(this.plugin.externalRecipes().loadInProgress()),
                "settled", Boolean.toString(this.plugin.externalRecipes().sourcesSettled()),
                "workstations", Integer.toString(external.workstations().size()));
        synchronized (this) {
            this.gauges.forEach((name, supplier) -> {
                try { this.reply(sender, "messages.debug-performance-gauge", "name", name, "value", Long.toString(supplier.getAsLong())); }
                catch (RuntimeException | LinkageError ignored) { this.reply(sender, "messages.debug-performance-gauge", "name", name, "value", "N/A"); }
            });
        }
        report.counters().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                this.reply(sender, "messages.debug-performance-gauge", "name", entry.getKey().name(), "value", entry.getValue().toString()));
        if (report.timings().isEmpty()) this.reply(sender, "messages.debug-performance-empty");
        report.timings().stream().sorted(Comparator.comparingLong(Diagnostics.Timing::totalNanos).reversed()).forEach(timing ->
                this.reply(sender, "messages.debug-performance-operation", "name", timing.operation().name(),
                        "count", Long.toString(timing.count()), "total", number(timing.totalMillis()),
                        "average", number(timing.averageMillis()), "max", number(timing.maximumMillis())));
        report.recent().stream()
                .sorted(Comparator.comparing(Diagnostics.RecentTiming::operation)
                        .thenComparingInt(Diagnostics.RecentTiming::windowMinutes))
                .forEach(timing -> this.reply(sender, "messages.debug-performance-recent",
                        "name", timing.operation().name(),
                        "window", Integer.toString(timing.windowMinutes()),
                        "samples", Integer.toString(timing.stats().samples()),
                        "p50", number(timing.stats().p50Millis()),
                        "p95", number(timing.stats().p95Millis()),
                        "p99", number(timing.stats().p99Millis()),
                        "max", number(timing.stats().maximumMillis())));
        this.reply(sender, "messages.debug-performance-note");
    }

    private final class Capture implements Runnable {
        private final CommandSender sender;
        private final long generation = plugin.data().generation();
        private final long externalGeneration = plugin.externalRecipes().generation();
        private final JsonObject document = new JsonObject();
        private final JsonArray bukkit = new JsonArray();
        private final JsonArray nativeRecipes = new JsonArray();
        private final JsonArray external = new JsonArray();
        private final Iterator<org.bukkit.inventory.Recipe> bukkitIterator;
        private final Iterator<Recipe> nativeIterator;
        private final Iterator<RecipeEntry> externalIterator;
        private long captureNanos;
        private int errors;

        private Capture(CommandSender sender) {
            this.sender = sender;
            if (CraftEngine.instance().isReloading()) throw new IllegalStateException("CraftEngine is reloading; retry when loading has completed");
            this.bukkitIterator = Bukkit.recipeIterator();
            List<Recipe> nativeCopy = new ArrayList<>();
            for (RecipeType type : RecipeType.values()) {
                var recipes = CraftEngine.instance().recipeManager().recipesByType(type);
                if (recipes != null) nativeCopy.addAll(recipes);
            }
            this.nativeIterator = nativeCopy.iterator();
            this.externalIterator = plugin.externalRecipes().snapshot().entries().iterator();
            this.document.addProperty("schemaVersion", 1);
            this.document.addProperty("captureStartedUtc", Instant.now().toString());
            this.document.addProperty("pluginVersion", plugin.getPluginMeta().getVersion());
            this.document.addProperty("server", Bukkit.getVersion());
            this.document.addProperty("minecraftVersion", Bukkit.getMinecraftVersion());
            this.document.addProperty("craftEngineVersion", CraftEngine.instance().pluginVersion());
            this.document.addProperty("cerDataReady", plugin.data().isReady());
            this.document.addProperty("cerGeneration", this.generation);
            this.document.addProperty("externalGeneration", this.externalGeneration);
            JsonArray notes = new JsonArray();
            notes.add("Bukkit and CraftEngine sections may represent overlapping registrations; counts must not be added to infer unique recipes.");
            notes.add("The export is captured in short batches across ticks. Avoid recipe reloads during capture; detected changes abort the export.");
            notes.add("Includes every registered Bukkit recipe, CraftEngine recipe by all API recipe types, and published CER provider/custom/integration entries, regardless of viewer permissions.");
            notes.add("Diagnostic snapshot, not an importable backup. Dynamic recipes, predicates, post-processors and runtime functions may expose only class names, not executable behavior or configuration.");
            notes.add("Item nbtBase64 contains Bukkit serializeAsBytes output including exact item components; no items are built or granted by this command.");
            this.document.add("notes", notes);
            this.document.add("bukkit", this.bukkit);
            this.document.add("craftEngine", this.nativeRecipes);
            this.document.add("cerProviders", this.external);
        }

        @Override public void run() {
            if (stopped) return;
            long started = System.nanoTime();
            try {
                if (plugin.data().generation() != this.generation || plugin.externalRecipes().generation() != this.externalGeneration
                        || CraftEngine.instance().isReloading()) throw new IllegalStateException("Recipes changed while capturing; retry after the reload");
                int remaining = 32;
                do {
                    if (this.bukkitIterator.hasNext()) {
                        var recipe = this.bukkitIterator.next();
                        try { this.bukkit.add(RecipeDump.bukkit(recipe)); }
                        catch (RuntimeException | LinkageError error) { this.bukkit.add(this.failedEntry(recipe.getClass().getName(), error)); }
                    } else if (this.nativeIterator.hasNext()) {
                        var recipe = this.nativeIterator.next();
                        try { this.nativeRecipes.add(RecipeDump.nativeRecipe(recipe)); }
                        catch (RuntimeException | LinkageError error) { this.nativeRecipes.add(this.failedEntry(recipe.id().toString(), error)); }
                    } else if (this.externalIterator.hasNext()) {
                        var entry = this.externalIterator.next();
                        try { this.external.add(RecipeDump.external(entry)); }
                        catch (RuntimeException | LinkageError error) { this.external.add(this.failedEntry(entry.display().id(), error)); }
                    } else {
                        this.captureNanos += System.nanoTime() - started;
                        plugin.diagnostics().record(Diagnostics.Operation.EXPORT_SNAPSHOT, this.captureNanos);
                        this.finish();
                        return;
                    }
                } while (--remaining > 0 && System.nanoTime() - started < 2_000_000L);
                this.captureNanos += System.nanoTime() - started;
                plugin.tasks().globalLater(this, 1);
            } catch (RuntimeException | LinkageError error) { fail(this.sender, error); }
        }

        private JsonObject failedEntry(String id, Throwable error) {
            ++this.errors;
            JsonObject failed = new JsonObject();
            failed.addProperty("idOrClass", id);
            failed.addProperty("captureError", RecipeDump.error(error));
            return failed;
        }

        private void finish() {
            this.document.addProperty("captureCompletedUtc", Instant.now().toString());
            this.document.addProperty("captureWorkMillis", this.captureNanos / 1_000_000.0);
            JsonObject counts = new JsonObject();
            counts.addProperty("bukkit", this.bukkit.size());
            counts.addProperty("craftEngine", this.nativeRecipes.size());
            counts.addProperty("cerProviders", this.external.size());
            counts.addProperty("entryErrors", this.errors);
            this.document.add("counts", counts);
            Path directory = plugin.getDataFolder().toPath().resolve("debug");
            plugin.tasks().async(() -> {
                try (var ignored = plugin.diagnostics().measure(Diagnostics.Operation.EXPORT_WRITE)) {
                    Path file = write(directory, this.document);
                    reply(this.sender, "messages.debug-export-success", "path", file.toAbsolutePath().toString(),
                            "bukkit", Integer.toString(this.bukkit.size()), "native", Integer.toString(this.nativeRecipes.size()),
                            "external", Integer.toString(this.external.size()), "errors", Integer.toString(this.errors));
                } catch (IOException | RuntimeException | LinkageError error) { fail(this.sender, error); }
                finally { releaseExport(); }
            });
        }
    }

    static Path write(Path directory, JsonObject document) throws IOException {
        return writeDocument(directory, "recipes", document);
    }

    static Path writeDocument(Path directory, String prefix, JsonObject document) throws IOException {
        Files.createDirectories(directory);
        String name = prefix + "-" + FILE_TIME.format(Instant.now()) + "-"
                + UUID.randomUUID().toString().substring(0, 8) + ".json";
        Path target = directory.resolve(name);
        Path temporary = Files.createTempFile(directory, prefix + "-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) { RecipeDump.JSON.toJson(document, writer); }
            try { Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temporary, target); }
            return target;
        } finally { Files.deleteIfExists(temporary); }
    }

    private void fail(CommandSender sender, Throwable error) {
        this.releaseExport();
        if (this.stopped) return;
        this.plugin.getLogger().log(Level.WARNING, this.plugin.lang().text("logs.debug-export-failed"), error);
        this.reply(sender, "messages.debug-export-failed", "error", RecipeDump.error(error));
    }

    private void global(Runnable action) {
        if (this.stopped) return;
        try { this.plugin.tasks().global(action); }
        catch (IllegalPluginAccessException ignored) { this.releaseExport(); }
    }

    private void reply(CommandSender sender, String key, String... arguments) {
        if (this.stopped) return;
        Runnable action = () -> sender.sendMessage(
                this.plugin.lang(sender instanceof Player player ? player : null)
                        .message(key, arguments));
        if (sender instanceof Player player) this.plugin.tasks().player(player, action);
        else action.run();
    }

    public void shutdown() {
        this.stopped = true;
        this.exporting.set(false);
        this.reporting.set(false);
    }

    private synchronized void releaseExport() {
        this.lastExport = System.nanoTime();
        this.hasExported = true;
        this.exporting.set(false);
    }

    private static String number(double value) { return Double.isFinite(value) ? String.format(Locale.ROOT, "%.3f", value) : "N/A"; }
}
