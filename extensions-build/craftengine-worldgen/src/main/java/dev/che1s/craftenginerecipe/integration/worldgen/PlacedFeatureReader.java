package dev.che1s.craftenginerecipe.integration.worldgen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static dev.che1s.craftenginerecipe.api.extension.YamlTree.map;

/** 仅在已知 Minecraft 地物编解码器使用的位置读取生成的方块状态。 */
final class PlacedFeatureReader {
    private PlacedFeatureReader() {}

    static List<WorldgenData.Feature> read(String id, Map<String, Object> placed,
                                           Function<String, Map<String, Object>> configured) {
        placed = normalized(placed);
        Map<String, Object> feature = resolve(placed.get("feature"), configured);
        String type = name(feature.get("type"));
        if (type.isEmpty()) return List.of();
        Placement placement = new Placement();
        placement.read(placed.get("placement"));
        Map<String, Object> config = config(feature);
        Map<String, Set<String>> outputs = new LinkedHashMap<>();
        outputs(feature, configured, placement.substrates, outputs, 0);
        List<WorldgenData.Feature> result = new ArrayList<>();
        for (var entry : outputs.entrySet()) {
            result.add(new WorldgenData.Feature(id, entry.getKey(), type,
                    names(placed, "world", "worlds"),
                    names(placed, "dimension", "dimensions", "dimension_type", "dimension_types", "environment", "environments"),
                    names(placed, "biome", "biomes"), placement.height, placement.attempts, placement.rarity,
                    type.equals("minecraft:ore") || type.equals("minecraft:scattered_ore") ? integer(config.get("size")) : null,
                    List.copyOf(entry.getValue())));
        }
        return result;
    }

    private static void outputs(Map<String, Object> feature, Function<String, Map<String, Object>> configured,
                                Set<String> ground, Map<String, Set<String>> outputs, int depth) {
        if (depth > 12) return;
        Map<String, Object> config = config(feature);
        switch (name(feature.get("type"))) {
            case "minecraft:ore", "minecraft:scattered_ore" -> {
                for (Object raw : list(config.get("targets"))) {
                    var target = map(raw);
                    var predicate = map(target.get("target"));
                    Set<String> replacement = new LinkedHashSet<>();
                    String test = name(predicate.get("predicate_type"));
                    if (test.equals("minecraft:tag_match")) addNames(replacement, predicate.get("tag"), true);
                    if (test.equals("minecraft:block_match")) addNames(replacement, predicate.get("block"), false);
                    state(target.get("state"), replacement, outputs);
                }
            }
            case "minecraft:simple_block" -> provider(config.get("to_place"), ground, outputs);
            case "minecraft:random_patch", "minecraft:flower", "minecraft:no_bonemeal_flower" -> {
                Map<String, Object> nested = map(config.get("feature"));
                Placement nestedPlacement = new Placement();
                nestedPlacement.substrates.addAll(ground);
                nestedPlacement.read(nested.get("placement"));
                outputs(resolve(nested.get("feature"), configured), configured, nestedPlacement.substrates, outputs, depth + 1);
            }
            case "minecraft:block_column" -> {
                for (Object layer : list(config.get("layers"))) provider(map(layer).get("provider"), ground, outputs);
            }
            case "minecraft:tree" -> {
                provider(config.get("trunk_provider"), ground, outputs);
                provider(config.get("foliage_provider"), ground, outputs);
            }
            default -> { }
        }
    }

    private static void provider(Object raw, Set<String> ground, Map<String, Set<String>> outputs) {
        Map<String, Object> provider = map(raw);
        switch (name(provider.get("type"))) {
            case "minecraft:simple", "minecraft:simple_state_provider", "craftengine:simple_state_provider" ->
                    state(provider.get("state"), ground, outputs);
            case "minecraft:weighted", "minecraft:weighted_state_provider" -> {
                for (Object entry : list(provider.get("entries"))) state(map(entry).get("data"), ground, outputs);
            }
            case "minecraft:rule_based", "minecraft:rule_based_state_provider" -> {
                provider(provider.get("fallback"), ground, outputs);
                for (Object rawRule : list(provider.get("rules"))) {
                    var rule = map(rawRule);
                    var ruleGround = new LinkedHashSet<>(ground);
                    collectGround(rule.get("if_true"), ruleGround);
                    provider(rule.get("then"), ruleGround, outputs);
                }
            }
            default -> { }
        }
    }

