package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.extension.HarvestRules;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import static org.junit.jupiter.api.Assertions.*;

class HarvestRulesTest {
    private static HarvestRules.Harvest harvest(String yaml, Map<String, ?> settings) {
        Map<?, ?> loot = new Yaml().load(yaml);
        return HarvestRules.parse(loot, settings, "example:block");
    }

    @Test
    void topazOreHasExclusiveSilkAndFortuneBranchesWithCustomBreakPower() {
        var result = harvest("""
                pools:
                  - entries:
                      - type: alternatives
                        children:
                          - type: item
                            item: default:topaz_ore
                            conditions: [{type: enchantment, predicate: 'minecraft:silk_touch>=1'}]
                          - type: item
                            item: default:topaz
                            functions:
                              - {type: set_count, count: 2}
                              - {type: apply_bonus, enchantment: 'minecraft:fortune', formula: {type: ore_drops}}
                              - {type: explosion_decay}
                """, Map.of("correct_tools", List.of("#minecraft:pickaxes"), "required_break_power", "2"));
        assertFalse(result.partial());
        assertEquals(2, result.breakPower());
        assertEquals(List.of("#minecraft:pickaxes"), result.correctTools());
        assertEquals(Set.of(new HarvestRules.Drop("default:topaz_ore", 1, 1, "silk", "100%", false),
                new HarvestRules.Drop("default:topaz", 2, 2, "no_silk", "100%", true)), Set.copyOf(result.drops()));
    }

    @Test
    void shearsChangeTheResultAndSuppressTheIndependentExtraDrop() {
        var result = harvest("""
                pools:
                  - entries:
                      - type: alternatives
                        children:
                          - type: item
                            item: corndelight:wild_corn
                            condition: {type: match_item, item: 'minecraft:shears'}
                          - type: item
                            item: corndelight:corn_seeds
                            functions:
                              - type: apply_bonus
                                enchantment: fortune
                                formula: {type: binomial_with_bonus_count, extra: 0, probability: 1.0}
                  - conditions:
                      - {type: random, value: 0.2}
                      - {type: inverted, term: {type: match_item, id: 'minecraft:shears'}}
                    entries: [{type: item, item: 'corndelight:corn'}]
                  - entries: [{type: item, item: 'example:common'}]
                """, Map.of());
        assertFalse(result.partial());
        var pages = HarvestRules.pages(result.drops());
        assertEquals(Set.of("no_shears", "shears"), pages.keySet());
        assertEquals(List.of(new HarvestRules.Drop("corndelight:corn_seeds", 1, 1, "no_shears", "100%", true),
                new HarvestRules.Drop("corndelight:corn", 1, 1, "no_shears", "20%", false),
                new HarvestRules.Drop("example:common", 1, 1, "all", "100%", false)), pages.get("no_shears"));
        assertEquals(List.of("corndelight:wild_corn", "example:common"),
                pages.get("shears").stream().map(HarvestRules.Drop::item).toList());
    }

    @Test
    void leavesRetainFortuneChanceTableAndUnenchantedCountRange() {
        var result = harvest("""
                pools:
                  - entries:
                      - type: alternatives
                        children:
                          - type: item
                            item: example:leaves
                            condition:
                              type: any_of
                              terms:
                                - {type: match_item, id: 'minecraft:shears'}
                                - {type: enchantment, predicate: 'minecraft:silk_touch>=1'}
                          - type: item
                            item: example:sapling
                            condition: {type: table_bonus, enchantment: 'minecraft:fortune', chances: [0.05, 0.0625, 0.1]}
                            functions: [{type: set_count, count: {type: uniform, min: 1, max: 2}}]
                """, Map.of());
        assertFalse(result.partial());
        assertEquals(Set.of(new HarvestRules.Drop("example:leaves", 1, 1, "shears_or_silk", "100%", false),
                new HarvestRules.Drop("example:sapling", 1, 2, "ordinary", "5% / 6.25% / 10%", false)), Set.copyOf(result.drops()));
    }

    @Test
    void unknownConditionDoesNotExposeAnUnconditionalFallbackOrLoseAnotherPool() {
        var result = harvest("""
                pools:
                  - entries:
                      - type: alternatives
                        children:
                          - {type: item, item: 'example:secret', condition: {type: 'addon:lucky'}}
                          - {type: item, item: 'example:fallback'}
                  - entries: [{type: item, item: 'example:known'}]
                """, Map.of());
        assertTrue(result.partial());
        assertEquals(List.of(new HarvestRules.Drop("example:known", 1, 1, "all", "100%", false)), result.drops());
    }

    @Test
    void matchingOutcomesShareOnePageEvenIfDifferentBranchesProvideThem() {
        var result = harvest("""
                pools:
                  - entries:
                      - type: alternatives
                        children:
                          - {type: item, item: 'example:seed', condition: {type: match_item, item: shears}}
                          - {type: item, item: 'example:seed'}
                """, Map.of());
        assertEquals(Set.of("all"), HarvestRules.pages(result.drops()).keySet());
        assertEquals(1, HarvestRules.pages(result.drops()).get("all").size());
    }
}
