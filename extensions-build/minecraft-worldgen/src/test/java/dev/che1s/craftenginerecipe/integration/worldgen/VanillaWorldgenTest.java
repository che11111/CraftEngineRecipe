package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.extension.HarvestRules;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VanillaWorldgenTest {
    @Test void configuredOutputExcludesReplacementBlocksAndFilters() {
        var placed = JsonParser.parseString("""
                {"feature":{"type":"minecraft:ore","config":{"size":4,"targets":[
                  {"target":{"predicate_type":"minecraft:block_match","block":"minecraft:stone"},
                   "state":{"Name":"minecraft:diamond_ore"}}]}},
                 "placement":[{"type":"minecraft:count","count":3},
                   {"type":"minecraft:height_range","height":{"type":"minecraft:uniform",
                   "min_inclusive":{"above_bottom":81},"max_inclusive":{"absolute":19}}}]}
                """);
        var output = VanillaFeatures.outputs(placed, (kind, id) -> fail(id));
        assertEquals(Set.of("minecraft:diamond_ore"), output.blocks().keySet());
        assertEquals(Set.of("minecraft:stone"), output.blocks().get("minecraft:diamond_ore"));
        assertEquals(new VanillaFeatures.Placement("Y 17 … 19 (uniform)", 3, null),
                VanillaFeatures.placement(placed.getAsJsonObject(), -64, 320));
    }

    @Test void namedProviderAndNestedPatchUseOnlyOutputStates() {
        var placed = JsonParser.parseString("""
                {"feature":{"type":"minecraft:random_patch","config":{"feature":{
                   "feature":{"type":"minecraft:simple_block","to_place":"plants:mix"},
                   "placement":[{"type":"minecraft:block_predicate_filter","block":"minecraft:air"}]}}}}
                """);
        var output = VanillaFeatures.outputs(placed, (kind, id) -> {
            assertEquals("provider", kind);
            assertEquals("plants:mix", id);
            return JsonParser.parseString("""
                    {"type":"minecraft:weighted","entries":[
                    {"data":"minecraft:poppy","weight":2},{"data":{"id":"minecraft:dandelion"},"weight":1}]}
                    """);
        });
        assertEquals(Set.of("minecraft:poppy", "minecraft:dandelion"), output.blocks().keySet());
    }

    @Test void resolvesActivePredicatesBeforeSeparatingLootPages() {
        var table = JsonParser.parseString("""
                {"pools":[{"rolls":1,"entries":[{"type":"minecraft:alternatives","children":[
                  {"type":"minecraft:item","name":"minecraft:diamond_ore","condition":"pack:tool"},
                  {"type":"minecraft:item","name":"minecraft:diamond","modifier":[
                    {"type":"minecraft:apply_bonus","enchantment":"minecraft:fortune","formula":"minecraft:ore_drops"}]}]}]}]}
                """);
        var loot = new VanillaLoot(id -> {
            assertEquals("pack:tool", id);
            return JsonParser.parseString("""
                    {"type":"minecraft:match_tool","predicate":{"items":"minecraft:shears"}}
                    """);
        });
        var harvest = loot.read(table, List.of());
        var pages = HarvestRules.pages(harvest.drops());
        assertFalse(harvest.partial());
        assertEquals("minecraft:diamond_ore", pages.get("shears").getFirst().item());
        assertTrue(pages.get("no_shears").getFirst().fortune());
    }
}
