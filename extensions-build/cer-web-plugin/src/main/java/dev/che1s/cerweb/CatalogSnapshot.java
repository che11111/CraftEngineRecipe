package dev.che1s.cerweb;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 从全局线程采集完成后发布的不可变目录快照。
 *
 * <p>静态站点生成、资源读取和序列化只读取此对象，不再访问 CraftEngine
 * 的实时管理器或 Bukkit 物品对象。</p>
 */
record CatalogSnapshot(
        Map<String, Catalog.Station> stations,
        Map<String, Map<String, String>> stationLabels,
        Map<String, Map<String, String>> folderLabels,
        List<Catalog.Item> items,
        List<Catalog.Recipe> recipes,
        List<String> locales,
        Map<String, String> itemAliases) {

    CatalogSnapshot {
        stations = immutableMap(stations);
        stationLabels = immutableNestedMap(stationLabels);
        folderLabels = immutableNestedMap(folderLabels);
        items = List.copyOf(items);
        recipes = List.copyOf(recipes);
        locales = List.copyOf(locales);
        itemAliases = immutableMap(itemAliases);
    }

    private static <K, V> Map<K, V> immutableMap(Map<K, V> values) {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    private static Map<String, Map<String, String>> immutableNestedMap(
            Map<String, Map<String, String>> values) {
        Map<String, Map<String, String>> copy = new LinkedHashMap<>();
        values.forEach((key, nested) -> copy.put(key, immutableMap(nested)));
        return immutableMap(copy);
    }
}
