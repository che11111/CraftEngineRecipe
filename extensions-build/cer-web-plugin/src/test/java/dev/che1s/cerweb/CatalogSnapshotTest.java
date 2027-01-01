package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CatalogSnapshotTest {
    @Test
    void preservesConfiguredStationOrderAfterPublishingTheSnapshot() {
        var stations = new LinkedHashMap<String, Catalog.Station>();
        stations.put("second", new Catalog.Station("second", "b", 1));
        stations.put("first", new Catalog.Station("first", "a", 2));

        var snapshot = new CatalogSnapshot(
                stations, Map.of(), Map.of(), List.of(), List.of(), List.of("en_US"), Map.of());

        assertEquals(List.of("second", "first"), List.copyOf(snapshot.stations().keySet()));
    }
}
