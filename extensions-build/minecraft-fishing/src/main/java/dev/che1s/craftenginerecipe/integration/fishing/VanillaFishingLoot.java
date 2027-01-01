package dev.che1s.craftenginerecipe.integration.fishing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Logger;

final class VanillaFishingLoot {
    static final String ROOT = "minecraft:gameplay/fishing";

    record Catch(String tableId, String itemId, int count, boolean openWater,
                 List<String> biomes, boolean enchanted, boolean damaged) {}

    static List<Catch> load(Logger logger) {
        try {
            return read(new RegisteredFishingTables()::read, logger::warning);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot access Minecraft's active fishing tables", ex);
        }
    }

    private final Function<String, JsonObject> tables;
    private final Consumer<String> warning;
    private final Set<String> active = new HashSet<>();
    private final List<Catch> catches = new ArrayList<>();

    private VanillaFishingLoot(Function<String, JsonObject> tables, Consumer<String> warning) {
        this.tables = tables;
        this.warning = warning;
    }

    static List<Catch> read(Function<String, JsonObject> tables, Consumer<String> warning) {
        var reader = new VanillaFishingLoot(tables, warning);
        reader.table(ROOT, new Conditions(false, List.of()));
        return List.copyOf(reader.catches);
    }

    private void table(String id, Conditions conditions) {
        if (!active.add(id)) throw new UnsupportedRule("cyclic table reference " + id);
        try {
            JsonObject table = tables.apply(id);
            if (table == null) throw new IllegalStateException("Missing referenced fishing table " + id);
            require(modifiers(table).isEmpty(), "whole-table item modifier");
            int index = 0;
            for (var raw : list(table.get("pools"))) {
                String path = id + "/pool[" + index++ + "]";
                try {
                    JsonObject pool = raw.getAsJsonObject();
                    require(number(pool.get("rolls"), 1) == 1 && number(pool.get("bonus_rolls"), 0) == 0,
                            "variable or multiple rolls");
                    require(modifiers(pool).isEmpty(), "pool-wide item modifier");
                    Conditions when = conditions.and(pool);
                    int entryIndex = 0;
                    for (var element : list(pool.get("entries"))) {
                        String entryPath = path + "/entry[" + entryIndex++ + "]";
                        try {
                            entry(id, element.getAsJsonObject(), when);
                        } catch (UnsupportedRule unsupported) {
                            warning.accept("Skipping fishing loot " + entryPath + ": " + unsupported.getMessage());
                        }
                    }
                } catch (UnsupportedRule unsupported) {
                    warning.accept("Skipping fishing loot " + path + ": " + unsupported.getMessage());
                }
            }
        } finally {
            active.remove(id);
        }
    }

    private void entry(String tableId, JsonObject entry, Conditions inherited) {
        String type = entry.get("type").getAsString();
        if ("minecraft:empty".equals(type)) return;
        Conditions conditions = inherited.and(entry);
        int weight = number(entry.get("weight"), 1);
        int quality = number(entry.get("quality"), 0);
        if (weight <= 0 && quality == 0) return;
        if ("minecraft:loot_table".equals(type)) {
            require(modifiers(entry).isEmpty(), "modifier on a nested table");
            JsonElement value = entry.get("value");
            require(value != null && value.isJsonPrimitive(), "inline loot table");
            table(value.getAsString(), conditions);
            return;
        }
        require("minecraft:item".equals(type), type);
        String id = entry.get("name").getAsString();
        int count = 1;
        boolean enchanted = false;
        boolean damaged = false;
        for (var raw : modifiers(entry)) {
            require(raw.isJsonObject(), "referenced item modifier");
            JsonObject mod = raw.getAsJsonObject();
            require(conditionList(mod).isEmpty(), "conditional item modifier");
            String function = (mod.has("function") ? mod.get("function") : mod.get("type")).getAsString();
            switch (function) {
                case "minecraft:set_count" -> {
                    int amount = number(mod.get("count"), 1);
                    count = mod.has("add") && mod.get("add").getAsBoolean() ? Math.addExact(count, amount) : amount;
                }
                case "minecraft:set_damage" -> {
                    require(!mod.has("add") || !mod.get("add").getAsBoolean(), "relative durability modifier");
                    JsonElement damage = mod.get("damage");
                    if (damage != null && damage.isJsonPrimitive() && damage.getAsJsonPrimitive().isNumber()) {
                        damaged = damage.getAsDouble() < 1.0;
                    } else {
                        require(damage != null && damage.isJsonObject(), "dynamic durability");
                        var range = damage.getAsJsonObject();
                        require(range.has("type") && range.get("type").getAsString().equals("minecraft:uniform")
                                && range.has("max") && range.get("max").isJsonPrimitive()
                                && range.get("max").getAsDouble() < 1, "dynamic durability");
                        damaged = true;
                    }
                }
                case "minecraft:enchant_with_levels", "minecraft:enchant_randomly" -> {
                    enchanted = true;
                    if (id.equals("minecraft:book")) id = "minecraft:enchanted_book";
                }
                case "minecraft:set_potion" -> {
                    require(Set.of("minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion").contains(id),
                            "potion on unexpected item " + id);
                    String potion = mod.get("id").getAsString();
                    id += "/potion/" + potion.replace(':', '/');
                }
                default -> throw new UnsupportedRule(function);
            }
        }
        if (count > 0) catches.add(new Catch(tableId, id, count, conditions.openWater(),
                conditions.biomes(), enchanted, damaged));
    }

