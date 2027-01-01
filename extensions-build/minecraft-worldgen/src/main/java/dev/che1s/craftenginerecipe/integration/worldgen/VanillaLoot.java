package dev.che1s.craftenginerecipe.integration.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.che1s.craftenginerecipe.api.extension.HarvestRules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static dev.che1s.craftenginerecipe.integration.worldgen.VanillaFeatures.*;

/** Translates the supported vanilla loot nodes to the shared worldgen harvest evaluator. */
final class VanillaLoot {
    private final Function<String, JsonElement> predicates;

    VanillaLoot(Function<String, JsonElement> predicates) {
        this.predicates = predicates;
    }

    HarvestRules.Harvest read(JsonElement json, List<String> tools) {
        if (json == null) return new HarvestRules.Harvest(tools, null, List.of(), true);
        return HarvestRules.parse(node(object(json)), Map.of("correct_tools", tools), null);
    }

    private Map<String, Object> node(JsonObject obj) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", kind(obj, "type"));
        if (obj.has("name")) map.put("item", string(obj, "name"));
        for (String key : List.of("rolls", "bonus_rolls", "quality", "weight")) {
            if (obj.has(key)) map.put(key, obj.get(key).toString());
        }
        for (String key : List.of("entries", "children", "pools")) {
            if (!obj.has(key)) continue;
            List<Object> children = new ArrayList<>();
            for (JsonElement child : array(obj, key)) children.add(node(object(child)));
            map.put(key, children);
        }
        map.put("conditions", conditions(obj, 0));
        List<Object> functions = new ArrayList<>();
        for (JsonElement fn : list(obj.has("modifier") ? obj.get("modifier") : obj.get("functions"))) {
            JsonObject f = object(fn);
            var converted = new LinkedHashMap<String, Object>();
            converted.put("type", kind(f, f.has("function") ? "function" : "type"));
            converted.put("conditions", conditions(f, 0));
            if (f.has("count")) {
                var count = f.get("count");
                if (count.isJsonPrimitive()) converted.put("count", count.getAsString());
                else {
                    JsonObject range = object(count);
                    converted.put("count", Map.of("type", kind(range, "type"), "min", string(range, "min"), "max", string(range, "max")));
                }
                converted.put("add", string(f, "add"));
            }
            if (f.has("formula")) {
                converted.put("enchantment", string(f, "enchantment"));
                converted.put("formula", Map.of("type", kind(f, "formula"),
                        "bonus_multiplier", string(object(f.get("parameters")), "bonusMultiplier")));
            }
            functions.add(converted);
        }
        map.put("functions", functions);
        return map;
    }

    private List<Object> conditions(JsonObject obj, int depth) {
        var result = new ArrayList<Object>();
        for (JsonElement el : list(obj.has("conditions") ? obj.get("conditions") : obj.get("condition"))) {
            result.add(condition(el, depth));
        }
        return result;
    }

    private Object condition(JsonElement el, int depth) {
        if (el == null || depth > 12) return Map.of("type", "unsupported");
        if (el.isJsonPrimitive()) return condition(predicates.apply(el.getAsString()), depth + 1);
        JsonObject c = object(el);
        String type = kind(c, c.has("condition") ? "condition" : "type");
        return switch (type) {
            case "match_tool" -> {
                JsonObject p = object(c.get("predicate"));
                if (p.size() == 1 && "minecraft:shears".equals(string(p, "items"))) {
                    yield Map.of("type", "match_item", "id", "minecraft:shears");
                }
                var patterns = object(p.get("predicates"));
                JsonArray ench = array(patterns, "minecraft:enchantments");
                if (p.size() == 1 && patterns.size() == 1 && ench.size() == 1) {
                    JsonObject term = object(ench.get(0));
                    JsonObject levels = object(term.get("levels"));
                    if (term.size() == 2 && string(term, "enchantments").equals("minecraft:silk_touch")
                            && levels.size() == 1 && string(levels, "min").equals("1")) {
                        yield Map.of("type", "enchantment", "predicate", "silk_touch>=1");
                    }
                }
                yield Map.of("type", "unsupported");
            }
            case "all_of", "any_of", "inverted" -> {
                List<Object> children = new ArrayList<>();
                for (JsonElement term : list(c.has("terms") ? c.get("terms") : c.get("term"))) {
                    children.add(condition(term, depth + 1));
                }
                yield Map.of("type", type, "terms", children);
            }
            case "random_chance" -> Map.of("type", "random", "value", string(c, "chance"));
            case "survives_explosion" -> Map.of("type", type);
            default -> Map.of("type", "unsupported");
        };
    }

    private static List<JsonElement> list(JsonElement value) {
        if (value == null) return List.of();
        return value.isJsonArray() ? value.getAsJsonArray().asList() : List.of(value);
    }
    private static String kind(JsonObject obj, String key) {
        String id = string(obj, key);
        return id.startsWith("minecraft:") ? id.substring(10) : id;
    }
}
