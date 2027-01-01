package dev.che1s.craftenginerecipe.integration.worldgen;

import net.momirealms.craftengine.core.item.ItemManager;
import net.momirealms.craftengine.core.item.VanillaBreakPowers;
import net.momirealms.craftengine.core.util.Key;

import org.bukkit.Material;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** 每次采集数据时解析一次服务器当前的物品标签和挖掘能力覆盖值。 */
final class WorldgenTools {
    private record Requirement(List<String> tools, int power) {}
    private final ItemManager items;
    private final Map<Requirement, List<String>> cache = new HashMap<>();

    WorldgenTools(ItemManager items) { this.items = items; }

    List<String> resolve(List<String> tools, Integer power) {
        return cache.computeIfAbsent(new Requirement(tools, power == null ? 0 : power), this::candidates);
    }

    private List<String> candidates(Requirement requirement) {
        var keys = new LinkedHashSet<Key>();
        if (requirement.tools().isEmpty() && requirement.power() > 0) {
            keys.addAll(items.loadedItems().keySet());
            for (Material material : Material.values()) {
                if (!material.isLegacy() && material.isItem() && !material.isAir()) {
                    keys.add(Key.of(material.getKey().toString()));
                }
            }
        }
        for (String entry : requirement.tools()) {
            if (entry.startsWith("#")) {
                items.itemIdsByTag(Key.of(entry.substring(1))).forEach(item -> keys.add(item.key()));
            } else {
                var key = Key.of(entry);
                if (items.getBuildableItem(key).isPresent()) keys.add(key);
            }
        }
        return keys.stream().filter(key -> power(key) >= requirement.power())
                .sorted(Comparator.comparingInt(this::power).thenComparing(Key::toString))
                .map(Key::toString).toList();
    }

    private int power(Key id) {
        var definition = items.getItemDefinition(id);
        if (definition.isEmpty()) return VanillaBreakPowers.breakPower(id);
        int configured = definition.get().settings().breakPower();
        return configured >= 0 ? configured : VanillaBreakPowers.breakPower(definition.get().material());
    }
}
