package dev.che1s.craftenginerecipe.integration.worldgen;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlacedFeatureReaderTest {
    private static Map<String, Object> yaml(String yaml) {
        return new Yaml().load(yaml);
    }

    @Test
    void keepsOreOutputsWithTheirOwnHostAndPlacement() {
        var ore = yaml("""
                type: minecraft:ore
                size: 10
                targets:
                  - target: {predicate_type: 'minecraft:tag_match', tag: 'minecraft:stone_ore_replaceables'}
                    state: {id: 'default:topaz_ore'}
                  - target: {predicate_type: 'minecraft:tag_match', tag: 'minecraft:deepslate_ore_replaceables'}
                    state: {id: 'default:deepslate_topaz_ore'}
                """);
        var placed = yaml("""
                feature: default:ore
                dimension-type: minecraft:overworld
                placement:
                  - {type: count, count: 4}
                  - type: height_range
                    height: {type: uniform, min-inclusive: {absolute: -32}, max_inclusive: {absolute: 112}}
                """);
        var entries = PlacedFeatureReader.read("default:topaz", placed, name -> {
            assertEquals("default:ore", name);
            return ore;
        });
        assertEquals(2, entries.size());
        assertEquals(List.of("#minecraft:stone_ore_replaceables"), entries.getFirst().substrates());
        assertEquals(List.of("#minecraft:deepslate_ore_replaceables"), entries.getLast().substrates());
        assertEquals("default:deepslate_topaz_ore", entries.getLast().blockId());
        assertEquals(List.of("minecraft:overworld"), entries.getLast().dimensions());
        assertEquals("-32～112", entries.getFirst().height());
        assertEquals(4, entries.getFirst().attempts());
        assertEquals(10, entries.getFirst().veinSize());
    }

    @Test
    void readsLegacyNestedPatchWithoutIndexingItsPredicatesAsOutputs() {
        var placed = yaml("""
                biome: [minecraft:plains, minecraft:forest]
                feature:
                  type: minecraft:random_patch
                  config:
                    tries: 64
                    feature:
                      feature:
                        type: minecraft:simple_block
                        config:
                          to_place:
                            type: minecraft:weighted_state_provider
                            entries:
                              - {weight: 5, data: {Name: 'demo:wild_pepper', Properties: {age: '0'}}}
                              - {weight: 2, data: {Name: 'demo:wild_pepper', Properties: {age: '1'}}}
                      placement:
                        - type: minecraft:block_predicate_filter
                          predicate:
                            type: minecraft:all_of
                            predicates:
                              - {type: matching_blocks, blocks: 'minecraft:air'}
                              - {type: matching_blocks, blocks: 'minecraft:grass_block', offset: [0,-1,0]}
                              - {type: would_survive, state: {Name: 'demo:decoy'}}
                placement:
                  - {type: rarity_filter, chance: 70}
                  - {type: heightmap, heightmap: MOTION_BLOCKING}
                """);
        var entries = PlacedFeatureReader.read("demo:patch", placed, name -> Map.of());
        assertEquals(1, entries.size());
        var feature = entries.getFirst();
        assertEquals("demo:wild_pepper", feature.blockId());
        assertEquals(List.of("minecraft:grass_block"), feature.substrates());
        assertEquals("MOTION_BLOCKING", feature.height());
        assertEquals(List.of("minecraft:plains", "minecraft:forest"), feature.biomes());
        assertEquals(70, feature.rarity());
        assertNull(feature.attempts());
    }

    @Test
    void extractsModernRuleOutputsAndIgnoresUnknownFeatures() {
        var placed = yaml("""
                feature:
                  type: minecraft:simple_block
                  to_place:
                    type: minecraft:rule_based
                    rules:
                      - if_true: {type: matching_blocks, blocks: 'minecraft:end_stone', offset: [0,-1,0]}
                        then:
                          type: minecraft:weighted
                          entries:
                            - {weight: 4, data: {id: 'demo:flower'}}
                            - {weight: 1, data: {id: 'demo:flower'}}
                """);
        var entries = PlacedFeatureReader.read("demo:flower_patch", placed, name -> Map.of());
        assertEquals(1, entries.size());
        assertEquals(List.of("minecraft:end_stone"), entries.getFirst().substrates());
        assertTrue(PlacedFeatureReader.read("demo:unknown", Map.of("feature",
                Map.of("type", "demo:java_generator", "state", Map.of("id", "demo:guess"))), name -> Map.of()).isEmpty());
    }
}
