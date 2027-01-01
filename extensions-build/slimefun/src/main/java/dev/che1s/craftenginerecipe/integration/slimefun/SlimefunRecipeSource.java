package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 读取 Slimefun 已注册的物品和配方，按 RecipeType 生成 CER 展示配方。 */
public final class SlimefunRecipeSource implements RecipeSource {
    public static final String SOURCE_ID = "slimefun";
    public static final String PLUGIN_NAME = "Slimefun";
    public static final String PLUGIN_MAIN_CLASS =
            "io.github.thebusybiscuit.slimefun4.implementation.Slimefun";

    private static final String ROOT = "io.github.thebusybiscuit.slimefun4.";
    private static final String SLIMEFUN_ITEM = ROOT + "api.items.SlimefunItem";
    private static final String PERMISSION = "slimefun.command.guide";
    private static final String ITEM_MODELS_FILE = "item-models.yml";
    private static final String CRAFTENGINE_CONFIG = "CraftEngine/config.yml";
    private static final String EXTERNAL_RESOURCE_PACK = "CraftEngine/merge/Slimefun.zip";
    private static final String RECIPE_DIRECTORY = "CraftEngineRecipe/recipes/slimefun";
    private static final Pattern DEFAULT_STATION_MODEL = Pattern.compile(
            "Item-Model:\\s*cer_slimefun_gui:workstation_2x2/default_([a-z0-9_]+)");
    private static final int WORKSTATION_SLOT = 9;
    private static final int HIDDEN_SLOT = -1;
    private static final int RESULT_SLOT = 25;
    private static final List<Integer> INGREDIENT_SLOTS =
            List.of(12, 13, 14, 21, 22, 23, 30, 31, 32);
    private static final String INFINITY_FORGE_WORKSTATION =
            "slimefun:infinityexpansion/infinity_forge";
    private static final List<Integer> SIX_BY_SIX_INGREDIENT_SLOTS = List.of(
            0, 1, 2, 3, 4, 5,
            9, 10, 11, 12, 13, 14,
            18, 19, 20, 21, 22, 23,
            27, 28, 29, 30, 31, 32,
            36, 37, 38, 39, 40, 41,
            45, 46, 47, 48, 49, 50);
    private static final String SINGULARITY_CONSTRUCTOR_WORKSTATION =
            "slimefun:infinityexpansion/singularity_constructor";
    private static final List<Integer> SINGULARITY_CONSTRUCTOR_INGREDIENT_SLOTS =
            List.of(22);
    private static final int SIX_BY_SIX_WORKSTATION_SLOT = 7;
    private static final int SIX_BY_SIX_RESULT_SLOT = 52;
    private static final long POLL_NANOS = 5_000_000_000L;
    private static final Map<String, StationIcon> STATION_ICONS = Map.of(
            "slimefun:interact", new StationIcon(Material.EXPERIENCE_BOTTLE),
            "slimefun:barter_drop", new StationIcon(Material.EMERALD));

    // 这些配方类型只公开用于指南显示的占位物品。先查找已注册的机器，
    // 再根据资源包是否提供对应模型选用 SF Rebuild 的外观。
    private record Machine(String itemId, Material packMaterial, int packModel) {}
    private static final Machine TINKERS_WORKBENCH =
            new Machine("TINKERS_WORKBENCH", Material.FLETCHING_TABLE, 2301169);
    private static final Machine TINKERS_SMELTERY =
            new Machine("TINKERS_SMELTERY_CORE", Material.CHISELED_POLISHED_BLACKSTONE, 2301170);
    private static final Map<String, Machine> MACHINES = Map.of(
            "slimetinker:dummy-workbench", TINKERS_WORKBENCH,
            "slimetinker:tinkers-workbench", TINKERS_WORKBENCH,
            "slimetinker:dummy-smeltery-alloy", TINKERS_SMELTERY,
            "slimetinker:dummy-smeltery-molten", TINKERS_SMELTERY,
            "slimetinker:dummy-smeltery", TINKERS_SMELTERY,
            "slimetinker:dummy-table", new Machine("TINKERS_ARMOUR_TABLE", Material.SMITHING_TABLE, 2301172),
            "infinityexpansion:infinity_forge", new Machine("INFINITY_FORGE", Material.RESPAWN_ANCHOR, 2200679));

