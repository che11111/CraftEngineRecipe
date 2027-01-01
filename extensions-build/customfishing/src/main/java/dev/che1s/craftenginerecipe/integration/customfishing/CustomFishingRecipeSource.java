package dev.che1s.craftenginerecipe.integration.customfishing;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** 读取 CustomFishing 已注册的掉落物及其嵌套条件池，为每种具体掉落物创建只读的钓鱼展示条目。 */
public final class CustomFishingRecipeSource implements RecipeSource {
    public static final String SOURCE_ID = "customfishing";
    public static final String PLUGIN_NAME = "CustomFishing";
    public static final String PLUGIN_MAIN_CLASS =
            "net.momirealms.customfishing.bukkit.BukkitBootstrap";

    private static final Pattern WEIGHT = Pattern.compile("[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)");
    private static final String GROUP_FOR_EACH = "group_for_each:";
    private static final String GROUP_FOR_ALL = "group_for_all:";

    private final Path dataFolder;
    private final Path languageFolder;
    private final BooleanSupplier enabled;
    private final CustomFishingDataSource data;
    private final SourceText text;
    private final Logger logger;
    private final Set<String> warned = new LinkedHashSet<>();
    private long checkedFingerprint = Long.MIN_VALUE;
    private long revision;
    private final Map<String, String> itemAliases = new LinkedHashMap<>();

    @Override
    public Map<String, String> itemAliases() {
        return Map.copyOf(this.itemAliases);
    }

    public CustomFishingRecipeSource(SourceContext context, Plugin source) {
        this(source.getDataFolder().toPath(), context.extensionDataFolder().resolve("lang"),
                () -> source.isEnabled() && context.sourceEnabled(SOURCE_ID),
                new ReflectedCustomFishingDataSource(source, context.logger()),
                context.text(SOURCE_ID), context.logger());
    }

    CustomFishingRecipeSource(Path dataFolder, BooleanSupplier enabled,
                              CustomFishingDataSource data, SourceText text, Logger logger) {
        this(dataFolder, null, enabled, data, text, logger);
    }

    CustomFishingRecipeSource(Path dataFolder, Path languageFolder, BooleanSupplier enabled,
                              CustomFishingDataSource data, SourceText text, Logger logger) {
        this.languageFolder = languageFolder;
        this.dataFolder = dataFolder.toAbsolutePath().normalize();
        this.enabled = enabled == null ? () -> true : enabled;
        this.data = data;
        this.text = text == null ? SourceText.fallbacks() : text;
        this.logger = logger == null
                ? Logger.getLogger(CustomFishingRecipeSource.class.getName()) : logger;
    }

    @Override
    public String id() {
        return SOURCE_ID;
    }

    @Override
    public boolean ready() {
        return this.enabled.getAsBoolean() && this.data != null && this.data.ready();
    }

    @Override
    public synchronized long revision() {
        long next = fingerprint();
        if (next != this.checkedFingerprint) {
            this.checkedFingerprint = next;
            this.revision++;
        }
        return this.revision;
    }

    @Override
    public List<DisplayRecipe> capture() {
        if (!ready()) throw new IllegalStateException("CustomFishing loot registry is unavailable");
        List<CustomFishingDataSource.LootView> loots = this.data.loots().stream()
                .filter(loot -> !isDynamicVanilla(loot.id()))
                .sorted(Comparator.comparing(CustomFishingDataSource.LootView::id))
                .toList();
        this.itemAliases.clear();
        if (loots.isEmpty()) return List.of();

        Map<String, CustomFishingDataSource.LootView> byId = new LinkedHashMap<>();
        for (CustomFishingDataSource.LootView loot : loots) byId.put(key(loot.id()), loot);

        List<Pool> pools = conditionsPools(loots, byId);
        List<DisplayRecipe> recipes = new ArrayList<>();
        RecipeWorkstation workstation = workstation("fishing");
        var lootNames = loadLootNames();
        for (Pool pool : pools) {
            for (Candidate candidate : pool.candidates()) {
                CustomFishingDataSource.LootView loot = byId.get(key(candidate.lootId()));
                if (loot != null) recipes.add(recipe(candidate, loot, workstation, lootNames.getOrDefault(key(loot.id()), Map.of())));
            }
        }
        recipes.sort(Comparator.comparing(DisplayRecipe::id));
        return List.copyOf(recipes);
    }

