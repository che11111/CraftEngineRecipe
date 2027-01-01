package dev.che1s.craftenginerecipe.debug;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DiagnosticsTest {
    @Test void recognizesAliasesWithoutMaskingBrokenCatalogLinks() {
        var base = ExternalRecipeSnapshot.EMPTY;
        Key item = Key.of("minecraft:diamond");
        Key alias = Key.of("example:diamond");
        Key missing = Key.of("example:missing");
        var snapshot = new ExternalRecipeSnapshot(Map.of(item, RecipeItem.of(item.toString())),
                base.results(), base.usages(), base.stations(), base.workstations(), base.entries(),
                base.search(), base.identities(), Map.of(alias, item));
        assertEquals(0, DebugService.missingCatalogKeys(snapshot, Set.of(item, alias)));
        assertEquals(1, DebugService.missingCatalogKeys(snapshot, Set.of(alias, missing)));
    }

    @Test void aggregatesConcurrentWorkWithBoundedMetrics() throws Exception {
        Diagnostics diagnostics = new Diagnostics();
        try (var workers = Executors.newFixedThreadPool(4)) {
            var tasks = IntStream.range(0, 4).mapToObj(index -> workers.submit(() -> {
                for (int i = 0; i < 1_000; ++i) {
                    diagnostics.record(Diagnostics.Operation.RECIPE_QUERY, 2_000_000);
                    diagnostics.increment(Diagnostics.Counter.MENU_CLICKS);
                }
            })).toList();
            for (var task : tasks) task.get();
        }
        var snapshot = diagnostics.snapshot();
        var timing = snapshot.timings().getFirst();
        assertEquals(4_000, timing.count());
        assertEquals(8_000, timing.totalMillis());
        assertEquals(2, timing.averageMillis());
        assertEquals(2, timing.maximumMillis());
        assertEquals(4_000, snapshot.counters().get(Diagnostics.Counter.MENU_CLICKS));
        assertEquals(Diagnostics.Counter.values().length, snapshot.counters().size());
        assertEquals(2, snapshot.recent().size());
        assertEquals(1, snapshot.recent().getFirst().windowMinutes());
        assertEquals(4_000, snapshot.recent().getFirst().stats().samples());
        assertEquals(2, snapshot.recent().getFirst().stats().p95Millis());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.timings().clear());
    }

    @Test void resettingDoesNotLetInflightScopesPolluteNewGeneration() {
        Diagnostics diagnostics = new Diagnostics();
        var oldScope = diagnostics.measure(Diagnostics.Operation.RECIPE_OPEN);
        diagnostics.increment(Diagnostics.Counter.CLICK_THROTTLED);
        diagnostics.reset();
        oldScope.close();
        assertTrue(diagnostics.snapshot().timings().isEmpty());
        assertEquals(0, diagnostics.snapshot().counters().get(Diagnostics.Counter.CLICK_THROTTLED));
        var current = diagnostics.measure(Diagnostics.Operation.BROWSER_OPEN);
        current.close();
        current.close();
        assertEquals(1, diagnostics.snapshot().timings().getFirst().count());
    }

    @Test void negativeRecordedDurationsDoNotBreakAggregateStatistics() {
        Diagnostics diagnostics = new Diagnostics();
        diagnostics.record(Diagnostics.Operation.HOTKEY, -1);
        assertEquals(0, diagnostics.snapshot().timings().getFirst().totalNanos());
        assertEquals(0, diagnostics.snapshot().timings().getFirst().maxNanos());
    }

    @Test void recentPercentilesAreCalculatedFromBoundedSamples() {
        Diagnostics diagnostics = new Diagnostics();
        for (int value = 1; value <= 100; value++) {
            diagnostics.record(Diagnostics.Operation.RECIPE_OPEN, value * 1_000_000L);
        }
        var recent = diagnostics.snapshot().recent().getFirst().stats();
        assertEquals(100, recent.samples());
        assertEquals(50, recent.p50Millis());
        assertEquals(95, recent.p95Millis());
        assertEquals(99, recent.p99Millis());
        assertEquals(100, recent.maximumMillis());
    }
}
