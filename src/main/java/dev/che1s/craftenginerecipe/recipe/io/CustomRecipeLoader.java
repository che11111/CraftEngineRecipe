package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** 读取仅用于展示的配方。加载失败时不会返回部分有效的替代数据。 */
public final class CustomRecipeLoader {
    private static final Set<String> OPTIONAL_SOURCE_DIRECTORIES =
            Set.of("farmersdelight", "farmersdelightpro", "trailandtalesdelight",
                    "kaleidoscope", "customcrops");
    private final Path directory;
    private final BooleanSupplier craftEngineEnabled;
    private final Predicate<String> integrationEnabled;
    private final Map<String, String> directoryOwners;

    /** 为扩展拥有的数据快照创建加载器。 */
    public static CustomRecipeLoader allSources(Path dataFolder) {
        return new CustomRecipeLoader(dataFolder, () -> true, ignored -> true, OPTIONAL_SOURCE_DIRECTORIES);
    }

    CustomRecipeLoader(Path dataFolder) {
        this(dataFolder, () -> true, ignored -> true, OPTIONAL_SOURCE_DIRECTORIES);
    }

    CustomRecipeLoader(Path dataFolder, BooleanSupplier craftEngineEnabled,
                       Predicate<String> integrationEnabled) {
        this(dataFolder, craftEngineEnabled, integrationEnabled, OPTIONAL_SOURCE_DIRECTORIES);
    }

    CustomRecipeLoader(Path dataFolder, BooleanSupplier craftEngineEnabled,
                       Predicate<String> integrationEnabled, Set<String> managedSourceDirectories) {
        this(dataFolder, craftEngineEnabled, integrationEnabled, managedSourceDirectories.stream()
                .collect(java.util.stream.Collectors.toMap(id -> id, id -> id)));
    }

    private CustomRecipeLoader(Path dataFolder, BooleanSupplier craftEngineEnabled,
                               Predicate<String> integrationEnabled, Map<String, String> directoryOwners) {
        this.directory = dataFolder.resolve("recipes");
        this.craftEngineEnabled = craftEngineEnabled;
        this.integrationEnabled = integrationEnabled;
        this.directoryOwners = Map.copyOf(directoryOwners);
    }

    /** 使用启动/重载时刻的配置快照，避免异步文件扫描继续读取 Bukkit 配置。 */
    public CustomRecipeLoader(Path dataFolder, boolean craftEngineEnabled,
                              Set<String> enabledOptionalSources) {
        this(dataFolder, () -> craftEngineEnabled,
                source -> enabledOptionalSources.contains(source), OPTIONAL_SOURCE_DIRECTORIES);
    }

    public CustomRecipeLoader(Path dataFolder, Set<String> managedSourceDirectories,
                              Predicate<String> sourceEnabled) {
        this(dataFolder, () -> true, sourceEnabled, managedSourceDirectories);
    }

    /** 目录名可以带版本号，以注册的扩展 ID 作为配方地址的来源。 */
    public CustomRecipeLoader(Path dataFolder, Map<String, String> directoryOwners, Predicate<String> sourceEnabled) {
        this(dataFolder, () -> true, sourceEnabled, directoryOwners);
    }

    /**
     * 只读取并解析 YAML，不创建 Bukkit 物品对象。该阶段可安全地放到异步线程。
     *
     * @param changedFiles 相对于 recipes/ 的已变更文件；空集合会复用所有可用缓存
     * @param previous 上一次成功发布的解析结果；初次加载时传 null
     */
    public PreparedDocuments readDocuments(Collection<String> changedFiles, PreparedDocuments previous)
            throws IOException {
        List<Path> files = this.recipeFiles();
        Map<String, ReadDocument> cached = new HashMap<>();
        if (previous != null) {
            for (ReadDocument document : previous.rawDocuments()) {
                cached.put(this.relativeKey(document.file()), document);
            }
        }
        Set<String> changed = Set.copyOf(changedFiles);
        List<ReadDocument> documents = new ArrayList<>(files.size());
        for (Path file : files) {
            String key = this.relativeKey(file);
            ReadDocument reusable = cached.get(key);
            if (previous != null && reusable != null && !changed.contains(key)) {
                documents.add(reusable);
            } else {
                RecipeDocumentParser source = new RecipeDocumentParser(file);
                documents.add(new ReadDocument(file, source.read()));
            }
        }
        return SplitRecipeDocuments.prepare(documents);
    }

    /** 读取全部文件，适合启动和手动全量重载。 */
    public PreparedDocuments readDocuments() throws IOException {
        return this.readDocuments(List.of(), null);
    }

