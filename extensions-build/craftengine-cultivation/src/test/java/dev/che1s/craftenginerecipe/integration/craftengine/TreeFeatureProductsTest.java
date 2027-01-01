package dev.che1s.craftenginerecipe.integration.craftengine;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TreeFeatureProductsTest {
    @Test
    void readsRegisteredStatesAndFruitWithoutTreatingSubstratesAsOutputs() {
        var tree = JsonParser.parseString("""
                {"type":"minecraft:tree","trunk_provider":{"id":"test:wood"},
                 "foliage_provider":"test:leaf_mix",
                 "below_trunk_provider":{"id":"minecraft:dirt"},
                 "trunk_placer":{"ground_coconut_provider":{"state":{"id":"test:coconut"}}},
                 "foliage_placer":{"coconut_provider":{"id":"test:coconut"}}}
                """);
        var leaves = JsonParser.parseString("""
                {"type":"minecraft:rule_based","fallback":{"id":"test:leaves"},
                 "rules":[{"if_true":{"state":{"id":"minecraft:sand"}},"then":{"id":"test:yellow_leaves"}}]}
                """);
        assertEquals(List.of("test:wood", "test:leaves", "test:yellow_leaves", "test:coconut"),
                TreeFeatureProducts.read(tree, id -> id.equals("test:leaf_mix") ? leaves : null));
    }

    @Test
    void distinguishesCompactBlockStatesFromProviderReferences() {
        var tree = JsonParser.parseString("""
                {"type":"minecraft:tree","trunk_provider":{"type":"minecraft:weighted","entries":[
                 {"weight":1,"data":"test:wood"}]},"foliage_provider":"test:provider"}
                """);
        var noise = JsonParser.parseString("""
                {"type":"minecraft:noise","states":["test:leaves","test:buds"]}
                """);
        assertEquals(List.of("test:wood", "test:leaves", "test:buds"),
                TreeFeatureProducts.read(tree, id -> id.equals("test:provider") ? noise : null));
    }

    @Test
    void readsLegacyWeightedProvidersAndNestedConfig() {
        var tree = JsonParser.parseString("""
                {"type":"minecraft:tree","config":{"trunk_provider":{"state":{"Name":"pack:trunk"}},
                 "foliage_provider":{"entries":[{"weight":3,"data":{"Name":"pack:leaves"}},
                 {"weight":1,"data":{"Name":"pack:buds"}}]},"dirt_provider":{"state":{"Name":"minecraft:dirt"}}}}
                """);
        assertEquals(List.of("pack:trunk", "pack:leaves", "pack:buds"), TreeFeatureProducts.read(tree, id -> null));
    }
}