    private final Object source;
    private final SlimefunReflection reflection;
    private final BooleanSupplier enabled;
    private final SourceText text;
    private final Logger logger;
    private final Path itemModelsFile;
    private final SlimefunStationModels stationModels;
    private volatile Map<String, Integer> itemModels;
    private final Set<String> warned = new LinkedHashSet<>();
    private Path extensionJar;
    private Path extensionLanguages;
    private long checkedAt;
    private long fingerprint = Long.MIN_VALUE;
    private long revision;
    private long itemModelsModified = -1L;
    private long itemModelsSize = -1L;

    public SlimefunRecipeSource(SourceContext context, Plugin source) {
        this(source, new SlimefunReflection(source.getClass().getClassLoader()),
                () -> source.isEnabled() && context.sourceEnabled(SOURCE_ID),
                context.text(SOURCE_ID), context.logger(),
                source.getDataFolder().toPath().resolve(ITEM_MODELS_FILE),
                source.getDataFolder().toPath().getParent());
        this.extensionJar = context.extensionJar();
        this.extensionLanguages = context.extensionDataFolder().resolve("lang");
    }

    SlimefunRecipeSource(Object source, SlimefunReflection reflection,
                         BooleanSupplier enabled, SourceText text, Logger logger) {
        this(source, reflection, enabled, text, logger, null, null);
    }

    SlimefunRecipeSource(Object source, SlimefunReflection reflection,
                         BooleanSupplier enabled, SourceText text, Logger logger,
                         Path itemModelsFile, Path pluginsFolder) {
        this.source = source;
        this.reflection = reflection;
        this.enabled = enabled;
        this.text = text == null ? SourceText.fallbacks() : text;
        this.logger = logger == null
                ? Logger.getLogger(SlimefunRecipeSource.class.getName()) : logger;
        this.itemModelsFile = itemModelsFile;
        this.itemModels = loadItemModels(itemModelsFile);
        this.stationModels = SlimefunStationModels.install(
                pluginsFolder, this.logger, stationModelRequests(pluginsFolder));
        refreshItemModels();
        validateExternalResourcePack(pluginsFolder);
    }

    @Override
    public String id() {
        return SOURCE_ID;
    }

    @Override
    public boolean ready() {
        return this.source != null && this.enabled.getAsBoolean() && registry() != null;
    }

    @Override
    public synchronized long revision() {
        long now = System.nanoTime();
        if (this.checkedAt != 0 && now - this.checkedAt < POLL_NANOS) return this.revision;
        this.checkedAt = now;
        refreshItemModels();
        long next = ready() ? fingerprint(items()) : 0L;
        if (next != this.fingerprint) {
            this.fingerprint = next;
            this.revision++;
        }
        return this.revision;
    }

    @Override
    public List<DisplayRecipe> capture() {
        if (!ready()) throw new IllegalStateException("Slimefun item registry is unavailable");
        refreshItemModels();
        ItemResolver resolver = new ItemResolver();
        List<DisplayRecipe> recipes = new ArrayList<>();
        for (Object item : items()) {
            safely(recipes, item, resolver);
        }
        recipes.sort(java.util.Comparator.comparing(DisplayRecipe::id));
        return List.copyOf(recipes);
    }

    private void safely(List<DisplayRecipe> recipes, Object item, ItemResolver resolver) {
        String id = string(call(item, "getId"));
        try {
            DisplayRecipe recipe = recipe(item, resolver);
            if (recipe != null) recipes.add(recipe);
        } catch (RuntimeException | LinkageError error) {
            warn("item/" + id, error);
        }
    }

