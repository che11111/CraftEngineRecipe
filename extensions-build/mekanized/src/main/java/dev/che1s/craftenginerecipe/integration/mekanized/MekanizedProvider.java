package dev.che1s.craftenginerecipe.integration.mekanized;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Reads Mekanized's active MachineEngine definitions into CER display entries. */
public final class MekanizedProvider implements RecipeSourceProvider {
    static final String ID = "mekanized";
    private static final String MEKANIZED_PLUGIN = "Mekanized";
    private static final String MACHINE_ENGINE_PLUGIN = "MachineEngine";
    private static final NamespacedKey DISPLAY_RESOURCE_ID = new NamespacedKey("cer_mekanized", "display_resource_id");
    private static final Map<String, Station> STATIONS = stations();

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Mekanized"; }
    @Override public String requiredPluginName() { return MEKANIZED_PLUGIN; }
    @Override public String requiredPluginMainClass() { return "fr.robie.mekanized.MekanizedPlugin"; }
    @Override public String defaultMode() { return "enabled"; }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return MekanizedRecipePage.presentation(recipe);
    }

    @Override
    public RecipeSource create(SourceContext context) {
        SourceText text = context.text(ID);
        return new RecipeSource() {
            @Override public String id() { return ID; }

            @Override
            public boolean ready() {
                Plugin mekanized = Bukkit.getPluginManager().getPlugin(MEKANIZED_PLUGIN);
                Plugin machineEngine = Bukkit.getPluginManager().getPlugin(MACHINE_ENGINE_PLUGIN);
                return mekanized != null && mekanized.isEnabled()
                        && machineEngine != null && machineEngine.isEnabled() && context.craftEngineDataReady()
                        && revision() > 0;
            }

            @Override
            public long revision() {
                try {
                    return MachineEngineAccess.connect().generation();
                } catch (ReflectiveOperationException | RuntimeException error) {
                    return 0L;
                }
            }

            @Override
            public List<DisplayRecipe> capture() {
                Plugin mekanized = Bukkit.getPluginManager().getPlugin(MEKANIZED_PLUGIN);
                Plugin machineEngine = Bukkit.getPluginManager().getPlugin(MACHINE_ENGINE_PLUGIN);
                if (mekanized == null || machineEngine == null || !mekanized.isEnabled() || !machineEngine.isEnabled()) {
                    return List.of();
                }
                try {
                    MachineEngineAccess.Snapshot snapshot = MachineEngineAccess.connect().snapshot();
                    Path definitions = machineEngine.getDataFolder().toPath()
                            .resolve("definitions").resolve(ID);
                    Map<String, RecipeDocument> byId = new LinkedHashMap<>();
                    for (RecipeDocument row : readDefinitions(definitions, snapshot.recipeTypes())) byId.put(row.id(), row);
                    for (RecipeDocument row : MekanizedSmelting.read(snapshot.recipeTypes())) byId.putIfAbsent(row.id(), row);
                    List<RecipeDocument> documents = List.copyOf(byId.values());
                    Set<String> itemCandidates = collectItemCandidates(documents);
                    itemCandidates.addAll(MachineEngineAccess.itemCandidates(snapshot));
                    CraftEngine.instance().itemManager().loadedItems().keySet().forEach(key -> itemCandidates.add(key.toString()));
                    TagLookup tags = new TagLookup(snapshot, itemCandidates);
                    return convert(documents, text, tags);
                } catch (IOException | ReflectiveOperationException | RuntimeException error) {
                    throw new IllegalStateException("Cannot read active Mekanized recipes from MachineEngine", error);
                }
            }
        };
    }

    static List<DisplayRecipe> convert(List<RecipeDocument> documents, SourceText text, ItemTagSource tags) {
        List<DisplayRecipe> recipes = new ArrayList<>();
        for (RecipeDocument document : documents) {
            try {
                Station station = STATIONS.get(document.type());
                if (station == null) continue;
                LocalizedStation localizedStation = localized(station, text);
                var workstation = new RecipeWorkstation("mekanized:" + station.id(),
                        RecipeItem.of(station.icon()), localizedStation.english(), localizedStation.translations());
                var layout = new RecipeLayout(6, localizedStation.english(), 4, -1, -1, -1, -1,
                        List.of(), false, null, localizedStation.translations());
                List<RecipeIngredient> ingredients = ingredients(document.inputs(), tags);
                List<RecipeResult> results = results(document.outputs(), document.chanceOutputs(), text);
                recipes.add(new DisplayRecipe(document.id(), workstation, layout, ingredients, results,
                        notes(document, text), null, null));
            } catch (RuntimeException error) {
                Bukkit.getLogger().log(java.util.logging.Level.WARNING, "[CER Mekanized] Cannot display recipe " + document.id(), error);
            }
        }
        recipes.sort(Comparator.comparing(DisplayRecipe::id));
        return List.copyOf(recipes);
    }

    private static List<RecipeDocument> readDefinitions(Path root, Map<String, String> activeRecipes)
            throws IOException {
        if (!Files.isDirectory(root)) throw new IOException("Missing machine definitions directory: " + root);
        List<Path> files;
        try (var paths = Files.walk(root)) {
            files = paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".yml"))
                    .sorted().toList();
        }
        List<RecipeDocument> documents = new ArrayList<>();
        for (Path file : files) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
            ConfigurationSection recipes = yaml.getConfigurationSection("recipes");
            if (recipes == null) continue;
            for (String configuredId : recipes.getKeys(false)) {
                String recipeId = normalizeKey(configuredId);
                String activeType = activeRecipes.get(recipeId);
                ConfigurationSection recipe = recipes.getConfigurationSection(configuredId);
                if (activeType == null || recipe == null || !activeType.startsWith("mekanized:")) continue;
                String configuredType = normalizeKey(recipe.getString("type", ""));
                if (!configuredType.equals(activeType)) continue;
                documents.add(new RecipeDocument(recipeId, activeType,
                        maps(recipe.getList("inputs")), maps(recipe.getList("outputs")),
                        maps(recipe.getList("chance-outputs")), maps(recipe.getList("cost-per-tick")),
                        recipe.getLong("duration", 0L)));
            }
        }
        documents.sort(Comparator.comparing(RecipeDocument::id));
        return List.copyOf(documents);
    }

    private static List<Map<String, Object>> maps(List<?> values) {
        if (values == null) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object value : values) {
            Map<String, Object> map = map(value);
            if (!map.isEmpty()) result.add(map);
        }
        return List.copyOf(result);
    }

    private static Map<String, Object> map(Object value) {
        if (value instanceof ConfigurationSection section) {
            return new LinkedHashMap<>(section.getValues(false));
        }
        if (!(value instanceof Map<?, ?> raw)) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        raw.forEach((key, entry) -> result.put(String.valueOf(key), entry));
        return result;
    }

    private static Set<String> collectItemCandidates(List<RecipeDocument> documents) {
        Set<String> result = new TreeSet<>();
        for (var item : org.bukkit.Registry.ITEM) {
            if (!item.key().value().equals("air")) result.add(item.key().asString());
        }
        for (RecipeDocument document : documents) {
            collectItems(document.inputs(), result);
            collectItems(document.outputs(), result);
            collectItems(document.chanceOutputs(), result);
        }
        return result;
    }

    private static void collectItems(List<Map<String, Object>> nodes, Set<String> output) {
        for (Map<String, Object> node : nodes) collectItems(node, output);
    }

    private static void collectItems(Map<String, Object> node, Set<String> output) {
        String item = string(node.get("item"));
        if (!item.isBlank()) output.add(normalizeKey(item));
        for (String nested : List.of("any-of", "all", "not")) {
            Object value = node.get(nested);
            if (value instanceof List<?> list) {
                for (Object child : list) collectItems(map(child), output);
            } else if (value instanceof Map<?, ?>) {
                collectItems(map(value), output);
            }
        }
    }

    private static List<RecipeIngredient> ingredients(List<Map<String, Object>> inputs, ItemTagSource tags) {
        List<RecipeIngredient> result = new ArrayList<>();
        for (int index = 0; index < inputs.size(); index++) {
            Map<String, Object> input = inputs.get(index);
            int amount = amount(input.get("amount"));
            Set<String> resolved = resolve(input, tags);
            final boolean itemChoices = resolved.stream().anyMatch(value -> !value.startsWith("@"));
            List<RecipeItem> choices = resolved.stream().sorted().map(value -> itemChoices && !value.startsWith("@")
                    ? RecipeItem.of(value) : resourceItem(value, amount, input.get("item-tag"))).toList();
            if (choices.isEmpty()) {
                choices = List.of(tagItem(string(input.get("item-tag")), amount));
            }
            result.add(new RecipeIngredient(choices, amount, MekanizedRecipePage.sourceInputSlot(index),
                    resolved.stream().allMatch(value -> value.startsWith("@tag/")) ? RecipeIngredient.Role.INFO : RecipeIngredient.Role.INGREDIENT));
        }
        return List.copyOf(result);
    }

    static Set<String> resolve(Map<String, Object> expression, ItemTagSource tags) {
        if (expression.containsKey("item")) return Set.of(normalizeKey(string(expression.get("item"))));
        if (expression.containsKey("item-tag")) {
            String tag = normalizeKey(string(expression.get("item-tag")));
            Set<String> members = tags.members(tag);
            return members.isEmpty() ? Set.of("@tag/" + tag) : members;
        }
        if (expression.containsKey("tag")) {
            String tag = normalizeKey(string(expression.get("tag")));
            return tags.resources(tag);
        }
        if (expression.containsKey("type")) return Set.of("@resource/" + normalizeKey(string(expression.get("type"))));
        if (expression.get("any-of") instanceof List<?> choices) {
            Set<String> result = new LinkedHashSet<>();
            choices.forEach(choice -> result.addAll(resolve(map(choice), tags)));
            return result;
        }
        if (expression.get("all") instanceof List<?> requirements) {
            Set<String> result = null;
            for (Object requirement : requirements) {
                Set<String> choices = resolve(map(requirement), tags);
                if (result == null) result = new LinkedHashSet<>(choices);
                else result.retainAll(choices);
            }
            return result == null ? Set.of() : result;
        }
        if (expression.containsKey("not")) {
            Object excluded = expression.get("not");
            Set<String> result = new LinkedHashSet<>(tags.universe());
            result.removeAll(resolve(map(excluded), tags));
            return result;
        }
        return Set.of();
    }

    private static List<RecipeResult> results(List<Map<String, Object>> outputs,
                                               List<Map<String, Object>> chanceOutputs, SourceText text) {
        List<RecipeResult> results = new ArrayList<>();
        for (Map<String, Object> output : outputs) {
            results.add(result(output, MekanizedRecipePage.sourceOutputSlot(results.size()), null));
        }
        for (Map<String, Object> output : chanceOutputs) {
            results.add(result(output, MekanizedRecipePage.sourceOutputSlot(results.size()), text.deferred("note.extra_output", "Additional output.")));
        }
        return List.copyOf(results);
    }

    private static RecipeResult result(Map<String, Object> output, int slot, String note) {
        String item = string(output.get("item"));
        RecipeItem result = item.isBlank()
                ? resourceItem("@resource/" + normalizeKey(string(output.get("type"))), amount(output.get("amount")), null)
                : RecipeItem.of(normalizeKey(item));
        if (!item.isBlank() && output.get("stack") instanceof ItemStack stack) {
            result = RecipeItem.stack(result.provider(), result.id(), stack);
        }
        return new RecipeResult(result, amount(output.get("amount")), slot, note);
    }

    private static List<String> notes(RecipeDocument document, SourceText text) {
        List<String> notes = new ArrayList<>();
        if (document.duration() > 0) {
            notes.add(text.deferred("note.duration", "Takes {ticks} game ticks.",
                    "ticks", document.duration()));
        }
        for (Map<String, Object> cost : document.costs()) {
            long amount = number(cost.get("amount"), 0L);
            String type = normalizeKey(string(cost.get("type")));
            if (amount <= 0 || type.isBlank()) continue;
            if (type.equals("machineengine:energy")) {
                notes.add(text.deferred("note.energy", "Uses {amount} J of energy per tick.", "amount", amount));
            } else {
                String resource = resourceName(type);
                notes.add(text.deferred("note.resource_cost", "Uses {amount} {resource} per tick.",
                        "amount", amount, "resource", resource));
            }
        }
        return List.copyOf(notes);
    }

    private static RecipeItem resourceItem(String marker, int amount, Object tagValue) {
        if (marker.startsWith("@tag/")) return tagItem(marker.substring("@tag/".length()), amount);
        String key = marker.startsWith("@resource/") ? marker.substring("@resource/".length()) : marker;
        String name = resourceName(key);
        Material icon = key.equals("machineengine:energy") ? Material.GLOWSTONE_DUST
                : isFluid(key) ? Material.WATER_BUCKET : Material.PAPER;
        String id = "resource/" + key.replace(':', '/');
        List<String> lore = List.of(resourceAmount(key, amount));
        if (tagValue != null && !string(tagValue).isBlank()) lore = List.of("#" + normalizeKey(string(tagValue)), resourceAmount(key, amount));
        return displayResource(id, icon).withName(name).withLore(lore);
    }

    private static RecipeItem tagItem(String tag, int amount) {
        String display = tag.isBlank() ? "Item tag" : "#" + normalizeKey(tag);
        String id = "tag/" + (tag.isBlank() ? "unknown" : normalizeKey(tag).replace(':', '/'));
        return displayResource(id, Material.PAPER).withName(display)
                .withLore(List.of(resourceAmount("", amount)));
    }

    private static RecipeItem displayResource(String id, Material material) {
        ItemStack icon = new ItemStack(material);
        // CER compares serialized stacks. Keep the same resource identifiable at every recipe amount.
        icon.editMeta(meta -> {
            meta.getPersistentDataContainer().set(DISPLAY_RESOURCE_ID, PersistentDataType.STRING, id);
            NamespacedKey model = MekanizedResourceIcons.MODELS.get(id);
            if (model != null) meta.setItemModel(model);
        });
        return RecipeItem.stack(ID, id, icon);
    }

    private static String resourceAmount(String type, int amount) {
        String unit = isEnergy(type) ? "J" : isFluid(type) || isChemical(type) ? "mB" : "";
        if (unit.isBlank()) return "x" + amount;
        return amount + " " + unit;
    }

    private static String resourceName(String type) {
        if (type.equals("machineengine:energy")) return "<cer-lang:mekanized:energy>";
        int colon = type.indexOf(':');
        String namespace = colon < 0 ? "mekanized" : type.substring(0, colon);
        String path = colon < 0 ? type : type.substring(colon + 1);
        if (path.startsWith("fluid/")) {
            String fluid = path.substring("fluid/".length());
            return namespace.equals("minecraft") || namespace.equals("machineengine") ? "<lang:block.minecraft." + fluid + ">"
                    : "<lang:block.mekanized." + fluid + ">";
        }
        return "<lang:chemical." + namespace + "." + path + ">";
    }

    private static boolean isEnergy(String key) { return key.equals("machineengine:energy"); }
    private static boolean isFluid(String key) { return key.contains(":fluid/"); }
    private static boolean isChemical(String key) { return key.startsWith("mekanized:") && !isFluid(key); }

    private static LocalizedStation localized(Station station, SourceText text) {
        String key = "station." + station.language();
        String en = text.deferred(key, "Mekanized·" + station.english());
        String zh = text.deferred(key, "通用机械·" + station.chinese());
        String tw = text.deferred(key, "通用機械·" + station.traditionalChinese());
        return new LocalizedStation(en, dev.che1s.craftenginerecipe.api.LocalizedText.of(Map.of(
                "en_US", en, "zh_CN", zh, "zh_TW", tw)));
    }

    private static int amount(Object value) {
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, number(value, 1L)));
    }

    private static long number(Object value, long fallback) {
        return value instanceof Number number ? number.longValue() : fallback;
    }

    private static String string(Object value) { return value == null ? "" : String.valueOf(value).trim(); }

    private static String normalizeKey(String value) {
        String key = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        return key.isBlank() || key.indexOf(':') >= 0 ? key : "mekanized:" + key;
    }

    private static Map<String, Station> stations() {
        Map<String, Station> stations = new HashMap<>();
        add(stations, "enriching", "enrichment_chamber", "富集仓", "富集倉", "Enrichment Chamber");
        add(stations, "crushing", "crusher", "粉碎机", "粉碎機", "Crusher");
        add(stations, "smelting", "energized_smelter", "能量冶炼炉", "充能冶煉爐", "Energized Smelter");
        add(stations, "compressing", "osmium_compressor", "锇压缩机", "鋨壓縮機", "Osmium Compressor");
        add(stations, "combining", "combiner", "组合机", "融合機", "Combiner");
        add(stations, "metallurgic_infusing", "metallurgic_infuser", "冶金灌注机", "冶金灌注機", "Metallurgic Infuser");
        add(stations, "purifying", "purification_chamber", "净化仓", "淨化倉", "Purification Chamber");
        add(stations, "sawing", "precision_sawmill", "精准锯木机", "精密鋸木機", "Precision Sawmill");
        add(stations, "chemical_conversion", "resource_conversion", "mekanized:chemical_oxidizer", "资源转换", "資源轉換", "Resource Conversion");
        add(stations, "energy_conversion", "energy_conversion", "mekanized:energy_tablet", "能量转换", "能量轉換", "Energy Conversion");
        add(stations, "oxidizing", "chemical_oxidizer", "化学氧化机", "化學氧化機", "Chemical Oxidizer");
        add(stations, "chemical_infusing", "chemical_infuser", "化学灌注机", "化學灌注器", "Chemical Infuser");
        add(stations, "injecting", "chemical_injection_chamber", "化学注入室", "化學壓射室", "Chemical Injection Chamber");
        add(stations, "dissolution", "chemical_dissolution_chamber", "化学溶解室", "化學溶解室", "Chemical Dissolution Chamber");
        add(stations, "washing", "chemical_washer", "化学清洗机", "化學清洗機", "Chemical Washer");
        add(stations, "crystallizing", "chemical_crystallizer", "化学结晶机", "化學結晶器", "Chemical Crystallizer");
        add(stations, "separating", "electrolytic_separator", "电解分离机", "電解分離器", "Electrolytic Separator");
        add(stations, "condensing", "rotary_condensentrator", "旋转冷凝机", "回旋式氣液轉換機", "Rotary Condensentrator");
        add(stations, "decondensing", "rotary_condensentrator", "旋转冷凝机", "回旋式氣液轉換機", "Rotary Condensentrator");
        add(stations, "reaction", "pressurized_reaction_chamber", "加压反应室", "加壓反應室", "Pressurized Reaction Chamber");
        add(stations, "centrifuging", "isotopic_centrifuge", "同位素离心机", "同位素離心機", "Isotopic Centrifuge");
        add(stations, "activating", "solar_neutron_activator", "太阳中子活化器", "太陽能中子活化器", "Solar Neutron Activator");
        add(stations, "nucleosynthesizing", "antiprotonic_nucleosynthesizer", "反质子核合成器", "反質子核合成器", "Antiprotonic Nucleosynthesizer");
        add(stations, "painting", "painting_machine", "染色机", "噴塗機", "Painting Machine");
        add(stations, "pigment_extracting", "pigment_extractor", "颜料提取机", "顏料提取機", "Pigment Extractor");
        add(stations, "pigment_mixing", "pigment_mixer", "颜料混合机", "顏料混合機", "Pigment Mixer");
        add(stations, "evaporating", "thermal_evaporation_controller", "热蒸发塔", "熱力蒸餾控制器", "Thermal Evaporation Tower");
        add(stations, "bucket_filling", "chemical_bucket_conversion", "minecraft:bucket", "化学品桶转换", "化學品桶轉換", "Chemical Bucket Conversion");
        add(stations, "bucket_draining", "chemical_bucket_conversion", "minecraft:bucket", "化学品桶转换", "化學品桶轉換", "Chemical Bucket Conversion");
        return Map.copyOf(stations);
    }

    private static void add(Map<String, Station> stations, String type, String id, String zh, String tw, String en) {
        add(stations, type, id, "mekanized:" + id, zh, tw, en);
    }

    private static void add(Map<String, Station> stations, String type, String id, String icon, String zh, String tw, String en) {
        String language = switch (type) {
            case "chemical_conversion" -> "chemical_conversion";
            case "energy_conversion" -> "energy_conversion";
            case "bucket_filling", "bucket_draining" -> "chemical_buckets";
            default -> type;
        };
        stations.put("mekanized:" + type, new Station(id, icon, zh, tw, en, language));
    }

    private record Station(String id, String icon, String chinese, String traditionalChinese, String english, String language) {}
    private record LocalizedStation(String english, dev.che1s.craftenginerecipe.api.LocalizedText translations) {}
    record RecipeDocument(String id, String type, List<Map<String, Object>> inputs,
                          List<Map<String, Object>> outputs, List<Map<String, Object>> chanceOutputs,
                          List<Map<String, Object>> costs, long duration) {}

    interface ItemTagSource {
        Set<String> universe();
        Set<String> members(String tag);
        default Set<String> resources(String tag) { return Set.of(); }
    }

    static final class TagLookup implements ItemTagSource {
        private final Set<String> candidates;
        private final Object tags;
        private final Method containsItem;
        private final Method resourceMembers;
        private final Method keyFactory;
        private final Map<String, Set<String>> cache = new HashMap<>();

        TagLookup(MachineEngineAccess.Snapshot snapshot, Set<String> candidates) throws ReflectiveOperationException {
            this.candidates = Set.copyOf(candidates);
            this.tags = snapshot.tags();
            ClassLoader loader = snapshot.loader();
            Class<?> keyClass = Class.forName("net.kyori.adventure.key.Key", true, loader);
            Class<?> tagsClass = Class.forName("fr.robie.machineengine.api.resource.tag.ResourceTags", true, loader);
            this.resourceMembers = tagsClass.getMethod("members", keyClass);
            this.containsItem = tagsClass.getMethod("containsItem", keyClass, keyClass);
            this.keyFactory = keyClass.getMethod("key", String.class);
        }

        @Override public Set<String> universe() { return this.candidates; }

        @Override public Set<String> members(String tag) {
            return this.cache.computeIfAbsent(tag, this::lookup);
        }

        @Override public Set<String> resources(String tag) {
            try {
                Collection<?> types = (Collection<?>) resourceMembers.invoke(tags, keyFactory.invoke(null, tag));
                Set<String> values = new TreeSet<>();
                for (Object type : types) values.add("@resource/" + ((net.kyori.adventure.key.Keyed) type).key().asString());
                return values;
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Cannot resolve resource tag " + tag, error);
            }
        }

        private Set<String> lookup(String tag) {
            Set<String> members = new LinkedHashSet<>();
            try {
                Object tagKey = this.keyFactory.invoke(null, tag);
                for (String candidate : this.candidates) {
                    Object itemKey = this.keyFactory.invoke(null, candidate);
                    if (Boolean.TRUE.equals(this.containsItem.invoke(this.tags, tagKey, itemKey))) members.add(candidate);
                }
            } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
                return Set.of();
            }
            return Set.copyOf(members);
        }
    }

    private record MachineEngineAccess(ClassLoader loader, Object engine, Object registries, Object recipeRegistry) {
        private static MachineEngineAccess connect() throws ReflectiveOperationException {
            Plugin plugin = Bukkit.getPluginManager().getPlugin(MACHINE_ENGINE_PLUGIN);
            if (plugin == null || !plugin.isEnabled()) throw new IllegalStateException("MachineEngine is not enabled");
            ClassLoader loader = plugin.getClass().getClassLoader();
            Class<?> api = loader.loadClass("fr.robie.machineengine.api.MachineEngine");
            Object engine = api.getMethod("get").invoke(null);
            Object registries = api.getMethod("registries").invoke(engine);
            Object recipeRegistry = registry(loader, registries, "RECIPE");
            return new MachineEngineAccess(loader, engine, registries, recipeRegistry);
        }

        private static Object registry(ClassLoader loader, Object access, String field) throws ReflectiveOperationException {
            Class<?> api = loader.loadClass("fr.robie.machineengine.api.registry.RegistryAccess");
            Class<?> type = loader.loadClass("fr.robie.machineengine.api.registry.RegistryType");
            Object key = loader.loadClass("fr.robie.machineengine.api.registry.Registries").getField(field).get(null);
            return api.getMethod("registry", type).invoke(access, key);
        }

        private long generation() throws ReflectiveOperationException {
            Class<?> reloadable = loader.loadClass("fr.robie.machineengine.api.registry.ReloadableRegistry");
            return ((Number) reloadable.getMethod("generation").invoke(recipeRegistry)).longValue();
        }

        private Snapshot snapshot() throws ReflectiveOperationException {
            Class<?> api = loader.loadClass("fr.robie.machineengine.api.MachineEngine");
            Method list = loader.loadClass("fr.robie.machineengine.api.registry.Registry").getMethod("values");
            Collection<?> values = (Collection<?>) list.invoke(recipeRegistry);
            Map<String, String> recipes = new LinkedHashMap<>();
            for (Object value : values) {
                Object recipeKey = value.getClass().getMethod("key").invoke(value);
                Object recipeRecipeType = value.getClass().getMethod("type").invoke(value);
                Object typeKey = recipeRecipeType.getClass().getMethod("key").invoke(recipeRecipeType);
                String id = String.valueOf(recipeKey);
                String type = String.valueOf(typeKey);
                if (type.startsWith("mekanized:")) recipes.put(id, type);
            }
            Object itemTagRegistry = registry(loader, registries, "ITEM_TAG");
            Collection<?> itemTagValues = (Collection<?>) list.invoke(itemTagRegistry);
            Object tags = api.getMethod("tags").invoke(engine);
            return new Snapshot(loader, Map.copyOf(recipes), List.copyOf(itemTagValues), tags);
        }

        private static Set<String> itemCandidates(Snapshot snapshot) throws ReflectiveOperationException {
            Set<String> items = new LinkedHashSet<>();
            for (Object contribution : snapshot.itemTags()) {
                Object values = contribution.getClass().getMethod("items").invoke(contribution);
                if (values instanceof Collection<?> collection) {
                    for (Object value : collection) items.add(String.valueOf(value));
                }
            }
            return items;
        }

        private record Snapshot(ClassLoader loader, Map<String, String> recipeTypes,
                                List<?> itemTags, Object tags) {}
    }
}
