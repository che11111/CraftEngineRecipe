package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.util.Pinyin;
import net.momirealms.craftengine.core.util.Key;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** 不可变索引；不会保留第三方管理器或实时玩家背包对象。 */
public record ExternalRecipeSnapshot(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                                     Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                                     Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                                     SearchIndex search, ItemIdentityIndex identities) {
    public static final ExternalRecipeSnapshot EMPTY = compile(List.of());

    /** 保留构造兼容性；物品图标必须在调用方所属线程中采集。 */
    public ExternalRecipeSnapshot(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                                  Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                                  Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                                  SearchIndex search) {
        this(items, results, usages, stations, workstations, entries, search, ItemIdentityIndex.capture(items));
    }

    public static Key key(RecipeItem item) {
        if (item.provider().equals("craftengine") || item.provider().equals("minecraft")) return Key.of(item.id());
        // 第三方管理器的物品 ID 不能直接当作 CE Key，转为十六进制形式作为
        // 不透明内部键；compile() 会拒绝与此冲突的 CE ID。
        return Key.of("cer_external:" + item.provider() + "/"
                + HexFormat.of().formatHex(item.id().getBytes(StandardCharsets.UTF_8)));
    }

    public static ExternalRecipeSnapshot compile(List<RecipeEntry> entries) {
        Builder builder = new Builder();
        entries.forEach(builder::add);
        return builder.prepare().compile();
    }

    /** 在物品所属线程中采集快照；add() 可分散到多个 tick 执行。 */
    public static final class Builder {
        private final Map<Key, RecipeItem> items = new LinkedHashMap<>();
        private final Map<Key, List<RecipeEntry>> results = new LinkedHashMap<>();
        private final Map<Key, List<RecipeEntry>> usages = new LinkedHashMap<>();
        private final Map<String, List<RecipeEntry>> stations = new LinkedHashMap<>();
        private final Map<String, RecipeWorkstation> workstations = new LinkedHashMap<>();
        private final Map<Key, String> names = new LinkedHashMap<>();
        private final Map<Key, LinkedHashSet<String>> nameAliases = new LinkedHashMap<>();
        private final List<RecipeEntry> entries = new ArrayList<>();
        private final ItemIdentityIndex.Builder identities = new ItemIdentityIndex.Builder();

        public void add(RecipeEntry entry) {
            var recipe = entry.display();
            this.entries.add(entry);
            this.workstations.putIfAbsent(recipe.workstation().id(), recipe.workstation());
            this.stations.computeIfAbsent(recipe.workstation().id(), ignored -> new ArrayList<>()).add(entry);
            var outputKeys = new LinkedHashSet<Key>();
            for (var result : recipe.results()) {
                Key key = key(result.item());
                catalogItem(this.items, this.names, this.nameAliases, this.identities, key, result.item());
                outputKeys.add(key);
            }
            outputKeys.forEach(key -> this.results.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry));
            var inputKeys = new LinkedHashSet<Key>();
            for (var ingredient : recipe.ingredients()) {
                if (ingredient.role() == RecipeIngredient.Role.INFO) continue;
                for (var item : ingredient.choices()) {
                    Key key = key(item);
                    catalogItem(this.items, this.names, this.nameAliases, this.identities, key, item);
                    inputKeys.add(key);
                }
            }
            inputKeys.forEach(key -> this.usages.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry));
        }

        public Prepared prepare() {
            Map<Key, String> searchNames = new LinkedHashMap<>();
            Map<Key, String> aliases = new LinkedHashMap<>();
            this.items.forEach((key, item) -> {
                String name = this.names.get(key);
                searchNames.put(key, name == null ? item.id() : name.replaceAll("<[^>]*>", ""));
                LinkedHashSet<String> searchable = new LinkedHashSet<>();
                searchable.add(item.id());
                // 保留主名称的匹配等级，同时利用现有别名通道检索所有查看者语言。
                // 此阶段在构建器交给工作线程后执行，拼音计算不会增加 tick 线程负担。
                for (String alias : this.nameAliases.getOrDefault(key, new LinkedHashSet<>())) {
                    String plain = alias.replaceAll("<[^>]*>", "");
                    if (plain.isBlank()) continue;
                    searchable.add(plain);
                    searchable.add(Pinyin.full(plain));
                    searchable.add(Pinyin.initials(plain));
                    searchable.add(Pinyin.perCharJoined(plain));
                }
                aliases.put(key, String.join("\n", searchable));
            });
            return new Prepared(immutable(this.items), lists(this.results), lists(this.usages),
                    lists(this.stations), immutable(this.workstations), List.copyOf(this.entries),
                    immutable(searchNames), immutable(aliases), this.identities.build());
        }
    }

    /** Bukkit 物品复制已全部完成；耗时的文本与拼音索引阶段仅处理纯数据。 */
    public record Prepared(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                           Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                           Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                           Map<Key, String> searchNames, Map<Key, String> aliases, ItemIdentityIndex identities) {
        public Prepared(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                        Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                        Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                        Map<Key, String> searchNames, Map<Key, String> aliases) {
            this(items, results, usages, stations, workstations, entries, searchNames, aliases, ItemIdentityIndex.capture(items));
        }

        public ExternalRecipeSnapshot compile() {
            return new ExternalRecipeSnapshot(items, results, usages, stations, workstations,
                    entries, SearchIndex.fromNames(searchNames, aliases), identities);
        }
    }

    private static void catalogItem(Map<Key, RecipeItem> items, Map<Key, String> names,
                                    Map<Key, LinkedHashSet<String>> nameAliases,
                                    ItemIdentityIndex.Builder identities, Key key, RecipeItem item) {
        identities.encounter(key);
        RecipeItem previous = items.get(key);
        String provider = canonicalProvider(item);
        if (previous != null && (!previous.provider().equals(provider) || !previous.id().equals(item.id()))) {
            throw new IllegalArgumentException("Item identity collision at " + key + ": " + previous.provider() + "/" + previous.id()
                    + " and " + item.provider() + "/" + item.id());
        }
        if (previous == null || !previous.hasIcon() && item.hasIcon()) {
            var icon = item.icon();
            // 名称和 lore 覆盖只属于特定配方；分类图标保留来源元数据。
            items.put(key, new RecipeItem(provider, item.id(), icon, null, null));
            identities.capture(key, icon);
        }
        String name = item.localizedName("en_US");
        if (name != null) names.putIfAbsent(key, name);
        if (item.name() != null && !item.name().isBlank()) {
            nameAliases.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(item.name());
        }
        for (String localized : item.localizedNames().values()) {
            if (localized != null && !localized.isBlank()) {
                nameAliases.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(localized);
            }
        }
    }

    private static String canonicalProvider(RecipeItem item) {
        // CE 也会暴露原版材料与产物 ID；两种公开写法指向同一个物品。
        if (item.id().startsWith("minecraft:")
                && (item.provider().equals("minecraft") || item.provider().equals("craftengine"))) return "minecraft";
        return item.provider();
    }

    private static <K, V> Map<K, V> immutable(Map<K, V> map) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    private static <K> Map<K, List<RecipeEntry>> lists(Map<K, List<RecipeEntry>> map) {
        Map<K, List<RecipeEntry>> copy = new LinkedHashMap<>();
        map.forEach((key, value) -> copy.put(key, List.copyOf(value)));
        return immutable(copy);
    }
}