    private DisplayRecipe recipe(Object item, ItemResolver resolver) {
        Object rawType = call(item, "getRecipeType");
        if (rawType == null) return null;
        String typeKey = recipeTypeKey(rawType);
        if (typeKey.equals("slimefun:null")) return null;
        String stationId = workstationId(typeKey);
        boolean infinityForge = INFINITY_FORGE_WORKSTATION.equals(stationId);
        boolean singularityConstructor = SINGULARITY_CONSTRUCTOR_WORKSTATION.equals(stationId);

        ItemStack[] rawRecipe = stacks(call(item, "getRecipe"));
        if (rawRecipe.length == 0) return null;
        boolean sixBySixLayout = infinityForge
                || rawRecipe.length > 9 && !singularityConstructor;
        List<Integer> ingredientSlots = sixBySixLayout ? SIX_BY_SIX_INGREDIENT_SLOTS
                : singularityConstructor ? SINGULARITY_CONSTRUCTOR_INGREDIENT_SLOTS
                : INGREDIENT_SLOTS;
        CompactedIngredients compacted = singularityConstructor
                ? compactIngredients(rawRecipe, ingredientSlots, resolver)
                : ingredients(rawRecipe, ingredientSlots, resolver);
        List<RecipeIngredient> ingredients = compacted.ingredients();
        if (ingredients.isEmpty()) return null;

        ItemStack output = stack(call(item, "getRecipeOutput"));
        if (!usable(output)) output = stack(call(item, "getItem"));
        if (!usable(output)) return null;

        Object typeIcon = call(rawType, "toItem");
        Machine machine = MACHINES.get(typeKey);
        if (machine != null) {
            Object registered = call(this.reflection.type(SLIMEFUN_ITEM), "getById", machine.itemId());
            ItemStack actual = stack(call(registered, "getItem"));
            if (usable(actual)) typeIcon = actual;
        }
        RecipeItem stationIcon = workstationItem(typeKey, typeIcon, resolver);
        RecipeItem stationDisplayIcon = null;
        ItemStack icon = stationIcon.icon();
        if (icon != null) {
            ItemMeta meta = icon.getItemMeta();
            int cmd = meta != null && meta.hasCustomModelData() ? meta.getCustomModelData() : 0;
            if (meta != null && !hasItemModelComponent(meta)) {
                NamespacedKey wrapper = this.stationModels.itemModel(icon.getType(), cmd);
                if (machine != null && cmd == 0) {
                    NamespacedKey packed = this.stationModels.itemModel(machine.packMaterial(), machine.packModel());
                    if (packed != null) {
                        String file = machine.packMaterial().getKey().getKey() + "_" + machine.packModel();
                        stationIcon = withItemModel(stationIcon, new NamespacedKey("sf_rebuild", file));
                        wrapper = packed;
                    }
                }
                if (wrapper != null) stationDisplayIcon = withItemModel(stationIcon, wrapper);
            }
        }
        String typeName = recipeTypeName(rawType, typeKey);
        var names = resolver.languages.station(typeKey, stationIcon, typeName, this.text);
        String stationName = this.text.text("station.name", "Slimefun · {station}",
                "station", typeName);
        String title = this.text.deferred("recipe.station-title", "<white>粘液科技·{station}</white>",
                "station", names.type());
        RecipeWorkstation station = new RecipeWorkstation(
                stationId, names.localizePlaceholder(stationIcon), stationName, names.directory(),
                names.localizePlaceholder(stationDisplayIcon));
        RecipeLayout layout = new RecipeLayout(6, title,
                sixBySixLayout ? SIX_BY_SIX_WORKSTATION_SLOT : WORKSTATION_SLOT,
                HIDDEN_SLOT, HIDDEN_SLOT, HIDDEN_SLOT, HIDDEN_SLOT);
        RecipeResult result = new RecipeResult(
                resolver.item(output), Math.max(1, output.getAmount()),
                sixBySixLayout ? SIX_BY_SIX_RESULT_SLOT : RESULT_SLOT, null);

        List<String> description = new ArrayList<>();
        description.add(this.text.deferred("note.type", "配方类型：{type}",
                "type", names.type()));
        if (singularityConstructor) {
            description.add(this.text.deferred("note.amount", "总需求：{amount}",
                    "amount", String.valueOf(compacted.totalAmount())));
        }
        Object group = call(item, "getItemGroup");
        if (group != null) {
            String groupName = displayName(null, string(call(group, "getUnlocalizedName")));
            if (!groupName.isBlank() && !(sixBySixLayout && groupName.contains("错误配方"))) {
                description.add(this.text.deferred("note.group", "物品分类：{group}",
                        "group", resolver.languages.note(string(call(group, "getKey")), groupName, false, this.text)));
            }
        }
        if (Boolean.TRUE.equals(call(item, "hasResearch"))) {
            Object research = call(item, "getResearch");
            String researchName = displayName(null,
                    string(call(research, "getUnlocalizedName")));
            if (!researchName.isBlank()) {
                description.add(this.text.deferred("note.research", "研究：{research}",
                        "research", resolver.languages.note(string(call(research, "getKey")), researchName, true, this.text)));
            }
        }

        return new DisplayRecipe(
                recipeId(typeKey, string(call(item, "getId"))),
                station,
                layout,
                ingredients,
                List.of(result),
                description,
                PERMISSION,
                player -> this.enabled.getAsBoolean());
    }

