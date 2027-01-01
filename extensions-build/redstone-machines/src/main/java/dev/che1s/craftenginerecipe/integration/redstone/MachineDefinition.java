package dev.che1s.craftenginerecipe.integration.redstone;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.YamlTree;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

record MachineDefinition(String slug, LocalizedText names, String icon, String ui, List<RecipeItem> outputs) {
    private static final List<Integer> OUTPUT_SLOTS = List.of(6, 7, 15, 16);
    private static final NamespacedKey STATION_TAG = new NamespacedKey(RedstoneMachinesProvider.ID, "station");

    static List<MachineDefinition> load(Path file, MachineNames languages) {
        Object machines = YamlTree.read(file, RedstoneMachinesProvider.ID).get("machines");
        if (!(machines instanceof Map<?, ?>)) throw new IllegalArgumentException(file + ": expected machines mapping");
        var definitions = new ArrayList<MachineDefinition>();
        YamlTree.map(machines).forEach((slug, raw) -> {
            try {
                var fields = YamlTree.map(raw);
                Object enabled = fields.getOrDefault("enabled", true);
                if (!(enabled instanceof Boolean active)) throw new IllegalArgumentException("expected boolean enabled");
                if (!active) return;
                if (!slug.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("invalid machine id");
                var names = languages.resolve(slug, fields.get("name"));
                String icon = key(fields.getOrDefault("icon", "minecraft:white_stained_glass"), "icon");
                String ui = key(fields.get("ui"), "ui");
                if (!(fields.get("outputs") instanceof List<?> rows) || rows.isEmpty() || rows.size() > OUTPUT_SLOTS.size())
                    throw new IllegalArgumentException("expected one to four outputs");
                var outputs = new LinkedHashSet<RecipeItem>();
                for (Object row : rows) {
                    String item = requiredText(row, "output");
                    RecipeItem output = CerItemId.isAddress(item) ? CerItemId.parse(item) : RecipeItem.of(item);
                    if (!outputs.add(output)) throw new IllegalArgumentException("duplicate output " + item);
                }
                definitions.add(new MachineDefinition(slug, names, icon, ui, List.copyOf(outputs)));
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException(file + ": machines." + slug + ": " + error.getMessage(), error);
            }
        });
        return List.copyOf(definitions);
    }

    private static String requiredText(Object value, String label) {
        if (value instanceof String text && !text.isBlank()) return text.strip();
        throw new IllegalArgumentException("expected nonempty " + label);
    }

    private static String key(Object value, String label) {
        String text = requiredText(value, label);
        if (!text.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("expected a namespaced " + label + " id, got " + text);
        return text;
    }

    private String id() {
        return RedstoneMachinesProvider.ID + ":" + slug;
    }

    RecipeItem stationIcon() {
        ItemStack stack;
        if (icon.startsWith("minecraft:")) {
            Material material = Material.matchMaterial(icon);
            if (material == null || !material.isItem() || material.isAir())
                throw new IllegalArgumentException("Unknown item for machines." + slug + ".icon: " + icon);
            stack = new ItemStack(material);
        } else {
            var customItem = CraftEngineItems.byId(icon);
            if (customItem == null)
                throw new IllegalArgumentException("Unknown CraftEngine item for machines." + slug + ".icon: " + icon);
            stack = customItem.buildBukkitItem();
        }
        // The machine has its own identity even when several machines share one display material.
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(STATION_TAG, PersistentDataType.STRING, slug));
        return new RecipeItem(RedstoneMachinesProvider.ID, id(), stack, names.resolve("zh_CN"), null, names.translations());
    }

    DisplayRecipe recipe(RecipeItem stationIcon) {
        var station = new RecipeWorkstation(id(), stationIcon, names.resolve("zh_CN"), names);
        String prefix = "<#ffffff><shift:-8><image:" + ui + "><shift:-168><#000000><bold>";
        var titles = new LinkedHashMap<String, String>();
        names.translations().forEach((locale, name) -> titles.put(locale, prefix + name + "</bold>"));
        var title = LocalizedText.of(titles);
        var layout = new RecipeLayout(6, title.resolve("zh_CN"), -1, -1, -1, -1, -1,
                List.of(), false, null, title);
        var results = new ArrayList<RecipeResult>();
        for (int i = 0; i < outputs.size(); i++) {
            results.add(new RecipeResult(outputs.get(i), 1, OUTPUT_SLOTS.get(i), null));
        }
        return new DisplayRecipe(id() + "/production", station, layout, List.of(), results, List.of(), null, null);
    }
}
