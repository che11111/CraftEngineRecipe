package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.VanillaEnchantedBook;
import dev.che1s.craftenginerecipe.api.VanillaPotion;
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
import java.util.function.Function;
import java.util.regex.Pattern;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import org.bukkit.inventory.ItemStack;

/** 不可变索引；不会保留第三方管理器或实时玩家背包对象。 */
public record ExternalRecipeSnapshot(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                                     Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                                     Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                                     SearchIndex search, ItemIdentityIndex identities, Map<Key, Key> itemAliases) {
    // 已导出的精确物品快照使用基础材质或 exact 命名空间，末尾是按内容生成的版本 3 UUID。
    private static final Pattern SNAPSHOT_ID = Pattern.compile(
            "(?:minecraft:[a-z0-9_]+/|exact:)[0-9a-f]{8}-[0-9a-f]{4}-3[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
    public static final ExternalRecipeSnapshot EMPTY = compile(List.of());

    /** 保留构造兼容性；物品图标必须在调用方所属线程中采集。 */
    public ExternalRecipeSnapshot(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                                  Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                                  Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                                  SearchIndex search) {
        this(items, results, usages, stations, workstations, entries, search, ItemIdentityIndex.capture(items), Map.of());
    }

    public ExternalRecipeSnapshot(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                                  Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                                  Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                                  SearchIndex search, ItemIdentityIndex identities) {
        this(items, results, usages, stations, workstations, entries, search, identities, Map.of());
    }

    public Key canonicalItemKey(Key key) { return this.itemAliases.getOrDefault(key, key); }

    public static Key key(RecipeItem item) {
        if (item.provider().equals("craftengine") || item.provider().equals("minecraft")) return Key.of(item.id());
        // 第三方管理器的物品 ID 不能直接当作 CE Key，转为十六进制形式作为
        // 不透明内部键；compile() 会拒绝与此冲突的 CE ID。
        return Key.of("cer_external:" + item.provider() + "/"
                + HexFormat.of().formatHex(item.id().getBytes(StandardCharsets.UTF_8)));
    }

    public static RecipeItem identity(Key key) {
        if (!"cer_external".equals(key.namespace())) return RecipeItem.of(key.toString());
        int slash = key.value().indexOf('/');
        if (slash > 0) {
            try {
                String id = new String(HexFormat.of().parseHex(key.value().substring(slash + 1)), StandardCharsets.UTF_8);
                return RecipeItem.of(key.value().substring(0, slash), id);
            } catch (IllegalArgumentException ignored) {
                // 同一命名空间中的不同物品 ID 可以属于不同的 CraftEngine 资源包。
            }
        }
        return RecipeItem.of(key.toString());
    }

    public static ExternalRecipeSnapshot compile(List<RecipeEntry> entries) {
        Builder builder = new Builder();
        entries.forEach(builder::add);
        return builder.prepare().compile();
    }

    /** 旧目录键用于唯一的工作站。多个扩展使用相同原始 ID 时，按完整地址分别列出。 */
    public String stationKey(String address) {
        if (address == null || !address.startsWith("cer-station:")) return address;
        CerAddress parsed = CerAddress.parse(address, CerAddress.Kind.STATION);
        address = parsed.toString();
        if (stations.containsKey(address)) return address;
        String raw = parsed.id();
        var rows = stations.get(raw);
        return rows != null && rows.getFirst().stationAddress().equals(address) ? raw : address;
    }

    /** 在物品所属线程中采集快照；add() 可分散到多个 tick 执行。 */
    public static final class Builder {
        private final Map<Key, RecipeItem> items = new LinkedHashMap<>();
        private final Map<Key, List<RecipeEntry>> results = new LinkedHashMap<>();
        private final Map<Key, List<RecipeEntry>> usages = new LinkedHashMap<>();
        private final Map<String, List<RecipeEntry>> stations = new LinkedHashMap<>();
        private final java.util.Set<String> recipeAddresses = new java.util.HashSet<>();
        private final Map<Key, String> names = new LinkedHashMap<>();
        private final Map<Key, LinkedHashSet<String>> nameAliases = new LinkedHashMap<>();
        private final List<RecipeEntry> entries = new ArrayList<>();
        private final ItemIdentityIndex.Builder identities = new ItemIdentityIndex.Builder();
        private final Map<String, LinkedHashSet<Key>> itemDataKeys = new LinkedHashMap<>();
        private final Map<Key, CapturedItemData> capturedData = new LinkedHashMap<>();
        private final java.util.Set<Key> attemptedResolution = new java.util.HashSet<>();
        private final java.util.Set<Key> failedSerialization = new java.util.HashSet<>();
        private final Map<String, Map<Key, ItemDataRecord>> itemDataRecords = new LinkedHashMap<>();
        private final Function<RecipeItem, ItemStack> sourceItems;

        public Builder() { this(RecipeItem::icon); }

        public Builder(Function<RecipeItem, ItemStack> sourceItems) {
            this.sourceItems = java.util.Objects.requireNonNull(sourceItems);
        }

        public void add(RecipeEntry entry) {
            var recipe = entry.display();
            if (!recipeAddresses.add(entry.recipeAddress()))
                throw new IllegalArgumentException("duplicate recipe address: " + entry.recipeAddress());
            this.entries.add(entry);
            this.stations.computeIfAbsent(recipe.workstation().id(), ignored -> new ArrayList<>()).add(entry);
            var outputKeys = new LinkedHashSet<Key>();
            for (var result : recipe.results()) {
                Key key = key(result.item());
                catalogItem(key, result.item(), entry.source(), true);
                outputKeys.add(key);
            }
            outputKeys.forEach(key -> this.results.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry));
            var inputKeys = new LinkedHashSet<Key>();
            var station = recipe.workstation().icon();
            Key stationKey = key(station);
            catalogItem(stationKey, station, entry.source(), true);
            inputKeys.add(stationKey);
            for (var ingredient : recipe.ingredients()) {
                for (var item : ingredient.choices()) {
                    Key key = key(item);
                    catalogItem(key, item, entry.source(), ingredient.role() != RecipeIngredient.Role.INFO);
                    if (ingredient.role() != RecipeIngredient.Role.INFO) inputKeys.add(key);
                }
            }
            inputKeys.forEach(key -> this.usages.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry));
        }