    private CompactedIngredients ingredients(ItemStack[] rawRecipe, List<Integer> slots,
                                             ItemResolver resolver) {
        List<RecipeIngredient> ingredients = new ArrayList<>();
        long totalAmount = 0;
        for (int index = 0; index < rawRecipe.length; index++) {
            ItemStack stack = rawRecipe[index];
            if (!usable(stack)) continue;
            int amount = Math.max(1, stack.getAmount());
            totalAmount += amount;
            ingredients.add(new RecipeIngredient(
                    List.of(resolver.item(stack)),
                    amount,
                    index < slots.size() ? slots.get(index) : -1,
                    RecipeIngredient.Role.INGREDIENT));
        }
        return new CompactedIngredients(List.copyOf(ingredients), totalAmount);
    }

    /**
     * 奇点构造机把总需求拆成多个 64 个堆，原始数组会因此重复几十次。
     * 展示页改为一个输入图标，并在详情中注明总需求。
     */
    private CompactedIngredients compactIngredients(ItemStack[] rawRecipe, List<Integer> slots,
                                                    ItemResolver resolver) {
        Map<String, AggregateIngredient> aggregate = new java.util.LinkedHashMap<>();
        long totalAmount = 0;
        for (ItemStack stack : rawRecipe) {
            if (!usable(stack)) continue;
            int amount = Math.max(1, stack.getAmount());
            totalAmount += amount;
            RecipeItem item = resolver.item(stack);
            String key = item.provider() + '\0' + item.id();
            aggregate.compute(key, (ignored, current) -> current == null
                    ? new AggregateIngredient(item, amount)
                    : new AggregateIngredient(current.item(),
                    (int) Math.min(Integer.MAX_VALUE, (long) current.amount() + amount)));
        }
        List<RecipeIngredient> ingredients = new ArrayList<>();
        int index = 0;
        for (AggregateIngredient ingredient : aggregate.values()) {
            ingredients.add(new RecipeIngredient(
                    List.of(ingredient.item()),
                    ingredient.amount(),
                    index < slots.size() ? slots.get(index) : -1,
                    RecipeIngredient.Role.INGREDIENT));
            index++;
        }
        return new CompactedIngredients(List.copyOf(ingredients), totalAmount);
    }

    private Object registry() {
        Class<?> slimefun = reflection.type(ROOT + "implementation.Slimefun");
        Object instance = reflection.call(slimefun, "instance");
        if (instance == null || this.source == null) return null;
        return reflection.call(slimefun, "getRegistry");
    }

    private List<?> items() {
        Object registry = registry();
        Object enabledItems = call(registry, "getEnabledSlimefunItems");
        return enabledItems instanceof Collection<?> collection ? new ArrayList<>(collection) : List.of();
    }

