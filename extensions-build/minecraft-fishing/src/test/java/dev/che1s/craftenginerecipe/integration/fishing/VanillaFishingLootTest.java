package dev.che1s.craftenginerecipe.integration.fishing;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class VanillaFishingLootTest {
    @Test
    void readsNestedTreasureAndOpenWaterConditionsInBothLootFormats() {
        for (boolean modern : List.of(false, true)) {
            String hook = modern
                    ? """
                      "condition":{"type":"minecraft:entity_properties","entity":"this",
                      "predicate":{"minecraft:type_specific/fishing_hook":{"in_open_water":true}}},
                      """
                    : """
                      "conditions":[{"condition":"minecraft:entity_properties","entity":"this",
                      "predicate":{"type_specific":{"type":"minecraft:fishing_hook","in_open_water":true}}}],
                      """;
            String enchant = modern ? """
                    "modifier":{"type":"minecraft:enchant_with_levels","levels":30}
                    """ : """
                    "functions":[{"function":"minecraft:enchant_with_levels","levels":30}]
                    """;
            var tables = Map.of(VanillaFishingLoot.ROOT, table("""
                    {"type":"minecraft:loot_table",%s"value":"pack:treasure","weight":5,"quality":2}
                    """.formatted(hook)), "pack:treasure", table("""
                    {"type":"minecraft:item","name":"minecraft:book",%s}
                    """.formatted(enchant)));
            var catches = VanillaFishingLoot.read(tables::get, message -> fail(message));
            assertEquals(List.of(new VanillaFishingLoot.Catch("pack:treasure", "minecraft:enchanted_book", 1,
                    true, List.of(), true, false)), catches);
        }
    }

    @Test
    void respectsBiomeRestrictedEntriesAndItemStackTransforms() {
        var root = table("""
                {"type":"minecraft:item","name":"minecraft:bamboo","weight":10,
                 "condition":{"type":"minecraft:location_check","predicate":{"biomes":["minecraft:jungle","#pack:warm"]}}},
                {"type":"minecraft:item","name":"minecraft:ink_sac","modifier":{"type":"minecraft:set_count","count":10}},
                {"type":"minecraft:item","name":"minecraft:potion","modifier":{"type":"minecraft:set_potion","id":"minecraft:water"}},
                {"type":"minecraft:item","name":"minecraft:fishing_rod","modifier":{"type":"minecraft:set_damage",
                 "damage":{"type":"minecraft:uniform","min":0,"max":0.9}}}
                """);
        var catches = VanillaFishingLoot.read(id -> root, message -> fail(message));
        assertEquals(List.of("minecraft:jungle", "#pack:warm"), catches.get(0).biomes());
        assertEquals(10, catches.get(1).count());
        assertEquals("minecraft:potion/potion/minecraft/water", catches.get(2).itemId());
        assertTrue(catches.get(3).damaged());
    }

    @Test
    void diagnosesCyclesOrUnsupportedRulesAndKeepsIndependentEntries() {
        var root = table("""
                {"type":"minecraft:loot_table","value":"minecraft:gameplay/fishing"},
                {"type":"minecraft:item","name":"minecraft:nether_star","condition":{"type":"minecraft:time_check"}},
                {"type":"minecraft:item","name":"minecraft:stick","modifier":{"type":"minecraft:set_item"}},
                {"type":"minecraft:item","name":"minecraft:cod"}
                """);
        List<String> warnings = new ArrayList<>();
        var catches = VanillaFishingLoot.read(id -> root, warnings::add);
        assertEquals(3, warnings.size());
        assertEquals(List.of("minecraft:cod"), catches.stream().map(VanillaFishingLoot.Catch::itemId).toList());
    }

    private static JsonObject table(String entries) {
        return JsonParser.parseString("{\"pools\":[{\"rolls\":1,\"entries\":[" + entries + "]}]}").getAsJsonObject();
    }
}
