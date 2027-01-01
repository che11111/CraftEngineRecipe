package dev.che1s.craftenginerecipe.integration.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;

/** Extracts only states written by supported features. Predicate states are placement constraints. */
final class VanillaFeatures {
    record Output(String kind, Map<String, Set<String>> blocks, Integer size) {}
    record Placement(String height, Integer count, Integer rarity) {}

    static Output outputs(JsonElement placed, BiFunction<String, String, JsonElement> resolve) {
        return outputs(placed, resolve, 0);
    }

    private static Output outputs(JsonElement placed, BiFunction<String, String, JsonElement> resolve, int depth) {
        if (depth > 12) return null;
        JsonObject placement = object(deref(placed, "placed", resolve));
        JsonObject feature = object(deref(placement.get("feature"), "feature", resolve));
        String type = string(feature, "type");
        JsonObject config = feature.has("config") ? object(feature.get("config")) : feature;
        var blocks = new LinkedHashMap<String, Set<String>>();
        switch (type) {
            case "minecraft:ore", "minecraft:scattered_ore" -> {
                for (JsonElement entry : array(config, "targets")) {
                    JsonObject target = object(entry);
                    String block = state(target.get("state"));
                    if (!block.isEmpty()) blocks.computeIfAbsent(block, k -> new LinkedHashSet<>())
                            .add(predicate(object(target.get("target"))));
                }
            }
            case "minecraft:flower", "minecraft:no_bonemeal_flower", "minecraft:random_patch" -> {
                Output inner = outputs(config.get("feature"), resolve, depth + 1);
                if (inner == null) return null;
                return new Output(type, inner.blocks, inner.size);
            }
            case "minecraft:simple_block" -> {
                var states = new LinkedHashSet<String>();
                provider(config.get("to_place"), states, resolve, depth);
                for (String block : states) blocks.put(block, Set.of());
            }
            default -> { return null; }
        }
        return new Output(type, blocks, number(config, "size"));
    }

    private static void provider(JsonElement value, Set<String> states, BiFunction<String, String, JsonElement> resolve, int depth) {
        if (value == null || depth > 12) return;
        if (value.isJsonPrimitive()) {
            JsonElement ref = resolve.apply("provider", value.getAsString());
            if (ref != null) provider(ref, states, resolve, depth + 1);
            return;
        }
        JsonObject provider = object(value);
        for (String key : List.of("state", "default_state")) addState(provider.get(key), states);
        addState(provider, states);
        for (String key : List.of("states", "low_states", "high_states")) {
            for (JsonElement state : array(provider, key)) addState(state, states);
        }
        for (JsonElement entry : array(provider, "entries")) addState(object(entry).get("data"), states);
    }

    private static void addState(JsonElement value, Set<String> states) {
        String id = state(value);
        if (!id.isEmpty()) states.add(id);
    }

    static Placement placement(JsonObject placed, int bottom, int top) {
        String height = null;
        Integer count = null;
        Integer rarity = null;
        boolean first = true;
        for (JsonElement el : array(placed, "placement")) {
            JsonObject mod = object(el);
            switch (string(mod, "type")) {
                case "minecraft:count" -> { if (first) count = number(mod, "count"); }
                case "minecraft:rarity_filter" -> { if (rarity == null) rarity = number(mod, "chance"); }
                case "minecraft:height_range" -> {
                    JsonObject h = object(mod.get("height"));
                    Integer min = anchor(object(h.get("min_inclusive")), bottom, top);
                    Integer max = anchor(object(h.get("max_inclusive")), bottom, top);
                    Integer fixed = anchor(h, bottom, top);
                    if (fixed != null) height = "Y " + fixed;
                    else if (min != null && max != null) height = "Y " + min + " … " + max
                            + " (" + string(h, "type").replace("minecraft:", "") + ")";
                }
                case "minecraft:heightmap" -> height = string(mod, "heightmap");
                default -> { }
            }
            first = false;
        }
        return new Placement(height, count, rarity);
    }

    private static Integer anchor(JsonObject anchor, int bottom, int top) {
        if (anchor.has("absolute")) return number(anchor, "absolute");
        if (anchor.has("above_bottom")) return bottom + anchor.get("above_bottom").getAsInt();
        if (anchor.has("below_top")) return top - 1 - anchor.get("below_top").getAsInt();
        return null;
    }

    private static String predicate(JsonObject rule) {
        return switch (string(rule, "predicate_type")) {
            case "minecraft:block_match" -> string(rule, "block");
            case "minecraft:tag_match" -> "#" + string(rule, "tag");
            case "minecraft:height_match" -> "Y " + rule.get("min_inclusive") + " … " + rule.get("max_inclusive");
            case "minecraft:not" -> "!(" + predicate(object(rule.get("rule"))) + ")";
            case "minecraft:all_of", "minecraft:any_of" -> {
                var parts = new ArrayList<String>();
                for (JsonElement child : array(rule, "rules")) parts.add(predicate(object(child)));
                yield "(" + String.join(string(rule, "predicate_type").endsWith("all_of") ? " ∧ " : " ∨ ", parts) + ")";
            }
            default -> rule.toString();
        };
    }

    private static JsonElement deref(JsonElement value, String kind, BiFunction<String, String, JsonElement> resolve) {
        return value != null && value.isJsonPrimitive() ? resolve.apply(kind, value.getAsString()) : value;
    }
    private static String state(JsonElement value) {
        if (value != null && value.isJsonPrimitive()) return value.getAsString();
        JsonObject state = object(value);
        return string(state, state.has("Name") ? "Name" : "id");
    }
    static JsonObject object(JsonElement value) {
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }
    static JsonArray array(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonArray() ? obj.getAsJsonArray(key) : new JsonArray();
    }
    static String string(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : "";
    }
    private static Integer number(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsInt() : null;
    }
}