    private Set<SlimefunStationModels.StationModelRequest> stationModelRequests(Path pluginsFolder) {
        Set<SlimefunStationModels.StationModelRequest> requests = new LinkedHashSet<>();
        for (StationIcon icon : STATION_ICONS.values()) {
            requests.add(new SlimefunStationModels.StationModelRequest(icon.material(), 0));
        }
        for (Machine machine : MACHINES.values()) {
            requests.add(new SlimefunStationModels.StationModelRequest(machine.packMaterial(), machine.packModel()));
        }
        for (Object item : items()) {
            Object type = call(item, "getRecipeType");
            Object typeIcon = type == null ? null : call(type, "toItem");
            if (typeIcon instanceof ItemStack stack && usable(stack)) {
                ItemMeta meta = stack.getItemMeta();
                int customModelData = meta != null && meta.hasCustomModelData()
                        ? meta.getCustomModelData() : 0;
                requests.add(new SlimefunStationModels.StationModelRequest(
                        stack.getType(), customModelData));
            }
        }
        addExportedDefaultMaterials(requests, pluginsFolder);
        return Set.copyOf(requests);
    }

    private static void addExportedDefaultMaterials(
            Set<SlimefunStationModels.StationModelRequest> requests, Path pluginsFolder) {
        if (pluginsFolder == null) return;
        Path directory = pluginsFolder.resolve(RECIPE_DIRECTORY);
        if (!Files.isDirectory(directory)) return;
        try (Stream<Path> files = Files.walk(directory)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".yml")).toList()) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                Matcher matcher = DEFAULT_STATION_MODEL.matcher(content);
                while (matcher.find()) {
                    Material material = Material.matchMaterial(matcher.group(1));
                    if (material != null) {
                        requests.add(new SlimefunStationModels.StationModelRequest(material, 0));
                    }
                }
            }
        } catch (IOException error) {
            // 无法读取导出文件时，仍以注册表生成的模型请求为准。
        }
    }

    private long fingerprint(List<?> items) {
        long result = items.size();
        result = mix(result, itemModelsFingerprint());
        for (Object item : items) {
            result = mix(result, hash(call(item, "getId")));
            Object type = call(item, "getRecipeType");
            result = mix(result, hash(recipeTypeKey(type)));
            result = mix(result, stackFingerprint(stack(call(item, "getRecipeOutput"))));
            ItemStack[] ingredients = stacks(call(item, "getRecipe"));
            result = mix(result, ingredients.length);
            for (ItemStack ingredient : ingredients) {
                result = mix(result, stackFingerprint(ingredient));
            }
        }
        return result;
    }

    private Object call(Object receiver, String method, Object... arguments) {
        return receiver == null ? null : this.reflection.call(receiver, method, arguments);
    }

    private String recipeTypeKey(Object recipeType) {
        Object result = call(recipeType, "getKey");
        return result == null ? "slimefun:unknown" : result.toString();
    }

    private static String workstationId(String recipeTypeKey) {
        return "slimefun:" + recipeTypePath(recipeTypeKey);
    }

    static String recipeId(String typeKey, String itemId) {
        return "slimefun:" + recipeTypePath(typeKey) + "/" + normalizedId(itemId);
    }

    private static String recipeTypePath(String key) {
        if (key == null || key.isBlank()) return "unknown";
        int separator = key.indexOf(':');
        String namespace = separator < 0 ? "slimefun" : key.substring(0, separator);
        String path = separator < 0 ? key : key.substring(separator + 1);
        return namespace.equals("slimefun")
                ? normalizedSegment(path) : normalizedSegment(namespace) + "/" + normalizedSegment(path);
    }

    private static String normalizedId(String value) {
        String id = value == null || value.isBlank() ? "unknown" : value.toLowerCase(Locale.ROOT);
        String normalized = normalizedSegment(id);
        if (id.matches("[a-z0-9/._-]+")) return normalized;
        // 中文等内部 ID 不能只替换成下划线，否则不同物品会导出为同一个地址。
        return normalized + "_" + UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8))
                .toString().replace("-", "");
    }

    private static String normalizedSegment(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9/._-]+", "_")
                .replaceAll("^_+|_+$", "");
        return normalized.isBlank() ? "unknown" : normalized;
    }

    private String recipeTypeName(Object recipeType, String key) {
        ItemStack icon = stack(call(recipeType, "toItem"));
        String path = key.contains(":") ? key.substring(key.indexOf(':') + 1) : key;
        String name = displayName(icon, path);
        if (!name.isBlank()) return name;
        return humanize(path);
    }

    private RecipeItem workstationItem(String typeKey, Object typeIcon, ItemResolver resolver) {
        StationIcon custom = STATION_ICONS.get(typeKey);
        if (custom != null) {
            try {
                ItemStack stack = new ItemStack(custom.material());
                return resolver.item(stack);
            } catch (RuntimeException | LinkageError ignored) {
                // 单元测试和旧版服务端可能没有完整物品实现，退回来源图标以避免丢失配方。
            }
        }
        return typeIcon instanceof ItemStack stack && usable(stack)
                ? resolver.item(stack)
                : RecipeItem.of("minecraft:crafting_table");
    }

    private static RecipeItem withItemModel(RecipeItem item, NamespacedKey model) {
        ItemStack icon = item.icon();
        ItemMeta meta = icon.getItemMeta();
        meta.setItemModel(model);
        icon.setItemMeta(meta);
        return new RecipeItem(item.provider(), item.id(), icon, item.name(), item.lore(),
                item.localizedNames(), item.localizedLore());
    }

    static StationIcon stationIcon(String typeKey) {
        return STATION_ICONS.get(typeKey);
    }

    static StationIcon stationDisplayIcon(String typeKey) {
        return STATION_ICONS.get(typeKey);
    }

    private static String displayName(ItemStack stack, String fallback) {
        if (usable(stack)) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null && meta.displayName() != null) {
                String name = PlainTextComponentSerializer.plainText().serialize(meta.displayName()).trim();
                if (!name.isBlank()) return name;
            }
            if (fallback != null && !fallback.isBlank()) return humanize(fallback);
            String material = stack.getType().getKey().toString();
            if (!material.isBlank() && !material.equals("minecraft:air")) {
                String path = material.substring(material.indexOf(':') + 1);
                return humanize(path);
            }
        }
        return fallback == null || fallback.isBlank() ? "Slimefun" : humanize(fallback);
    }

    private static String humanize(String value) {
        if (value == null || value.isBlank()) return "Slimefun";
        String clean = value.replace('_', ' ').replace('-', ' ').trim();
        StringBuilder result = new StringBuilder(clean.length());
        boolean upper = true;
        for (char character : clean.toCharArray()) {
            if (Character.isWhitespace(character)) {
                result.append(' ');
                upper = true;
            } else {
                result.append(upper ? Character.toUpperCase(character) : character);
                upper = false;
            }
        }
        return result.toString();
    }

    private long stackFingerprint(ItemStack stack) {
        if (!usable(stack)) return 0L;
        long result = hash(stack.getType().getKey().toString());
        result = mix(result, stack.getAmount());
        result = mix(result, hash(stack.hasItemMeta() ? stack.getItemMeta() : null));
        return result;
    }

    private static long hash(Object value) {
        return value == null ? 0L : Integer.toUnsignedLong(value.hashCode());
    }

    private static long mix(long left, long right) {
        return (left ^ right) * 0x100000001b3L;
    }

    private void warn(String key, Throwable error) {
        if (this.logger != null && this.warned.size() < 100 && this.warned.add(key)) {
            this.logger.warning("Slimefun recipe import (" + key + "): " + error.getMessage());
        }
    }

    private final class ItemResolver {
        private final SlimefunStationLanguages languages = SlimefunStationLanguages.load(
                source instanceof Plugin plugin ? plugin::getResource : null, extensionJar, extensionLanguages, logger);
        private final SlimefunItemTranslations translations = SlimefunItemTranslations.load(extensionJar, extensionLanguages, logger);
        private final Map<ItemStack, RecipeItem> exact = new IdentityHashMap<>();

        RecipeItem item(ItemStack stack) {
            if (!usable(stack)) return RecipeItem.of("minecraft:barrier");
            return this.exact.computeIfAbsent(stack, key -> SlimefunRecipeSource.this.item(key, translations));
        }
    }

    private RecipeItem item(ItemStack stack, SlimefunItemTranslations translations) {
        String slimefunId = slimefunId(stack);
        if (slimefunId != null) {
            var item = RecipeItem.stack("slimefun", "slimefun:" + normalizedId(slimefunId),
                    withSourceModel(stack, slimefunId));
            return translations.apply(slimefunId, item);
        }

        String materialId = stack.getType().getKey().toString();
        ItemMeta meta = stack.hasItemMeta() ? stack.getItemMeta() : null;
        if (meta == null && materialId.startsWith("minecraft:")) {
            return new RecipeItem("minecraft", materialId, stack.clone(), null, null);
        }
        if (dev.che1s.craftenginerecipe.api.VanillaHead.itemId(stack) != null) {
            var head = RecipeItem.stack("minecraft", materialId, stack);
            return translations.guideHead(head, meta);
        }
        String snapshot = snapshotIdentity(stack);
        String id = "slimefun_item:" + encoded(materialId) + "/" + snapshot;
        return translations.apply(id, RecipeItem.stack("slimefun_item", id, stack));
    }

    int modelCount() {
        return this.itemModels.size();
    }

    int modelData(String itemId) {
        return this.itemModels.getOrDefault(normalizedId(itemId), 0);
    }

    private ItemStack withSourceModel(ItemStack stack, String itemId) {
        ItemStack copy = stack.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) return copy;
        if (hasItemModelComponent(meta) || meta.hasCustomModelData()) return copy;
        int modelData = resolveModelData(itemId);
        if (modelData <= 0) return copy;
        meta.setCustomModelData(modelData);
        copy.setItemMeta(meta);
        return copy;
    }

    private boolean hasItemModelComponent(ItemMeta meta) {
        try {
            return Boolean.TRUE.equals(
                    meta.getClass().getMethod("hasItemModel").invoke(meta));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private void refreshItemModels() {
        Path file = this.itemModelsFile;
        if (file == null) return;
        try {
            long modified = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            if (modified == this.itemModelsModified && size == this.itemModelsSize) return;
            this.itemModels = loadItemModels(file);
            this.itemModelsModified = modified;
            this.itemModelsSize = size;
        } catch (IOException | RuntimeException ignored) {
            if (this.itemModelsModified != -1L || this.itemModelsSize != -1L) {
                this.itemModels = Map.of();
                this.itemModelsModified = -1L;
                this.itemModelsSize = -1L;
            }
        }
    }

    private static Map<String, Integer> loadItemModels(Path file) {
        if (file == null || !Files.isRegularFile(file)) return Map.of();
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
            Map<String, Integer> models = new java.util.LinkedHashMap<>();
            for (String id : yaml.getKeys(false)) {
                int modelData = yaml.getInt(id, 0);
                if (yaml.isInt(id)) models.put(normalizedId(id), Math.max(0, modelData));
            }
            return Map.copyOf(models);
        } catch (RuntimeException | LinkageError error) {
            Logger.getLogger(SlimefunRecipeSource.class.getName())
                    .warning("Cannot load Slimefun item-models.yml: " + error.getMessage());
            return Map.of();
        }
    }

    private int resolveModelData(String itemId) {
        Integer configured = this.itemModels.get(normalizedId(itemId));
        if (configured != null) return configured;
        Object service = reflection.call(
                reflection.type(ROOT + "implementation.Slimefun"),
                "getItemTextureService");
        Object resolved = call(service, "getModelData", itemId);
        return resolved instanceof Number number ? Math.max(0, number.intValue()) : 0;
    }

    private long itemModelsFingerprint() {
        long result = this.itemModels.size();
        for (var entry : this.itemModels.entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            result = mix(result, hash(entry.getKey()));
            result = mix(result, entry.getValue());
        }
        return result;
    }

    private void validateExternalResourcePack(Path pluginsFolder) {
        if (pluginsFolder == null) return;
        Path pack = pluginsFolder.resolve(EXTERNAL_RESOURCE_PACK);
        if (!Files.isRegularFile(pack)) {
            this.logger.warning("未找到 Slimefun 外部材质包：" + pack
                    + "；配方会正常导入，但自定义物品将回退原版图标。");
            return;
        }
        Path configFile = pluginsFolder.resolve(CRAFTENGINE_CONFIG);
        boolean merged = false;
        if (Files.isRegularFile(configFile)) {
            try {
                YamlConfiguration config = YamlConfiguration.loadConfiguration(configFile.toFile());
                merged = config.getStringList("resource-pack.merge-external-zip-files").stream()
                        .map(SlimefunRecipeSource::normalizeResourcePath)
                        .anyMatch(EXTERNAL_RESOURCE_PACK::equals);
            } catch (RuntimeException | LinkageError error) {
                this.logger.warning("无法检查 CraftEngine 资源包配置：" + error.getMessage());
            }
        }
        if (merged) {
            this.logger.info("已检测到 Slimefun 外部材质包：" + pack);
        } else {
            this.logger.warning("检测到 Slimefun 外部材质包，但 CraftEngine 尚未合并："
                    + pack + "；请在 " + configFile
                    + " 的 resource-pack.merge-external-zip-files 中加入 "
                    + '"' + EXTERNAL_RESOURCE_PACK + '"');
        }
    }

    private static String normalizeResourcePath(String path) {
        String normalized = path == null ? "" : path.trim().replace('\\', '/');
        while (normalized.startsWith("./")) normalized = normalized.substring(2);
        return normalized;
    }

    private String slimefunId(ItemStack stack) {
        if (this.reflection.supports(stack, "getItemId")) {
            Object id = call(stack, "getItemId");
            if (id != null) return id.toString();
        }
        Class<?> item = this.reflection.type(SLIMEFUN_ITEM);
        Object optional = item == null ? null : call(item, "getOptionalByItem", stack);
        Object resolved = optional instanceof Optional<?> value ? value.orElse(null) : null;
        Object id = call(resolved, "getId");
        return id == null ? null : id.toString();
    }

    private static String snapshotIdentity(ItemStack stack) {
        stack = stack.clone();
        stack.setAmount(1);
        try {
            byte[] data = stack.serializeAsBytes();
            return UUID.nameUUIDFromBytes(data).toString().replace("-", "");
        } catch (RuntimeException | LinkageError unavailable) {
            String value = stack.getType().getKey() + "|" + stack.getAmount() + "|" + stack.getItemMeta();
            return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8))
                    .toString().replace("-", "");
        }
    }

    private static boolean usable(ItemStack stack) {
        return stack != null && stack.getType() != Material.AIR
                && stack.getType() != Material.CAVE_AIR && stack.getType() != Material.VOID_AIR;
    }

    private static ItemStack stack(Object value) {
        return value instanceof ItemStack item ? item : null;
    }

    private static ItemStack[] stacks(Object value) {
        return value instanceof ItemStack[] items ? items : new ItemStack[0];
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }

    /** UTF-8 十六进制转义保证资源 ID 与 Slimefun 大小写 ID 都能安全写入 YAML。 */
    static String encoded(String value) {
        if (value == null || value.isBlank()) return "unknown";
        StringBuilder result = new StringBuilder();
        for (byte unit : value.getBytes(StandardCharsets.UTF_8)) {
            int valueByte = Byte.toUnsignedInt(unit);
            if (valueByte >= 'a' && valueByte <= 'z'
                    || valueByte >= '0' && valueByte <= '9'
                    || valueByte == '-' || valueByte == '.') {
                result.append((char) valueByte);
            } else {
                result.append('_').append(String.format(Locale.ROOT, "%02x", valueByte));
            }
        }
        return result.toString();
    }

    record CompactedIngredients(List<RecipeIngredient> ingredients, long totalAmount) {
    }

    record AggregateIngredient(RecipeItem item, int amount) {
    }

    record StationIcon(Material material) {
    }
}
