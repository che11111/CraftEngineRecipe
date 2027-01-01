package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.platform.Platform;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 生成可编辑的 TrMenu 风格配方文档，每个合成器一个文件。 */
public final class RecipeFileExporter {
    private static final String SYMBOLS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private RecipeFileExporter() {
    }

    public static Result export(Path recipesDirectory, String source, List<DisplayRecipe> recipes) throws IOException {
        return export(recipesDirectory, source, source, recipes);
    }

    public static Result export(Path recipesDirectory, String source, String outputDirectory,
                                List<DisplayRecipe> recipes) throws IOException {
        if (Files.exists(target(recipesDirectory, outputDirectory))) return new Result(false, 0, 0);
        return install(recipesDirectory, outputDirectory, prepareAll(source, recipes), false, () -> true, false);
    }

    public static Result exportReplacing(Path recipesDirectory, String source,
                                         List<DisplayRecipe> recipes) throws IOException {
        return exportReplacing(recipesDirectory, source, source, recipes);
    }

    public static Result exportReplacing(Path recipesDirectory, String source, String outputDirectory,
                                         List<DisplayRecipe> recipes) throws IOException {
        return exportPreparedReplacing(recipesDirectory, outputDirectory, prepareAll(source, recipes), () -> true);
    }

    /** 在来源物品所属的调度器上开始准备，并在该调度器上分批推进。 */
    public static Preparation beginPrepare(String source, List<DisplayRecipe> recipes) {
        return beginPrepare(source, recipes, Map.of());
    }

    public static Preparation beginPrepare(String source, List<DisplayRecipe> recipes,
                                           Map<String, String> outputFileNames) {
        return beginPrepare(source, recipes, outputFileNames, Map.of());
    }

    public static Preparation beginPrepare(String source, List<DisplayRecipe> recipes,
                                           Map<String, String> outputFileNames, Map<String, String> itemAliases) {
        return new Preparation(source, recipes, outputFileNames, itemAliases);
    }

    private static Prepared prepareAll(String source, List<DisplayRecipe> recipes) {
        Preparation preparation = beginPrepare(source, recipes);
        while (!preparation.advance(Integer.MAX_VALUE, Long.MAX_VALUE)) { }
        return preparation.prepared();
    }

    /** YAML 渲染和所有文件系统操作仅使用已脱离来源对象的准备文档。 */
    public static Result exportPreparedReplacing(Path recipesDirectory, String outputDirectory,
                                                 Prepared prepared, BooleanSupplier stillCurrent) throws IOException {
        return exportPreparedReplacing(recipesDirectory, outputDirectory, prepared, stillCurrent, false);
    }

    public static Result exportPreparedReplacing(Path directory, String output, Prepared prepared,
                                                 BooleanSupplier current, boolean split) throws IOException {
        return install(directory, output, prepared, true, current, split);
    }

    private static Result install(Path recipesDirectory, String outputDirectory, Prepared prepared,
                                   boolean replace, BooleanSupplier stillCurrent, boolean split) throws IOException {
        Path target = target(recipesDirectory, outputDirectory);
        if (!replace && Files.exists(target)) return new Result(false, 0, 0);
        checkCurrent(stillCurrent);
        Map<String, String> files = render(prepared, split);
        checkCurrent(stillCurrent);
        Files.createDirectories(recipesDirectory);
        String prefix = prepared.source.replaceAll("[^a-z0-9_.-]+", "_");
        Path staging = recipesDirectory.resolve("." + prefix + "-export-" + UUID.randomUUID());
        Path backup = recipesDirectory.resolve("." + prefix + "-backup-" + UUID.randomUUID());
        Files.createDirectories(staging);
        try {
            for (var entry : files.entrySet()) {
                checkCurrent(stillCurrent);
                Path file = staging.resolve(entry.getKey());
                Files.createDirectories(file.getParent());
                Files.writeString(file, entry.getValue(), StandardCharsets.UTF_8);
            }
            checkCurrent(stillCurrent);
            if (!Files.exists(target)) {
                moveDirectory(staging, target);
            } else if (!replace) {
                return new Result(false, 0, 0);
            } else {
                moveDirectory(target, backup);
                try {
                    // 原目录移动期间可能收到更新请求或发生停用。
                    checkCurrent(stillCurrent);
                    moveDirectory(staging, target);
                } catch (IOException | RuntimeException error) {
                    if (Files.exists(backup) && !Files.exists(target)) {
                        try {
                            moveDirectory(backup, target);
                        } catch (IOException restoreError) {
                            error.addSuppressed(restoreError);
                        }
                    }
                    throw error;
                }
                deleteRecursively(backup);
            }
            return new Result(true, files.size(), prepared.recipes);
        } finally {
            deleteRecursively(staging);
        }
    }