    public List<DisplayRecipe> load() throws IOException {
        return this.build(this.readDocuments());
    }

    /**
     * 处理已解析文档并创建展示配方。该阶段会访问 Bukkit 注册表和 ItemStack，
     * 因此服务器中必须留在 global region 线程执行。
     */
    public List<DisplayRecipe> build(PreparedDocuments prepared) throws IOException {
        BuildCursor cursor = this.beginBuild(prepared);
        while (!cursor.complete()) cursor.advance(Integer.MAX_VALUE, Long.MAX_VALUE);
        return cursor.recipes();
    }

    /** 使用游标将 Bukkit 转换限制为全局调度器上的短批次任务。 */
    public BuildCursor beginBuild(PreparedDocuments prepared) {
        return new BuildCursor(prepared, this.directory, this.directoryOwners);
    }

    public record LoadedRecipe(String owner, String stationOwner, DisplayRecipe display) {}

    public static final class BuildCursor {
        private final Iterator<ReadDocument> documents;
        private final List<DisplayRecipe> recipes = new ArrayList<>();
        private final Map<String, String> ids = new HashMap<>();
        private final SplitRecipeDocuments shared;
        private final Path directory;
        private final Map<String, String> directoryOwners;
        private RecipeDocumentParser source;
        private ReadDocument document;
        private Map<String, Object> templates;
        private Iterator<Map.Entry<String, Object>> entries = Map.<String, Object>of().entrySet().iterator();
        private String menuKey;
        private boolean complete;
        private final int total;
        private int processed;

        public Map<String, RecipeItem> itemAliases() { return this.shared.itemAliases(); }

        public ItemAliasMappings itemAliasMappings() { return this.shared.itemAliasMappings(); }

        public int processed() { return this.processed; }
        public int total() { return this.total; }

        private static int entryCount(ReadDocument document) {
            for (var e : document.root().entrySet()) {
                if (e.getKey().equalsIgnoreCase("recipes") && e.getValue() instanceof Map<?, ?> entries) return entries.size();
            }
            return 0;
        }


        private BuildCursor(PreparedDocuments prepared, Path directory, Map<String, String> directoryOwners) {
            this.total = prepared.documents().stream().mapToInt(BuildCursor::entryCount).sum();
            this.documents = prepared.documents().iterator();
            this.shared = prepared.shared();
            this.directory = directory;
            this.directoryOwners = directoryOwners;
        }

        /** 仅返回本批新增配方；发生错误时保留已发布的快照。 */
        public List<DisplayRecipe> advance(int maxEntries, long budgetNanos) throws IOException {
            return advanceEntries(maxEntries, budgetNanos).stream().map(LoadedRecipe::display).toList();
        }

        public List<LoadedRecipe> advanceEntries(int maxEntries, long budgetNanos) throws IOException {
            List<LoadedRecipe> batch = new ArrayList<>();
            long started = System.nanoTime();
            int remaining = Math.max(1, maxEntries);
            while (!this.complete && remaining-- > 0) {
                if (!this.entries.hasNext()) {
                    if (!this.documents.hasNext()) {
                        this.complete = true;
                        break;
                    }
                    this.open(this.documents.next());
                    if (!this.entries.hasNext()) this.processed += entryCount(this.document);
                } else {
                    var entry = this.entries.next();
                    ++this.processed;
                    LoadedRecipe loaded;
                    if (this.menuKey != null) {
                        Map<String, Object> single = new LinkedHashMap<>(this.document.root());
                        Map<String, Object> definition = new LinkedHashMap<>();
                        definition.put(entry.getKey(), entry.getValue());
                        single.put(this.menuKey, definition);
                        List<LoadedRecipe> parsed = this.source.menuRecipes(single);
                        loaded = parsed.isEmpty() ? null : parsed.getFirst();
                    } else {
                        String path = "recipes." + entry.getKey();
                        Map<String, Object> definition = this.source.map(entry.getValue(), path);
                        loaded = this.source.bool(definition, "enabled", true, path + ".enabled")
                                ? this.source.recipe(entry.getKey(), definition, this.templates, path) : null;
                    }
                    if (loaded != null) {
                        DisplayRecipe recipe = loaded.display();
                        String address = CerAddress.recipe(loaded.owner(), recipe.id()).toString();
                        String previous = this.ids.putIfAbsent(address, this.document.file().toString());
                        if (previous != null) throw this.source.error("recipes." + entry.getKey(),
                                "duplicate recipe id " + address + "; also declared in " + previous);
                        this.recipes.add(recipe);
                        batch.add(loaded);
                    }
                }
                if (System.nanoTime() - started >= budgetNanos) break;
            }
            return List.copyOf(batch);
        }