        public Prepared prepare() {
            return this.prepare(ignored -> Map.of());
        }

        Prepared prepare(Function<String, Map<String, String>> localizedItemNames) {
            Map<Key, Key> aliasesByKey = new LinkedHashMap<>();
            for (var keys : this.itemDataKeys.values()) {
                if (keys.size() < 2) continue;
                Key canonical = keys.stream().min(java.util.Comparator
                        .comparingInt(this::canonicalRank)
                        .thenComparing(Key::toString)).orElseThrow();
                keys.forEach(key -> { if (!key.equals(canonical)) aliasesByKey.put(key, canonical); });
            }
            Map<Key, RecipeItem> canonicalItems = new LinkedHashMap<>();
            Map<Key, String> canonicalNames = new LinkedHashMap<>();
            Map<Key, LinkedHashSet<String>> canonicalNameAliases = new LinkedHashMap<>();
            Map<Key, LinkedHashSet<String>> canonicalIds = new LinkedHashMap<>();
            this.items.forEach((key, item) -> {
                Key canonical = aliasesByKey.getOrDefault(key, key);
                RecipeItem previous = canonicalItems.get(canonical);
                if (previous == null || key.equals(canonical) || !previous.hasIcon() && item.hasIcon()) {
                    canonicalItems.put(canonical, item);
                }
                canonicalIds.computeIfAbsent(canonical, ignored -> new LinkedHashSet<>())
                        .addAll(List.of(item.id(), CerItemId.format(item)));
                String name = this.names.get(key);
                if (name != null) canonicalNames.putIfAbsent(canonical, name);
                canonicalNameAliases.computeIfAbsent(canonical, ignored -> new LinkedHashSet<>())
                        .addAll(this.nameAliases.getOrDefault(key, new LinkedHashSet<>()));
            });
            Map<Key, String> searchNames = new LinkedHashMap<>();
            Map<Key, String> aliases = new LinkedHashMap<>();
            canonicalItems.forEach((key, item) -> {
                var localized = "minecraft".equals(key.namespace()) && (VanillaPotion.parse(item.id()) != null || VanillaEnchantedBook.parse(item.id()) != null)
                        ? localizedItemNames.apply(item.id()) : Map.<String, String>of();
                String name = canonicalNames.getOrDefault(key, localized.get("en_US"));
                searchNames.put(key, name == null ? item.id() : name.replaceAll("<[^>]*>", ""));
                LinkedHashSet<String> searchable = new LinkedHashSet<>();
                searchable.add(item.id());
                searchable.add(CerItemId.format(item));
                searchable.addAll(canonicalIds.getOrDefault(key, new LinkedHashSet<>()));
                // 保留主名称的匹配等级，同时利用现有别名通道检索所有查看者语言。
                // 此阶段在构建器交给工作线程后执行，拼音计算不会增加 tick 线程负担。
                var allNames = new LinkedHashSet<>(localized.values());
                allNames.addAll(canonicalNameAliases.getOrDefault(key, new LinkedHashSet<>()));
                for (String alias : allNames) {
                    String plain = alias.replaceAll("<[^>]*>", "");
                    if (plain.isBlank()) continue;
                    searchable.add(plain);
                    searchable.add(Pinyin.full(plain));
                    searchable.add(Pinyin.initials(plain));
                    searchable.add(Pinyin.perCharJoined(plain));
                }
                aliases.put(key, String.join("\n", searchable));
            });
            Map<String, List<RecipeEntry>> directory = new LinkedHashMap<>();
            Map<String, RecipeWorkstation> definitions = new LinkedHashMap<>();
            this.stations.forEach((id, rows) -> {
                String firstOwner = rows.getFirst().stationOwner();
                boolean qualified = rows.stream().anyMatch(row -> !row.stationOwner().equals(firstOwner))
                        || RecipeIndex.nativeType(id) != null && !firstOwner.equals("craftengine");
                for (var row : rows) {
                    boolean sharedWorldgen = CerAddress.WORLDGEN_STATION.equals(id)
                            && row.stationOwner().equals("minecraft_worldgen");
                    String key = qualified && !sharedWorldgen ? row.stationAddress() : id;
                    directory.computeIfAbsent(key, unused -> new ArrayList<>()).add(row);
                    definitions.computeIfAbsent(key, unused -> row.display().workstation().withId(key));
                }
            });
            Map<Key, List<RecipeEntry>> canonicalResults = rekey(this.results, aliasesByKey);
            Map<Key, List<RecipeEntry>> canonicalUsages = rekey(this.usages, aliasesByKey);
            Map<Key, List<RecipeEntry>> aliasResults = withAliases(canonicalResults, aliasesByKey);
            Map<Key, List<RecipeEntry>> aliasUsages = withAliases(canonicalUsages, aliasesByKey);
            return new Prepared(immutable(canonicalItems), aliasResults, aliasUsages,
                    lists(directory), immutable(definitions), List.copyOf(this.entries),
                    immutable(searchNames), immutable(aliases), this.identities.build(), Map.copyOf(aliasesByKey),
                    this.itemDataRecords.values().stream().flatMap(records -> records.values().stream())
                            .map(record -> {
                                Key original = key(RecipeItem.of(record.provider(), record.id()));
                                RecipeItem canonical = canonicalItems.get(aliasesByKey.getOrDefault(original, original));
                                return new ItemDataRecord(record.source(), record.provider(), record.id(),
                                        record.fingerprint(), record.data(), CerItemId.format(canonical));
                            }).toList());
        }