    private static void checkCurrent(BooleanSupplier stillCurrent) {
        if (!stillCurrent.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    /** 持有来源模型，直到所有物品堆都在其所属调度器上完成序列化。 */
    public static final class Preparation {
        private final String source;
        private final Map<String, String> outputFileNames;
        private final Map<String, String> itemAliases;
        private final List<DisplayRecipe> recipes;
        private final List<RecipeItem> items = new ArrayList<>();
        private final Map<RecipeItem, Map<String, Object>> serialized = new IdentityHashMap<>();
        private final Map<String, Integer> rows = new LinkedHashMap<>();
        private final Map<String, Integer> remaining = new LinkedHashMap<>();
        private final Map<String, Map<String, Object>> documents = new LinkedHashMap<>();
        private int itemIndex;
        private int recipeIndex;
        private Prepared result;

        private Preparation(String source, List<DisplayRecipe> recipes,
                            Map<String, String> outputFileNames, Map<String, String> itemAliases) {
            this.itemAliases = Map.copyOf(itemAliases);
            this.source = java.util.Objects.requireNonNull(source);
            this.outputFileNames = outputFileNames == null ? Map.of() : Map.copyOf(outputFileNames);
            this.recipes = recipes.stream().sorted(Comparator.comparing(DisplayRecipe::id)).toList();
            Set<String> recipeIds = new java.util.HashSet<>();
            Set<RecipeItem> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            for (DisplayRecipe recipe : this.recipes) {
                if (!recipeIds.add(recipe.id())) throw new IllegalArgumentException(
                        "duplicate recipe id " + CerAddress.recipe(source, recipe.id()));
                String station = recipe.workstation().id();
                this.rows.merge(station, recipe.layout().rows(), Math::max);
                this.remaining.merge(station, 1, Integer::sum);
                this.addItem(recipe.workstation().icon(), seen);
                if (recipe.workstation().displayIcon() != null) {
                    this.addItem(recipe.workstation().displayIcon(), seen);
                }
                for (var ingredient : recipe.ingredients()) for (var item : ingredient.choices()) this.addItem(item, seen);
                for (var output : recipe.results()) this.addItem(output.item(), seen);
            }
        }

        private void addItem(RecipeItem item, Set<RecipeItem> seen) {
            if (seen.add(item)) this.items.add(item);
        }

        /** 每步序列化一个物品或装配一条配方，并在步骤之间检查时间预算。 */
        public boolean advance(int maxItems, long budgetNanos) {
            if (this.isComplete()) return true;
            if (maxItems <= 0 || budgetNanos <= 0) throw new IllegalArgumentException("preparation budget must be positive");
            long started = System.nanoTime();
            int steps = 0;
            do {
                if (this.itemIndex < this.items.size()) {
                    RecipeItem item = this.items.get(this.itemIndex++);
                    this.serialized.put(item, immutable(item(item)));
                } else if (this.recipeIndex < this.recipes.size()) {
                    DisplayRecipe recipe = this.recipes.get(this.recipeIndex++);
                    String id = recipe.workstation().id();
                    Map<String, Object> document = this.documents.computeIfAbsent(id,
                            ignored -> document(this.source, recipe, this.rows.get(id), this.serialized::get));
                    @SuppressWarnings("unchecked")
                    Map<String, Object> menus = (Map<String, Object>) document.get("Recipes");
                    menus.put(CerAddress.recipe(this.source, recipe.id()).toString(), immutable(menu(recipe, this.serialized::get)));
                    if (this.remaining.merge(id, -1, Integer::sum) == 0) {
                        document.put("Recipes", Collections.unmodifiableMap(new LinkedHashMap<>(menus)));
                        this.documents.put(id, Collections.unmodifiableMap(document));
                    }
                } else {
                    this.result = new Prepared(this.source, this.outputFileNames, this.itemAliases,
                            Collections.unmodifiableMap(new LinkedHashMap<>(this.documents)), this.recipes.size());
                    return true;
                }
            } while (++steps < maxItems && System.nanoTime() - started < budgetNanos);
            if (this.itemIndex == this.items.size() && this.recipeIndex == this.recipes.size()) {
                this.result = new Prepared(this.source, this.outputFileNames, this.itemAliases,
                        Collections.unmodifiableMap(new LinkedHashMap<>(this.documents)), this.recipes.size());
            }
            return this.isComplete();
        }

        public boolean isComplete() { return this.result != null; }
        public boolean complete() { return this.isComplete(); }
        public Prepared prepared() {
            if (!this.isComplete()) throw new IllegalStateException("export preparation is incomplete");
            return this.result;
        }
    }

    /** 仅包含脱离来源对象的文档映射、字符串、数值和已序列化字节数组。 */
    public static final class Prepared {
        private final String source;
        private final Map<String, String> outputFileNames;
        private final Map<String, String> itemAliases;
        private final Map<String, Map<String, Object>> documents;
        private final int recipes;
        private Prepared(String source, Map<String, String> outputFileNames, Map<String, String> itemAliases,
                         Map<String, Map<String, Object>> documents, int recipes) {
            this.source = source;
            this.outputFileNames = Map.copyOf(outputFileNames);
            this.itemAliases = itemAliases;
            this.documents = documents;
            this.recipes = recipes;
        }
        public String source() { return this.source; }
        public int files() { return this.documents.size(); }
        public int recipes() { return this.recipes; }
    }

    private static Map<String, Object> immutable(Map<String, Object> values) {
        Map<String, Object> result = new LinkedHashMap<>();
        values.forEach((key, value) -> result.put(key, immutableValue(value)));
        return Collections.unmodifiableMap(result);
    }

    private static Object immutableValue(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, child) -> result.put(String.valueOf(key), immutableValue(child)));
            return Collections.unmodifiableMap(result);
        }
        if (value instanceof List<?> list) return list.stream().map(RecipeFileExporter::immutableValue).toList();
        if (value instanceof byte[] bytes) return bytes.clone();
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        throw new IllegalArgumentException("unsupported prepared document value: " + value.getClass().getName());
    }

    private static Path target(Path recipesDirectory, String outputDirectory) throws IOException {
        if (outputDirectory == null || outputDirectory.isBlank()
                || outputDirectory.startsWith(".") || outputDirectory.contains("..")
                || outputDirectory.contains("/") || outputDirectory.contains("\\")) {
            throw new IOException("invalid recipe output directory: " + outputDirectory);
        }
        Path target = recipesDirectory.resolve(outputDirectory).normalize();
        if (!target.startsWith(recipesDirectory.normalize())) {
            throw new IOException("invalid recipe output directory: " + outputDirectory);
        }
        return target;
    }

    private static Map<String, String> render(Prepared prepared, boolean split) {
        Map<String, String> files = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        if (!prepared.itemAliases.isEmpty()) {
            String name = "item-aliases.yml";
            names.put(name, "item-aliases");
            files.put(name, dump(prepared.source, Map.of("item-aliases", new java.util.TreeMap<>(prepared.itemAliases))));
        }
        prepared.documents.forEach((station, document) -> {
            String name = uniqueFile(station, prepared.outputFileNames, names);
            names.put(name, station);
            if (split) {
                String scope = prepared.source + "/" + name.substring(0, name.length() - 4);
                new SplitRecipeExporter(scope).documents(name, document)
                        .forEach((key, value) -> files.put(key, dump(prepared.source, value)));
            } else files.put(name, dump(prepared.source, document));
        });
        return files;
    }

    private static void moveDirectory(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target);
        }
    }

    public record Result(boolean installed, int files, int recipes) {
    }

    private static String uniqueFile(String workstation, Map<String, String> preferred,
                                     Map<String, String> existing) {
        String configured = preferred.get(workstation);
        String base = configured == null ? sanitize(workstation) : safeFileBase(configured);
        String name = base + ".yml";
        if (!existing.containsKey(name)) return name;
        return base + "-" + Integer.toHexString(workstation.hashCode()) + ".yml";
    }

    private static String safeFileBase(String value) {
        String base = value == null ? "" : value.trim();
        if (!base.matches("[a-z0-9_.-]+") || base.startsWith(".") || base.contains("..")) {
            throw new IllegalArgumentException("invalid recipe file name: " + value);
        }
        return base.endsWith(".yml") ? base.substring(0, base.length() - 4) : base;
    }

    private static void writeQuery(Map<String, Object> fields, QueryPolicy policy) {
        fields.put("Query-Recipe", policy.recipe());
        fields.put("Query-Usage", policy.usage());
    }

    private static String sanitize(String workstation) {
        String path = workstation;
        int separator = path.indexOf(':');
        if (separator >= 0) path = path.substring(separator + 1);
        String sanitized = path.replaceAll("[^a-z0-9._-]+", "_").replaceAll("^_+|_+$", "");
        return sanitized.isBlank() ? "workstation" : sanitized;
    }

    private static Map<String, Object> document(String source, DisplayRecipe first, int rows,
                                                 Function<RecipeItem, Map<String, Object>> items) {
        Map<String, Object> root = new LinkedHashMap<>();
        if (first.layout().titleTranslations() != null) {
            root.put("Title", first.layout().titleTranslations().translations());
        } else {
            putTitle(root, first.layout().title() == null
                    ? first.workstation().name() : first.layout().title());
        }
        root.put("Layout", List.copyOf(transparentLayout(rows)));
        Map<String, Object> station = new LinkedHashMap<>();
        String id = first.workstation().id();
        station.put("id", CerAddress.station(CerAddress.stationOwner(source, id), id).toString());
        if (first.workstation().name() != null) station.put("name", first.workstation().name());
        if (first.workstation().localizedText() != null) {
            station.put("Name-Translations", first.workstation().localizedText().translations());
        }
        station.put("icon", items.apply(first.workstation().icon()));
        if (first.workstation().displayIcon() != null) {
            station.put("display-icon", items.apply(first.workstation().displayIcon()));
        }
        root.put("Workstation", immutable(station));
        root.put("Recipes", new LinkedHashMap<String, Object>());
        return root;
    }

    private static String dump(String source, Map<String, Object> root) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(0);
        options.setPrettyFlow(true);
        options.setAllowUnicode(true);
        options.setSplitLines(false);
        String body = new Yaml(options).dump(root);
        return "# CER exported these recipes from " + source + ". CER reads this file directly after export.\n"
                + "# 此文件由 CER 从来源一次性生成；生成后，CER 直接读取此文件。\n"
                + "# 使用 Title/Layout/Icons 结构，每个图标通过 Usage 声明用途。\n"
                + "# The menu uses Title/Layout/Icons. Each icon declares its role with Usage.\n" + body;
    }

    private static List<String> transparentLayout(int rows) {
        List<String> result = new ArrayList<>();
        for (int row = 0; row < Math.max(1, Math.min(6, rows)); row++) result.add("         ");
        return result;
    }

    private static Map<String, Object> menu(DisplayRecipe recipe, Function<RecipeItem, Map<String, Object>> items) {
        Map<String, Object> menu = new LinkedHashMap<>();
        if (recipe.layout().titleTranslations() != null) menu.put("Title", recipe.layout().titleTranslations().translations());
        else if (recipe.layout().title() != null) putTitle(menu, recipe.layout().title());
        if (!recipe.description().isEmpty()) menu.put("Description", recipe.description());
        if (recipe.permission() != null) menu.put("Permission", recipe.permission());
        RecipeLayout layout = recipe.layout();
        Map<String, Object> options = new LinkedHashMap<>();
        if (layout.page() != null) options.put("Page", layout.page());
        else if (layout.nativeUi()) options.put("Native-UI", true);
        DefaultRecipePage preset = DefaultRecipePage.fromLayout(layout);
        if (preset != null || layout.automatic()) {
            options.put("Default-Layout", layout.automatic() ? "auto" : preset.id());
        } else if (!layout.pattern().isEmpty() || recipe.ingredients().stream().anyMatch(i -> i.slot() < 0)
                || recipe.results().stream().anyMatch(r -> r.slot() < 0)) {
            // Layout 绑定固定图标；Content-Slots 保留自动槽位，包括无图案页面的自由分配。
            options.put("Content-Slots", layout.pattern());
        }
        if (!options.isEmpty()) menu.put("Options", options);

        List<String> rows = transparentLayout(layout.rows());
        Map<String, Object> icons = new LinkedHashMap<>();
        int nextSymbol = 0;
        if (layout.workstationSlot() >= 0) {
            String symbol = nextSymbol(nextSymbol++);
            putControl(rows, layout.workstationSlot(), symbol.charAt(0));
            Map<String, Object> icon = new LinkedHashMap<>(Map.of("Display",
                    items.apply(recipe.workstation().recipeIcon())));
            icon.put("Usage", "button");
            icon.put("Button", "workstation");
            writeQuery(icon, recipe.workstation().query());
            icons.put(symbol, icon);
        }
        if (layout.informationSlot() >= 0) {
            String symbol = nextSymbol(nextSymbol++);
            putControl(rows, layout.informationSlot(), symbol.charAt(0));
            Map<String, Object> icon = new LinkedHashMap<>(display("minecraft:paper", null, null, null));
            icon.put("Usage", "button");
            icon.put("Button", "information");
            icon.put("Information", recipe.description());
            icons.put(symbol, icon);
        }
        if (layout.previousSlot() >= 0) {
            String symbol = nextSymbol(nextSymbol++);
            putControl(rows, layout.previousSlot(), symbol.charAt(0));
            Map<String, Object> icon = new LinkedHashMap<>(display("minecraft:spectral_arrow", null, null, null));
            icon.put("Usage", "button");
            icon.put("Button", "previous");
            icons.put(symbol, icon);
        }
        if (layout.backSlot() >= 0) {
            String symbol = nextSymbol(nextSymbol++);
            putControl(rows, layout.backSlot(), symbol.charAt(0));
            Map<String, Object> icon = new LinkedHashMap<>(display("minecraft:barrier", null, null, null));
            icon.put("Usage", "button");
            icon.put("Button", "back");
            icons.put(symbol, icon);
        }
        if (layout.nextSlot() >= 0) {
            String symbol = nextSymbol(nextSymbol++);
            putControl(rows, layout.nextSlot(), symbol.charAt(0));
            Map<String, Object> icon = new LinkedHashMap<>(display("minecraft:spectral_arrow", null, null, null));
            icon.put("Usage", "button");
            icon.put("Button", "next");
            icons.put(symbol, icon);
        }

        for (int index = 0; index < recipe.ingredients().size(); index++) {
            RecipeIngredient ingredient = recipe.ingredients().get(index);
            String symbol = nextSymbol(nextSymbol++);
            Map<String, Object> icon = new LinkedHashMap<>();
            positionIcon(rows, ingredient.slot(), symbol, icon);
            icon.put("Usage", ingredient.role() == RecipeIngredient.Role.INFO ? "decoration" : "ingredient");
            icon.put("Amount", ingredient.amount());
            writeQuery(icon, ingredient.query());
            boolean transparentDescription = (recipe.id().startsWith("farmersdelight:special/")
                    || recipe.id().startsWith("farmersdelightpro:special/"))
                    && ingredient.slot() == 4 && ingredient.role() == RecipeIngredient.Role.INFO;
            if (ingredient.role() != RecipeIngredient.Role.INGREDIENT
                    && ingredient.role() != RecipeIngredient.Role.INFO) {
                icon.put("Role", ingredient.role().name());
            }
            if (ingredient.choices().size() > 1) {
                List<Map<String, Object>> choices = new ArrayList<>();
                for (RecipeItem choice : ingredient.choices()) {
                    choices.add(Map.of("Display", transparentDescription ? transparentItem(choice) : items.apply(choice)));
                }
                icon.put("Choices", choices);
            } else if (!ingredient.choices().isEmpty()) {
                icon.put("Display", transparentDescription
                        ? transparentItem(ingredient.choices().getFirst())
                        : items.apply(ingredient.choices().getFirst()));
            }
            icons.put(symbol, icon);
        }
        for (int index = 0; index < recipe.results().size(); index++) {
            RecipeResult result = recipe.results().get(index);
            String symbol = nextSymbol(nextSymbol++);
            Map<String, Object> icon = new LinkedHashMap<>();
            positionIcon(rows, result.slot(), symbol, icon);
            icon.put("Display", items.apply(result.item()));
            icon.put("Usage", "result");
            icon.put("Amount", result.amount());
            writeQuery(icon, result.query());
            if (result.note() != null && !result.note().isBlank()) icon.put("Note", result.note());
            icons.put(symbol, icon);
        }
        menu.put("Layout", rows);
        menu.put("Icons", icons);
        return menu;
    }

    private static String nextSymbol(int index) {
        return index < SYMBOLS.length() ? String.valueOf(SYMBOLS.charAt(index)) : "item-" + (index + 1);
    }

    private static void positionIcon(List<String> rows, int slot, String symbol, Map<String, Object> icon) {
        if (slot < 0) return;
        if (symbol.length() == 1) putControl(rows, slot, symbol.charAt(0));
        else icon.put("Slot", slot);
    }

    private static void putControl(List<String> rows, int slot, char symbol) {
        if (slot < 0) return;
        int row = slot / 9;
        char[] chars = rows.get(row).toCharArray();
        chars[slot % 9] = symbol;
        rows.set(row, new String(chars));
    }

    private static String title(String raw) {
        if (raw == null || !raw.startsWith(RecipeLayout.JSON_TITLE_PREFIX)) return raw;
        try {
            return MiniMessage.miniMessage().serialize(GsonComponentSerializer.gson()
                    .deserialize(raw.substring(RecipeLayout.JSON_TITLE_PREFIX.length())));
        } catch (RuntimeException ignored) {
            return "配方";
        }
    }

    private static void putTitle(Map<String, Object> target, String raw) {
        if (raw != null && raw.startsWith(RecipeLayout.JSON_TITLE_PREFIX)) {
            String json = raw.substring(RecipeLayout.JSON_TITLE_PREFIX.length());
            target.put("Title-Data", java.util.Base64.getEncoder()
                    .encodeToString(json.getBytes(StandardCharsets.UTF_8)));
        } else {
            target.put("Title", title(raw));
        }
    }

    private static Map<String, Object> display(String material, String name, List<String> lore, byte[] data) {
        Map<String, Object> display = new LinkedHashMap<>();
        display.put("Material", CerItemId.format(RecipeItem.of(material)));
        if (name != null) display.put("Name", name);
        if (lore != null) display.put("Lore", lore);
        if (data != null) display.put("Data", data);
        return Map.of("Display", display);
    }

    private static Map<String, Object> item(RecipeItem item) {
        Map<String, Object> display = new LinkedHashMap<>();
        display.put("Material", CerItemId.format(item));
        putName(display, item);
        if (item.lore() != null) display.put("Lore", item.lore());
        if (!item.localizedLore().isEmpty()) {
            display.put("Lore-Translations", item.localizedLore().stream()
                    .map(dev.che1s.craftenginerecipe.api.LocalizedText::translations).toList());
        }
        ItemStack icon = item.icon();
        if (icon != null) {
            ItemMeta meta = icon.getItemMeta();
            String model = meta == null ? null : Platform.current().items().get(meta);
            if (model != null) display.put("Item-Model", model);
        }
        if (icon == null && item.id().equals("minecraft:air")
                && !item.provider().equals("craftengine") && !item.provider().equals("minecraft")) {
            // 来源插件生成的透明假按钮只提供图片命名空间；使用空气载体避免 HUD 名称和 Lore。
            display.put("Item-Model", item.provider() + ":fake_button");
            display.put("Hide-Tooltip", true);
        }
        if (icon != null && !item.provider().equals("craftengine") && !item.provider().equals("minecraft")) {
            try {
                display.put("Data", icon.asOne().serializeAsBytes());
            } catch (RuntimeException | LinkageError ignored) {
                // 当前服务器无法序列化图标时，仍可使用材质或来源插件重新构建物品。
            }
        }
        return display;
    }

    private static Map<String, Object> transparentItem(RecipeItem item) {
        Map<String, Object> display = new LinkedHashMap<>();
        display.put("Material", CerItemId.format(RecipeItem.of("minecraft:air")));
        putName(display, item);
        if (item.lore() != null) display.put("Lore", item.lore());
        if (!item.localizedLore().isEmpty()) {
            display.put("Lore-Translations", item.localizedLore().stream()
                    .map(dev.che1s.craftenginerecipe.api.LocalizedText::translations).toList());
        }
        return display;
    }

    private static void putName(Map<String, Object> display, RecipeItem item) {
        if (!item.localizedNames().isEmpty()) {
            Map<String, String> ordered = new LinkedHashMap<>();
            for (String locale : LanguageManager.supportedLocales()) {
                String value = item.localizedNames().get(locale);
                if (value != null) ordered.put(locale, value);
            }
            item.localizedNames().forEach(ordered::putIfAbsent);
            display.put("Name", ordered);
        } else if (item.name() != null) {
            display.put("Name", item.name());
        }
    }

    private static void deleteRecursively(Path directory) {
        try (var paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }
}