    private static void state(Object raw, Set<String> ground, Map<String, Set<String>> outputs) {
        Map<String, Object> state = map(raw);
        Object field = raw instanceof String ? raw : state.getOrDefault("id", state.get("Name"));
        String id = name(field);
        if (!id.isEmpty()) outputs.computeIfAbsent(id, ignored -> new LinkedHashSet<>()).addAll(ground);
    }

    private static void collectGround(Object raw, Set<String> ground) {
        Map<String, Object> predicate = map(raw);
        String type = name(predicate.get("type"));
        if (type.equals("minecraft:all_of")) {
            for (Object child : list(predicate.get("predicates"))) collectGround(child, ground);
        } else if (List.of(0, -1, 0).equals(predicate.get("offset"))) {
            if (type.equals("minecraft:matching_blocks")) addNames(ground, predicate.get("blocks"), false);
            if (type.equals("minecraft:matching_block_tag")) addNames(ground, predicate.get("tag"), true);
        }
    }

    private static void addNames(Set<String> target, Object value, boolean tag) {
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) addNames(target, item, tag);
        } else if (value instanceof String text && !text.isBlank()) {
            target.add(tag && !text.startsWith("#") ? "#" + text : text);
        }
    }

    private static Map<String, Object> resolve(Object value, Function<String, Map<String, Object>> configured) {
        return value instanceof String reference ? normalized(configured.apply(reference)) : map(value);
    }

    // 在整棵编解码器树中，CE 的地物和放置配置键都接受这两种分隔符。
    private static Map<String, Object> normalized(Map<String, Object> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(key.replace('-', '_'), normalizedValue(value)));
        return result;
    }

    private static Object normalizedValue(Object value) {
        if (value instanceof Map<?, ?>) return normalized(map(value));
        if (value instanceof List<?> list) return list.stream().map(PlacedFeatureReader::normalizedValue).toList();
        return value;
    }

    private static Map<String, Object> config(Map<String, Object> feature) {
        return feature.containsKey("config") ? map(feature.get("config")) : feature;
    }

    private static List<?> list(Object value) {
        return value instanceof List<?> list ? list : List.of();
    }

    private static List<String> names(Map<String, Object> section, String... keys) {
        Set<String> values = new LinkedHashSet<>();
        for (String key : keys) {
            addNames(values, section.get(key), false);
        }
        return List.copyOf(values);
    }

    private static String name(Object raw) {
        if (!(raw instanceof String value) || value.isBlank()) return "";
        return value.contains(":") ? value : "minecraft:" + value;
    }

    private static Integer integer(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private static final class Placement {
        private final Set<String> substrates = new LinkedHashSet<>();
        private String height;
        private Integer attempts;
        private Integer rarity;

        void read(Object raw) {
            for (Object value : list(raw)) {
                Map<String, Object> step = map(value);
                switch (name(step.get("type"))) {
                    case "minecraft:count" -> attempts = integer(step.get("count"));
                    case "minecraft:rarity_filter" -> rarity = integer(step.get("chance"));
                    case "minecraft:height_range" -> height = height(step.get("height"));
                    case "minecraft:heightmap" -> height = step.get("heightmap") instanceof String s ? s : null;
                    case "minecraft:block_predicate_filter" -> collectGround(step.get("predicate"), substrates);
                    default -> { }
                }
            }
        }

        private static String height(Object raw) {
            Map<String, Object> height = map(raw);
            String exact = anchor(raw);
            if (exact != null) return exact;
            String min = anchor(height.get("min_inclusive"));
            String max = anchor(height.get("max_inclusive"));
            return min == null || max == null ? null : min + "～" + max;
        }

        private static String anchor(Object raw) {
            if (raw instanceof Number number) return number.toString();
            Object absolute = map(raw).get("absolute");
            return absolute instanceof Number number ? number.toString() : null;
        }
    }
}