        private void open(ReadDocument document) throws IOException {
            this.document = document;
            Path relative = this.directory.relativize(document.file());
            String owner = relative.getNameCount() > 1 ? this.directoryOwners.get(relative.getName(0).toString()) : null;
            this.source = new RecipeDocumentParser(document.file(), this.shared, document.languageScope(), owner);
            Map<String, Object> root = document.root();
            this.menuKey = null;
            if (this.source.isMenuDocument(root)) {
                this.menuKey = root.keySet().stream().filter(key -> key.equalsIgnoreCase("recipes"))
                        .findFirst().orElse("Recipes");
                Object configured = root.get(this.menuKey);
                if (!(configured instanceof Map<?, ?> menus) || menus.isEmpty()) {
                    // 保留所有校验错误，包括已启用但不含配方的菜单文档。
                    this.source.menuRecipes(root);
                    this.entries = Map.<String, Object>of().entrySet().iterator();
                    return;
                }
                Map<String, Object> ordered = new LinkedHashMap<>();
                for (var entry : menus.entrySet()) {
                    if (!(entry.getKey() instanceof String key)) throw this.source.error("recipes", "expected a string key");
                    ordered.put(key, entry.getValue());
                }
                this.entries = ordered.entrySet().iterator();
                return;
            }
            this.source.keys(root, "", Set.of("enabled", "recipes", "layouts"));
            if (!this.source.bool(root, "enabled", true, "enabled")) {
                this.entries = Map.<String, Object>of().entrySet().iterator();
                return;
            }
            this.templates = this.source.map(root.getOrDefault("layouts", Map.of()), "layouts");
            for (var entry : this.templates.entrySet()) {
                Map<String, Object> template = this.source.map(entry.getValue(), "layouts." + entry.getKey());
                this.source.keys(template, "layouts." + entry.getKey(), RecipeDocumentSchema.LAYOUT_KEYS);
                if (template.containsKey("template")) throw this.source.error("layouts." + entry.getKey()
                        + ".template", "templates cannot inherit templates");
                this.source.layout(template, null, "layouts." + entry.getKey());
            }
            this.entries = this.source.map(root.getOrDefault("recipes", Map.of()), "recipes").entrySet().iterator();
        }

        public boolean complete() { return this.complete; }

        public List<DisplayRecipe> recipes() {
            if (!this.complete) throw new IllegalStateException("recipe build is still in progress");
            return List.copyOf(this.recipes);
        }
    }

    private List<Path> recipeFiles() throws IOException {
        if (!Files.exists(this.directory)) return List.of();
        if (!Files.isDirectory(this.directory)) throw new IOException(this.directory + ": expected a directory");
        try (var paths = Files.walk(this.directory)) {
            return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(this::isRecipeFile).sorted().toList();
        }
    }

    private String relativeKey(Path file) {
        return this.directory.relativize(file).toString().replace('\\', '/');
    }

    private boolean isRecipeFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".yml") && !name.endsWith(".yaml")) return false;
        Path relative = this.directory.relativize(path);
        if (!this.craftEngineEnabled.getAsBoolean() && relative.getNameCount() > 1
                && relative.getName(0).toString().equals("craftengine")) return false;
        if (relative.getNameCount() > 1) {
            String source = relative.getName(0).toString().toLowerCase(Locale.ROOT);
            if (this.directoryOwners.containsKey(source)
                    && !this.integrationEnabled.test(source)) return false;
        }
        return RecipeFiles.isRecipe(relative);
    }

    public record ReadDocument(Path file, Map<String, Object> root, String languageScope) {
        public ReadDocument(Path file, Map<String, Object> root) { this(file, root, ""); }
        public ReadDocument {
            if (file == null || root == null) throw new IllegalArgumentException("parsed document is incomplete");
        }
    }

    /** 不包含 Bukkit 对象、可跨线程传递的 YAML 解析快照。 */
    public record PreparedDocuments(List<ReadDocument> documents, List<ReadDocument> rawDocuments, SplitRecipeDocuments shared) {
        public PreparedDocuments(List<ReadDocument> documents) { this(documents, documents, new SplitRecipeDocuments()); }
        public static final PreparedDocuments EMPTY = new PreparedDocuments(List.of());

        public PreparedDocuments {
            documents = List.copyOf(documents);
            rawDocuments = List.copyOf(rawDocuments);
        }
    }

}