        private void catalogItem(Key key, RecipeItem item, String recipeSource, boolean collectData) {
            ItemStack icon = ExternalRecipeSnapshot.catalogItem(
                    this.items, this.names, this.nameAliases, this.identities, key, item);
            if (!collectData || this.failedSerialization.contains(key)) return;
            CapturedItemData captured = this.capturedData.get(key);
            if (captured == null) {
                boolean catalogued = icon != null;
                if (icon == null && item.hasIcon()) icon = item.icon();
                if (icon == null && this.attemptedResolution.add(key)) icon = this.sourceItems.apply(item);
                if (icon == null) return;
                // 归档及身份比对统一数量，来源物品和配方用量由各自的副本保留。
                icon.setAmount(1);
                byte[] data;
                try {
                    data = icon.serializeAsBytes();
                } catch (RuntimeException | LinkageError unavailable) {
                    this.failedSerialization.add(key);
                    return;
                }
                captured = new CapturedItemData(fingerprint(data), Base64.getEncoder().encodeToString(data));
                this.capturedData.put(key, captured);
                this.itemDataKeys.computeIfAbsent(captured.fingerprint(), ignored -> new LinkedHashSet<>()).add(key);
                if (!catalogued) {
                    this.items.put(key, new RecipeItem(canonicalProvider(item), item.id(), icon, null, null));
                    this.identities.capture(key, icon);
                }
            }
            String provider = canonicalProvider(item);
            String source = provider.equals("minecraft") || provider.equals("craftengine") ? provider
                    : recipeSource.startsWith("api:") ? recipeSource.substring(4) : recipeSource;
            this.itemDataRecords.computeIfAbsent(source, ignored -> new LinkedHashMap<>()).putIfAbsent(key,
                    new ItemDataRecord(source, provider, item.id(), captured.fingerprint(), captured.data(), CerItemId.format(item)));
        }

        private int canonicalRank(Key key) {
            if ("minecraft".equals(key.namespace())) return 0;
            if (!"cer_external".equals(key.namespace())) return 1;
            // 物品数据相同时，优先采用来源提供的正式 ID；只有快照可用时仍保留其地址。
            return SNAPSHOT_ID.matcher(items.get(key).id()).matches() ? 3 : 2;
        }

