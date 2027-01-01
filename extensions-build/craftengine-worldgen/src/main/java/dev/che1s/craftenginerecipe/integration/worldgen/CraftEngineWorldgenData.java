package dev.che1s.craftenginerecipe.integration.worldgen;

import net.momirealms.craftengine.bukkit.world.BukkitWorldManager;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.item.ItemDefinition;
import net.momirealms.craftengine.core.item.behavior.BlockItem;
import net.momirealms.craftengine.core.pack.AbstractPackManager;
import net.momirealms.craftengine.core.pack.CachedConfigFile;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.plugin.config.ConfigValue;
import net.momirealms.craftengine.core.plugin.config.IdConfigParser;
import net.momirealms.craftengine.core.plugin.config.template.TemplateManager;
import net.momirealms.craftengine.core.registry.BuiltInRegistries;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static dev.che1s.craftenginerecipe.api.extension.YamlTree.map;

public final class CraftEngineWorldgenData {
    private CraftEngineWorldgenData() {}

    public static WorldgenData load() {
        BukkitWorldManager world = BukkitWorldManager.instance();
        if (!world.hasCustomFeatures()) {
            return new WorldgenData(List.of(), Map.of(), Map.of());
        }
        // CE 的公开查询接口返回原版或数据包中的地物。
        var engine = CraftEngine.instance();
        Map<?, ?> files = runtimeMap(AbstractPackManager.class, engine.packManager(), "cachedConfigFiles");
        Map<?, ?> placed = runtimeMap(BukkitWorldManager.class, world, "placedFeatures");
        Map<?, ?> configured = runtimeMap(BukkitWorldManager.class, world, "configuredFeatures");
        LoadedSections placedSections = new LoadedSections("placed_feature", files);
        LoadedSections configuredSections = new LoadedSections("configured_feature", files);
        LoadedSections blockSections = new LoadedSections("block", files);
        LoadedSections itemSections = new LoadedSections("item", files);
        LoadedSections lootSections = new LoadedSections("loot", files);

        List<WorldgenData.Feature> entries = new ArrayList<>();
        for (Object key : placed.keySet()) {
            Key id = (Key) key;
            entries.addAll(PlacedFeatureReader.read(id.asString(), placedSections.get(id), name -> {
                Key reference = Key.of(name);
                return configured.containsKey(reference) ? configuredSections.get(reference) : Map.of();
            }));
        }
        entries.removeIf(entry -> engine.blockManager().blockById(Key.of(entry.blockId())).isEmpty());
        entries.sort(Comparator.comparing(WorldgenData.Feature::id).thenComparing(WorldgenData.Feature::blockId));

        Map<String, Map<String, Object>> blocks = new TreeMap<>();
        Map<String, String> icons = new HashMap<>();
        Map<Key, ItemDefinition> items = engine.itemManager().loadedItems();
        for (String blockId : entries.stream().map(WorldgenData.Feature::blockId).distinct().toList()) {
            Key id = Key.of(blockId);
            BlockDefinition block = engine.blockManager().blockById(id).orElseThrow();
            Map<String, Object> section = blockSections.get(id);
            if (section.isEmpty() && items.containsKey(id)) {
                // block_item 可以直接内嵌完整的方块定义，也可以在 blocks 节点中单独定义。
                section = inlineBlock(itemSections.get(id));
            }
            // 战利品表无效时，CE 仍会注册该方块。
            if (block.loot() == null && section.containsKey("loot")) {
                section = new HashMap<>(section);
                section.remove("loot");
            } else if (section.get("loot") instanceof String reference) {
                Key lootId = Key.of(reference);
                section = new HashMap<>(section);
                section.put("loot", engine.lootManager().getLoot(lootId).isPresent()
                        ? lootSections.get(lootId) : Map.of());
            }
            blocks.put(blockId, section);
            Key icon = block.defaultState().settings().itemId();
            if (icon != null && (items.containsKey(icon) || vanillaItem(icon))) {
                icons.put(blockId, icon.asString());
            }
        }
        if (!icons.keySet().containsAll(blocks.keySet())) {
            items.values().stream().sorted(Comparator.comparing(item -> item.id().asString())).forEach(item ->
                    item.behavior().let(BlockItem.class, behavior -> {
                        String block = behavior.block().asString();
                        if (blocks.containsKey(block)) icons.putIfAbsent(block, item.id().asString());
                    }));
        }
        return new WorldgenData(List.copyOf(entries), Map.copyOf(blocks), Map.copyOf(icons));
    }

    private static boolean vanillaItem(Key id) {
        if (!id.namespace().equals("minecraft")) return false;
        Material material = Material.matchMaterial(id.asString());
        return material != null && material.isItem() && !material.isAir();
    }

    private static Map<String, Object> inlineBlock(Map<String, Object> item) {
        Object raw = item.containsKey("behaviors") ? item.get("behaviors") : item.get("behavior");
        List<?> behaviors = raw instanceof List<?> list ? list : raw == null ? List.of() : List.of(raw);
        for (Object behavior : behaviors) {
            var section = map(behavior);
            if (section.get("block") instanceof Map<?, ?> block) return map(block);
        }
        return Map.of();
    }

    private static Map<?, ?> runtimeMap(Class<?> owner, Object instance, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return (Map<?, ?>) field.get(instance);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot read CraftEngine's loaded " + name, error);
        }
    }

    private static final class LoadedSections {
        private final IdConfigParser parser;
        private final Set<String> sections;
        private final Map<?, ?> files;
        private final Map<Key, Map<String, Object>> expanded = new HashMap<>();

        LoadedSections(String type, Map<?, ?> files) {
            parser = (IdConfigParser) BuiltInRegistries.CONFIG_PARSER.getValue(Key.ce(type));
            sections = Set.of(parser.sectionId());
            this.files = files;
        }

        Map<String, Object> get(Key id) {
            return expanded.computeIfAbsent(id, this::expand);
        }

        private Map<String, Object> expand(Key id) {
            Path path = parser.pathById(id);
            if (path == null || !(files.get(path) instanceof CachedConfigFile file)) return Map.of();
            for (var top : file.config().entrySet()) {
                String type = top.getKey().split("#", 2)[0];
                if (!sections.contains(type) || !(top.getValue() instanceof Map<?, ?> definitions)) continue;
                Object value = definitions.get(id.asString());
                if (value == null && file.pack().namespace().equals(id.namespace())) value = definitions.get(id.value());
                if (value == null) continue;
                Object result = TemplateManager.INSTANCE.applyTemplates(id, ConfigValue.of(top.getKey() + "." + id, value));
                Map<String, Object> section = map(result);
                return "false".equalsIgnoreCase(String.valueOf(section.get("enable"))) ? Map.of() : section;
            }
            return Map.of();
        }
    }
}