    private DisplayRecipe recipe(Candidate candidate,
                                 CustomFishingDataSource.LootView loot,
                                 RecipeWorkstation workstation, Map<String, String> names) {
        RecipeItem item = lootItem(loot);
        if (!names.isEmpty() && !item.provider().equals("minecraft")) {
            var itemNames = new LinkedHashMap<>(names);
            itemNames.putIfAbsent("*", displayName(loot));
            item = new RecipeItem(item.provider(), item.id(), item.icon(), item.name(), item.lore(),
                    itemNames, item.localizedLore());
        }
        RecipeLayout layout = new RecipeLayout(6, workstation.name(), FishingChest.ROD_SLOT, -1, -1, -1, -1);
        RecipeResult result = new RecipeResult(
                item, 1, FishingChest.DROP_SLOTS.getFirst(), resultNote(candidate.weights()));

        List<String> description = new ArrayList<>();
        description.add(this.text.deferred("lore.pool",
                "<#98C69A>鱼获池：</#98C69A><white>{pool}</white>",
                "pool", this.text.deferred("pool." + token(candidate.sourcePool()),
                        humanize(candidate.sourcePool()))));
        if (!candidate.branchPath().isBlank()) {
            description.add(this.text.deferred("lore.branch",
                    "<#B8C0CC>条件分支：</#B8C0CC><white>{branch}</white>",
                    "branch", humanize(candidate.branchPath())));
        }
        description.add(this.text.deferred("lore.type",
                "<#B8C0CC>鱼获类型：</#B8C0CC><white>{type}</white>",
                "type", this.text.deferred("loot_type." + token(loot.type()),
                        humanize(loot.type().toLowerCase(Locale.ROOT)))));
        if (!loot.groups().isEmpty()) {
            description.add(this.text.deferred("lore.groups",
                    "<#B8C0CC>鱼获分组：</#B8C0CC><white>{groups}</white>",
                    "groups", groupNames(loot.groups())));
        }
        if (!candidate.weights().isEmpty()) {
            description.add(this.text.deferred("lore.weight",
                    "<#B8C0CC>条件池权重：</#B8C0CC><white>{weight}</white>",
                    "weight", String.join(" / ", candidate.weights())));
        }
        if (loot.instantGame()) {
            description.add(this.text.deferred("lore.instant_game",
                    "<#D8B278>该鱼获会触发即时小游戏</#D8B278>"));
        }
        if (loot.disableGame()) {
            description.add(this.text.deferred("lore.no_game",
                    "<#8793A5>该鱼获不会触发钓鱼小游戏</#8793A5>"));
        }
        description.add(conditions(candidate.conditions()));
        description.add(this.text.deferred("lore.dynamic_note",
                "<#8793A5>展示内容来自 CustomFishing 当前运行库与 loot-conditions.yml；实际结果仍由钓点、时段、鱼竿、鱼饵和分组权重动态决定。</#8793A5>"));

        String recipeId = recipeId(candidate.sourcePool(), candidate.branchPath(), loot.id());
        return new DisplayRecipe(recipeId, workstation, layout,
                List.of(FishingChest.location(candidate.conditions())), List.of(result),
                description, null, player -> this.enabled.getAsBoolean());
    }

    private List<Pool> conditionsPools(List<CustomFishingDataSource.LootView> loots,
                                       Map<String, CustomFishingDataSource.LootView> byId) {
        Path file = this.dataFolder.resolve("loot-conditions.yml");
        List<Pool> pools = new ArrayList<>();
        Set<String> referenced = new LinkedHashSet<>();
        if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            try {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
                Map<String, Object> roots = yaml.getValues(false);
                for (Map.Entry<String, Object> root : roots.entrySet()) {
                    Map<String, Object> node = map(root.getValue());
                    if (node.isEmpty()) continue;
                    LinkedHashMap<String, CandidateBuilder> candidates = new LinkedHashMap<>();
                    collect(root.getKey(), "", new LinkedHashMap<>(), node, byId, candidates);
                    List<Candidate> built = candidates.values().stream()
                            .map(CandidateBuilder::build)
                            .sorted(Comparator.comparing(Candidate::branchPath)
                                    .thenComparing(Candidate::lootId))
                            .toList();
                    if (built.isEmpty()) continue;
                    built.forEach(candidate -> referenced.add(key(candidate.lootId())));
                    pools.add(new Pool(root.getKey(), built));
                }
            } catch (RuntimeException error) {
                warn("conditions", error);
            }
        }