        private record CapturedItemData(String fingerprint, String data) {}
    }

    /** Bukkit 物品复制已全部完成；耗时的文本与拼音索引阶段仅处理纯数据。 */
    public record Prepared(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                           Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                           Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                           Map<Key, String> searchNames, Map<Key, String> aliases, ItemIdentityIndex identities,
                           Map<Key, Key> itemAliases, List<ItemDataRecord> itemDataRecords) {
        public Prepared(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                        Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                        Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                        Map<Key, String> searchNames, Map<Key, String> aliases) {
            this(items, results, usages, stations, workstations, entries, searchNames, aliases,
                    ItemIdentityIndex.capture(items), Map.of(), List.of());
        }

        public Prepared(Map<Key, RecipeItem> items, Map<Key, List<RecipeEntry>> results,
                        Map<Key, List<RecipeEntry>> usages, Map<String, List<RecipeEntry>> stations,
                        Map<String, RecipeWorkstation> workstations, List<RecipeEntry> entries,
                        Map<Key, String> searchNames, Map<Key, String> aliases, ItemIdentityIndex identities) {
            this(items, results, usages, stations, workstations, entries, searchNames, aliases,
                    identities, Map.of(), List.of());
        }

        public ExternalRecipeSnapshot compile() {
            return new ExternalRecipeSnapshot(items, results, usages, stations, workstations,
                    entries, SearchIndex.fromNames(searchNames, aliases), identities, itemAliases);
        }
    }

    public record ItemDataRecord(String source, String provider, String id, String fingerprint, String data,
                                 String canonicalId) {
        public ItemDataRecord(String provider, String id, String fingerprint, String data) {
            this(provider, provider, id, fingerprint, data, CerItemId.format(RecipeItem.of(provider, id)));
        }
    }

    private static String fingerprint(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Map<Key, List<RecipeEntry>> rekey(Map<Key, List<RecipeEntry>> source, Map<Key, Key> aliases) {
        Map<Key, LinkedHashMap<String, RecipeEntry>> merged = new LinkedHashMap<>();
        source.forEach((key, rows) -> {
            var target = merged.computeIfAbsent(aliases.getOrDefault(key, key), ignored -> new LinkedHashMap<>());
            rows.forEach(row -> target.putIfAbsent(row.recipeAddress(), row));
        });
        Map<Key, List<RecipeEntry>> result = new LinkedHashMap<>();
        merged.forEach((key, rows) -> result.put(key, List.copyOf(rows.values())));
        return immutable(result);
    }

    private static Map<Key, List<RecipeEntry>> withAliases(Map<Key, List<RecipeEntry>> canonical,
                                                            Map<Key, Key> aliases) {
        Map<Key, List<RecipeEntry>> result = new LinkedHashMap<>(canonical);
        aliases.forEach((alias, key) -> {
            List<RecipeEntry> rows = canonical.get(key);
            if (rows != null) result.put(alias, rows);
        });
        return immutable(result);
    }

    private static ItemStack catalogItem(Map<Key, RecipeItem> items, Map<Key, String> names,
                                         Map<Key, LinkedHashSet<String>> nameAliases,
                                         ItemIdentityIndex.Builder identities, Key key, RecipeItem item) {
        String name = item.localizedName("en_US");
        if (name != null) names.putIfAbsent(key, name);
        identities.encounter(key);
        RecipeItem previous = items.get(key);
        String provider = canonicalProvider(item);
        if (previous != null && (!previous.provider().equals(provider) || !previous.id().equals(item.id()))) {
            throw new IllegalArgumentException("Item identity collision at " + key + ": " + previous.provider() + "/" + previous.id()
                    + " and " + item.provider() + "/" + item.id());
        }
        ItemStack capturedIcon = null;
        if (previous == null || !previous.hasIcon() && item.hasIcon()) {
            var icon = item.icon();
            capturedIcon = icon;
            // 名称和 lore 覆盖只属于特定配方；分类图标保留来源元数据。
            items.put(key, new RecipeItem(provider, item.id(), icon, null, null));
            identities.capture(key, icon);
            if (icon != null && icon.hasItemMeta()) {
                var meta = icon.getItemMeta();
                if (meta != null) {
                    var serializer = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
                    for (var component : new net.kyori.adventure.text.Component[]{meta.displayName(), meta.itemName()}) {
                        if (component == null) continue;
                        String label = serializer.serialize(component);
                        if (label.isBlank()) continue;
                        names.putIfAbsent(key, label);
                        nameAliases.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(label);
                    }
                }
            }
        }
        if (item.name() != null && !item.name().isBlank()) {
            nameAliases.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(item.name());
        }
        for (String localized : item.localizedNames().values()) {
            if (localized != null && !localized.isBlank()) {
                nameAliases.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(localized);
            }
        }
        return capturedIcon;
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
