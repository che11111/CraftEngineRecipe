package dev.che1s.craftenginerecipe.recipe;

import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;

import dev.che1s.craftenginerecipe.search.RankedMatches;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SearchIndexTest {
    @Test
    void searchesChineseNamesAndEnglishIdWords() {
        Key wheat = Key.of("minecraft:wheat");
        Key sword = Key.of("minecraft:wooden_sword");
        SearchIndex index = SearchIndex.fromNames(Map.of(
                wheat, "小麦",
                sword, "wooden_sword"));

        assertEquals(List.of(wheat), index.search("小麦", 10));
        assertEquals(List.of(sword), index.search("wooden sword", 10));
    }
    @Test
    void exactNamespacedIdWinsOverAnEarlierMatchingPath() {
        LinkedHashMap<Key, String> names = new LinkedHashMap<>();
        names.put(Key.of("minecraft:stone"), "Stone");
        names.put(Key.of("demo:stone"), "Custom Stone");
        SearchIndex index = SearchIndex.fromNames(names);
        assertEquals(List.of(Key.of("demo:stone")), index.search("demo:stone", 1));
    }

    @Test
    void mergesRanksAcrossCatalogsBeforeTruncationAndKeepsOneBestMatchPerItem() {
        LinkedHashMap<Key, String> nativeNames = new LinkedHashMap<>();
        nativeNames.put(Key.of("demo:wooden_fragment"), "Wooden Fragment");
        nativeNames.put(Key.of("demo:wooden_dust"), "Wooden Dust");
        SearchIndex nativeIndex = SearchIndex.fromNames(nativeNames);
        SearchIndex externalIndex = SearchIndex.fromNames(Map.of(Key.of("audit:wood"), "Wood"));
        RankedMatches matches = new RankedMatches(2);
        nativeIndex.searchInto("wood", matches, id -> true);
        externalIndex.searchInto("wood", matches, id -> true);
        assertEquals(List.of(Key.of("audit:wood"), Key.of("demo:wooden_fragment")), matches.result());

        RankedMatches duplicates = new RankedMatches(2);
        Key first = Key.of("demo:first"), second = Key.of("demo:second"), third = Key.of("demo:third");
        duplicates.add(4, first);
        duplicates.add(4, second);
        duplicates.add(0, first);
        duplicates.add(0, first);
        duplicates.add(3, third);
        assertEquals(List.of(first, third), duplicates.result());
    }

}