        List<CustomFishingDataSource.LootView> unlisted = loots.stream()
                .filter(loot -> !referenced.contains(key(loot.id())))
                .toList();
        if (!pools.isEmpty() && !unlisted.isEmpty()) {
            List<Candidate> candidates = unlisted.stream()
                    .map(loot -> new CandidateBuilder(
                            "other_loots", loot.id(), "", Map.of()).build())
                    .toList();
            pools.add(new Pool("other_loots", candidates));
        }
        if (pools.isEmpty()) {
            List<Candidate> candidates = loots.stream()
                    .map(loot -> new CandidateBuilder(
                            "fishing", loot.id(), "", Map.of()).build())
                    .toList();
            pools.add(new Pool("fishing", candidates));
        }
        return List.copyOf(pools);
    }

    private void collect(String rootKey, String branchPath, Map<String, Object> inherited,
                         Map<String, Object> node,
                         Map<String, CustomFishingDataSource.LootView> loots,
                         LinkedHashMap<String, CandidateBuilder> candidates) {
        Map<String, Object> effective = new LinkedHashMap<>(inherited);
        effective.putAll(map(node.get("conditions")));

        for (String entry : strings(node.get("list"))) {
            WeightedReference reference = reference(entry);
            if (reference == null) continue;
            for (String lootId : resolve(reference.id(), loots)) {
                String candidateKey = branchPath + "\u0000" + key(lootId);
                CandidateBuilder candidate = candidates.computeIfAbsent(candidateKey,
                        ignored -> new CandidateBuilder(
                                rootKey, lootId, branchPath, effective));
                if (reference.weight() != null) candidate.weights.add(reference.weight());
            }
        }

        Map<String, Object> subGroups = map(node.get("sub-groups"));
        for (Map.Entry<String, Object> child : subGroups.entrySet()) {
            Map<String, Object> childNode = map(child.getValue());
            if (childNode.isEmpty()) continue;
            String childPath = branchPath.isBlank()
                    ? child.getKey() : branchPath + "/" + child.getKey();
            collect(rootKey, childPath, effective, childNode, loots, candidates);
        }
    }

    private List<String> resolve(String reference,
                                 Map<String, CustomFishingDataSource.LootView> loots) {
        boolean requiresAll = reference.startsWith(GROUP_FOR_EACH)
                || reference.startsWith(GROUP_FOR_ALL);
        if (!requiresAll) {
            String exact = lookupKey(loots, reference);
            return exact == null ? List.of() : List.of(exact);
        }
        String prefix = reference.startsWith(GROUP_FOR_EACH) ? GROUP_FOR_EACH : GROUP_FOR_ALL;
        List<String> required = List.of(reference.substring(prefix.length()).split("&"));
        List<String> matched = new ArrayList<>();
        for (CustomFishingDataSource.LootView loot : loots.values()) {
            Set<String> groups = loot.groups().stream().map(CustomFishingRecipeSource::key)
                    .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
            if (required.stream().map(CustomFishingRecipeSource::key).allMatch(groups::contains)) {
                matched.add(loot.id());
            }
        }
        return matched;
    }

    private WeightedReference reference(String entry) {
        String value = entry == null ? "" : entry.trim();
        if (value.isEmpty()) return null;
        int separator = value.lastIndexOf(':');
        if (separator > 0) {
            String suffix = value.substring(separator + 1).trim();
            if (WEIGHT.matcher(suffix).matches()) {
                return new WeightedReference(value.substring(0, separator).trim(), suffix);
            }
        }
        return new WeightedReference(value, null);
    }

    private RecipeWorkstation workstation(String rootKey) {
        String normalizedRoot = token(rootKey);
        String fallback = switch (normalizedRoot) {
            case "fishing" -> "CustomFishing·Catch";
            case "water_loots" -> "Water Fishing Loot";
            case "lava_loots" -> "Lava Fishing Loot";
            case "skeletons" -> "Skeleton Fishing Loot";
            case "other_loots" -> "Other Fishing Loot";
            default -> "Fishing Loot";
        };
        String name = this.text.deferred("station." + normalizedRoot, fallback);
        ItemStack icon = switch (normalizedRoot) {
            case "fishing", "water_loots" -> this.data.itemIcon("beginner_rod");
            case "lava_loots" -> this.data.itemIcon("bone_rod");
            default -> null;
        };
        String fallbackId = switch (normalizedRoot) {
            case "lava_loots" -> "minecraft:lava_bucket";
            case "skeletons" -> "minecraft:skeleton_skull";
            default -> "minecraft:fishing_rod";
        };
        RecipeItem item;
        if (icon == null) {
            item = RecipeItem.of("minecraft", fallbackId);
        } else {
            String craftEngineId = this.data.craftEngineItemId(icon);
            item = craftEngineId == null
                    ? new RecipeItem("customfishing",
                    "customfishing:station/" + normalizedRoot, icon, null, null)
                    : new RecipeItem("craftengine", craftEngineId, icon, null, null);
        }
        return new RecipeWorkstation("customfishing:" + normalizedRoot, item, name);
    }

    private RecipeItem lootItem(CustomFishingDataSource.LootView loot) {
        ItemStack icon = this.data.lootIcon(loot);
        if ("ITEM".equalsIgnoreCase(loot.type()) && icon != null) {
            String craftEngineId = this.data.craftEngineItemId(icon);
            RecipeItem identified = craftEngineId == null ? null : RecipeItem.stack("craftengine", craftEngineId, icon);
            if (identified == null && !icon.hasItemMeta()) {
                identified = RecipeItem.of("minecraft", icon.getType().getKey().toString());
            }
            if (identified != null) {
                RecipeItem previous = RecipeItem.of(SOURCE_ID, itemId(loot.id()));
                this.itemAliases.put(CerItemId.format(previous), CerItemId.format(identified));
                return identified;
            }
        }
        return new RecipeItem("customfishing", itemId(loot.id()), icon,
                icon == null ? displayName(loot) : null, null);
    }

    private String resultNote(List<String> weights) {
        if (weights.isEmpty()) return null;
        return this.text.deferred("note.weight", "权重 {weight}",
                "weight", String.join(" / ", weights));
    }

    private String conditions(Map<String, Object> conditions) {
        if (conditions.isEmpty()) {
            return this.text.deferred("lore.no_conditions",
                    "<#98C69A>获得条件：</#98C69A><white>当前鱼获池未声明额外条件</white>");
        }
        List<String> rendered = new ArrayList<>();
        for (Map.Entry<String, Object> entry : conditions.entrySet()) {
            rendered.add(this.text.deferred("condition.entry", "{key}: {value}",
                    "key", conditionName(entry.getKey()),
                    "value", conditionValue(entry.getKey(), entry.getValue())));
        }
        return this.text.deferred("lore.conditions",
                "<#98C69A>获得条件：</#98C69A><white>{conditions}</white>",
                "conditions", String.join(this.text.deferred("separator", "；"), rendered));
    }

    private String conditionName(String key) {
        String raw = key == null ? "" : key.trim();
        boolean negated = raw.startsWith("!");
        String base = negated ? raw.substring(1) : raw;
        String label = this.text.deferred("condition.key." + token(base), humanize(base));
        return negated
                ? this.text.deferred("condition.not", "不是 {condition}",
                "condition", label)
                : label;
    }

    private String conditionValue(String key, Object value) {
        String base = key == null ? "" : key.replaceFirst("^!", "");
        if (value instanceof Collection<?> collection) {
            List<String> values = collection.stream()
                    .map(item -> conditionValue(base, item))
                    .toList();
            return String.join(this.text.deferred("separator.value", " / "), values);
        }
        if (value instanceof Map<?, ?> map) {
            List<String> values = new ArrayList<>();
            map.forEach((childKey, childValue) -> values.add(childKey + "=" + childValue));
            return String.join(" / ", values);
        }
        String raw = value == null ? "" : String.valueOf(value);
        String token = token(raw);
        String keySuffix = token(base);
        return this.text.deferred("condition.value." + keySuffix + "." + token,
                this.text.deferred("condition.value." + token, raw));
    }

    private String groupNames(List<String> groups) {
        return groups.stream()
                .map(group -> this.text.deferred("group." + token(group), humanize(group)))
                .collect(java.util.stream.Collectors.joining(
                        this.text.deferred("separator.group", "、")));
    }

    private String displayName(CustomFishingDataSource.LootView loot) {
        return loot.nick().isBlank() ? humanize(loot.id()) : loot.nick();
    }

    private Map<String, Map<String, String>> loadLootNames() {
        var result = new LinkedHashMap<String, Map<String, String>>();
        if (this.languageFolder == null || !Files.isDirectory(this.languageFolder)) return result;
        try (var files = Files.list(this.languageFolder)) {
            for (Path file : files.sorted().toList()) {
                String filename = file.getFileName().toString();
                if (!filename.matches("[a-zA-Z]{2,3}[_-][a-zA-Z]{2,4}\\.yml")
                        || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                var yaml = new YamlConfiguration();
                // 鱼获标识允许点号，整个标识作为名称映射的单个键。
                yaml.options().pathSeparator('\0');
                yaml.load(file.toFile());
                var names = yaml.getConfigurationSection("loot-names");
                if (names == null) continue;
                String locale = filename.substring(0, filename.length() - 4);
                names.getValues(false).forEach((id, value) -> {
                    if (value instanceof String name && !name.isBlank()) {
                        result.computeIfAbsent(key(id), ignored -> new LinkedHashMap<>()).put(locale, name);
                    }
                });
            }
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException failure) {
            throw new IllegalStateException("Could not read CustomFishing loot names", failure);
        }
        return result;
    }

    private long fingerprint() {
        long hash = this.data == null ? 0L : this.data.runtimeFingerprint();
        hash = pathFingerprint(this.dataFolder.resolve("loot-conditions.yml"), hash);
        hash = pathFingerprint(this.dataFolder.resolve("contents/item"), hash);
        return this.languageFolder == null ? hash : pathFingerprint(this.languageFolder, hash);
    }

    private long pathFingerprint(Path path, long seed) {
        long hash = seed;
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return hash * 31;
        try (var paths = Files.walk(path)) {
            for (Path value : paths.filter(item -> Files.isRegularFile(item, LinkOption.NOFOLLOW_LINKS))
                    .sorted().toList()) {
                hash = hash * 31 + this.dataFolder.relativize(value).toString().hashCode();
                hash = hash * 31 + Files.getLastModifiedTime(value, LinkOption.NOFOLLOW_LINKS).toMillis();
                hash = hash * 31 + Files.size(value);
            }
        } catch (IOException error) {
            return hash * 31;
        }
        return hash;
    }

    private void warn(String key, Throwable error) {
        if (this.warned.size() >= 20 || !this.warned.add(key)) return;
        this.logger.warning("CustomFishing recipe import (" + key + "): "
                + (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage()));
    }

    static String recipeId(String root, String branch, String lootId) {
        StringBuilder result = new StringBuilder("customfishing:")
                .append(token(root));
        if (branch != null && !branch.isBlank()) {
            for (String part : branch.split("/")) result.append('/').append(token(part));
        }
        return result.append('/').append(token(lootId)).toString();
    }

    static String itemId(String lootId) {
        String normalized = key(lootId).replaceAll("[^a-z0-9/._:-]+", "_");
        return normalized.contains(":") ? normalized : "customfishing:" + normalized;
    }

    private static String token(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9/._-]+", "_")
                .replaceAll("^_+|_+$", "");
        return normalized.isBlank() ? "unknown" : normalized;
    }

    private static String key(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String lookupKey(Map<String, ?> values, String wanted) {
        String normalized = key(wanted);
        for (String candidate : values.keySet()) {
            if (key(candidate).equals(normalized)) return candidate;
        }
        return null;
    }

    private static boolean isDynamicVanilla(String id) {
        return "vanilla".equalsIgnoreCase(id == null ? "" : id.trim());
    }

    private static String humanize(String value) {
        String clean = value == null ? "" : value.replace('_', ' ')
                .replace('-', ' ').replace('/', ' ').trim();
        if (clean.isBlank()) return "CustomFishing";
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

    private static Map<String, Object> map(Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (value instanceof ConfigurationSection section) {
            result.putAll(section.getValues(false));
            return result;
        }
        if (!(value instanceof Map<?, ?> raw)) return result;
        raw.forEach((key, child) -> result.put(String.valueOf(key), child));
        return result;
    }

    private static List<String> strings(Object value) {
        if (value == null) return List.of();
        if (value instanceof Collection<?> collection) {
            return collection.stream().filter(item -> item != null)
                    .map(String::valueOf).filter(item -> !item.isBlank()).toList();
        }
        String single = String.valueOf(value);
        return single.isBlank() ? List.of() : List.of(single);
    }

    private record WeightedReference(String id, String weight) {
    }

    private record Pool(String rootKey, List<Candidate> candidates) {
    }

    private record Candidate(String sourcePool, String lootId, String branchPath,
                             Map<String, Object> conditions, List<String> weights) {
    }

    private static final class CandidateBuilder {
        private final String sourcePool;
        private final String lootId;
        private final String branchPath;
        private final Map<String, Object> conditions;
        private final Set<String> weights = new LinkedHashSet<>();

        private CandidateBuilder(String sourcePool, String lootId, String branchPath,
                                 Map<String, Object> conditions) {
            this.sourcePool = sourcePool == null || sourcePool.isBlank()
                    ? "fishing" : sourcePool;
            this.lootId = lootId;
            this.branchPath = branchPath == null ? "" : branchPath;
            this.conditions = conditions == null ? Map.of() : Map.copyOf(conditions);
        }

        private Candidate build() {
            return new Candidate(this.sourcePool, this.lootId, this.branchPath, this.conditions,
                    List.copyOf(this.weights));
        }
    }
}