    private record Conditions(boolean openWater, List<String> biomes) {
        Conditions and(JsonObject node) {
            Conditions result = this;
            for (JsonElement raw : conditionList(node)) result = result.andTest(raw);
            return result;
        }

        private Conditions andTest(JsonElement raw) {
            require(raw.isJsonObject(), "referenced or composite predicate " + raw);
            JsonObject condition = raw.getAsJsonObject();
            String type = (condition.has("condition") ? condition.get("condition") : condition.get("type")).getAsString();
            if (type.equals("minecraft:all_of")) {
                Conditions result = this;
                for (var term : list(condition.get("terms"))) result = result.andTest(term);
                return result;
            }
            JsonElement predicateValue = condition.get("predicate");
            JsonObject predicate = predicateValue != null && predicateValue.isJsonObject()
                    ? predicateValue.getAsJsonObject() : null;
            switch (type) {
                case "minecraft:entity_properties" -> {
                    require("this".equals(condition.get("entity").getAsString()) && predicate != null && predicate.size() == 1,
                            "complex entity predicate");
                    JsonObject hook = predicate.getAsJsonObject("minecraft:type_specific/fishing_hook");
                    if (hook == null) {
                        hook = predicate.getAsJsonObject("type_specific");
                        require(hook != null && hook.size() == 2 && hook.has("type")
                                && "minecraft:fishing_hook".equals(hook.get("type").getAsString()), "non-fishing entity predicate");
                    } else {
                        require(hook.size() == 1, "additional fishing-hook properties");
                    }
                    require(hook.has("in_open_water") && hook.get("in_open_water").getAsBoolean(), "non-open-water predicate");
                    return new Conditions(true, biomes);
                }
                case "minecraft:location_check" -> {
                    require(predicate != null && predicate.size() == 1 && predicate.has("biomes")
                            && number(condition.get("offsetX"), 0) == 0 && number(condition.get("offsetY"), 0) == 0
                            && number(condition.get("offsetZ"), 0) == 0 && !condition.has("offset"), "complex location predicate");
                    var values = list(predicate.get("biomes")).stream().map(JsonElement::getAsString).distinct().toList();
                    require(!values.isEmpty() && (biomes.isEmpty() || biomes.equals(values)), "empty or intersecting biome lists");
                    return new Conditions(openWater, values);
                }
                default -> throw new UnsupportedRule(type);
            }
        }
    }

    private static List<JsonElement> modifiers(JsonObject node) {
        return list(node.has("modifier") ? node.get("modifier") : node.get("functions"));
    }

    private static List<JsonElement> conditionList(JsonObject node) {
        return list(node.has("condition") ? node.get("condition") : node.get("conditions"));
    }

    private static List<JsonElement> list(JsonElement element) {
        if (element == null) return List.of();
        return element.isJsonArray() ? element.getAsJsonArray().asList() : List.of(element);
    }

    private static int number(JsonElement element, int fallback) {
        if (element == null) return fallback;
        require(element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber(), "nonconstant numeric value " + element);
        try {
            return element.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException ex) {
            throw new UnsupportedRule("fractional or oversized number " + element);
        }
    }

    private static void require(boolean supported, String reason) {
        if (!supported) throw new UnsupportedRule(reason);
    }

    private static final class UnsupportedRule extends RuntimeException {
        UnsupportedRule(String reason) { super(reason); }
    }
}
