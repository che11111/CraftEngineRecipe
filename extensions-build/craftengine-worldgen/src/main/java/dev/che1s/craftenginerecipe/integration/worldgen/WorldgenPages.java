package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.HarvestRules;
import dev.che1s.craftenginerecipe.api.extension.SourceText;

import java.util.ArrayList;
import java.util.List;

final class WorldgenPages {
    private static final String SHEARS = "minecraft:shears";

    static void add(List<DisplayRecipe> recipes, String prefix, RecipeWorkstation station, String title,
                    WorldgenData.Feature feature, String item, HarvestRules.Harvest harvest,
                    List<String> available, SourceText text) {
        var location = location(feature, text);
        for (var page : HarvestRules.pages(harvest.drops()).entrySet()) {
            var drops = page.getValue();
            if (drops.isEmpty() && item == null) continue;
            var info = new ArrayList<>(location);
            String method = page.getKey();
            String methodName = text.deferred("method." + method, method);
            info.add(methodName);
            if (harvest.partial()) info.add(text.deferred("lore.partial", "Additional drop rules apply."));
            var inputs = new ArrayList<RecipeIngredient>();
            var tool = tool(available, harvest, method, methodName, text);
            if (tool == null) continue;
            inputs.add(tool);
            var blockIcon = item == null ? RecipeItem.of("minecraft:map").withLore(List.of(feature.blockId())) : RecipeItem.of(item);
            if (!drops.isEmpty()) {
                var role = item == null ? RecipeIngredient.Role.INFO : RecipeIngredient.Role.INGREDIENT;
                inputs.add(new RecipeIngredient(List.of(blockIcon), 1, WorldgenChest.BLOCK_SLOT, role));
            }
            String id = prefix + path(feature.id()) + "/" + path(feature.blockId()) + "/" + method;
            if (drops.isEmpty()) {
                // 上方槽位表示自然生成的方块，所有掉落物槽位留空。
                String note = text.deferred("lore.unlisted", "No harvest drops to display.");
                info.add(note);
                recipes.add(new DisplayRecipe(id, station, WorldgenChest.layout(title), inputs,
                        List.of(new RecipeResult(blockIcon, 1, WorldgenChest.BLOCK_SLOT, note)), info, null, null));
            }
            for (int start = 0; start < drops.size(); start += WorldgenChest.DROP_SLOTS.size()) {
                var results = new ArrayList<RecipeResult>();
                for (var drop : drops.subList(start, Math.min(drops.size(), start + WorldgenChest.DROP_SLOTS.size()))) {
                    int slot = WorldgenChest.DROP_SLOTS.get(results.size());
                    results.add(result(drop, slot, text));
                }
                String pageId = start == 0 ? id : id + "/" + (start / WorldgenChest.DROP_SLOTS.size() + 1);
                recipes.add(new DisplayRecipe(pageId, station, WorldgenChest.layout(title), inputs, results, info, null, null));
            }
        }
    }

    static String path(String key) {
        return key.replace(".", "..").replace("/", ".s").replace(':', '/');
    }

    private static RecipeIngredient tool(List<String> available, HarvestRules.Harvest harvest,
                                         String method, String methodName, SourceText text) {
        boolean shearsOnly = method.equals("shears") || method.equals("shears_and_silk") || method.equals("shears_without_silk");
        boolean excludeShears = method.equals("no_shears") || method.equals("ordinary") || method.equals("silk_without_shears");
        var options = available.stream().filter(id -> !excludeShears || !id.equals(SHEARS)).toList();
        boolean restricted = !harvest.correctTools().isEmpty() || harvest.breakPower() != null && harvest.breakPower() > 0;
        if (shearsOnly) {
            if (restricted && !available.contains(SHEARS)) return null;
            options = List.of(SHEARS);
        } else if (method.equals("shears_or_silk") && !restricted) {
            options = List.of(SHEARS);
        }
        if (excludeShears && !available.isEmpty() && options.isEmpty()) return null;
        var lore = new ArrayList<String>();
        lore.add(methodName);
        if (harvest.breakPower() != null && harvest.breakPower() > 0) {
            lore.add(text.deferred("lore.power", "Minimum mining power: {n}", "n", harvest.breakPower()));
        }
        if (options.isEmpty()) {
            if (!harvest.correctTools().isEmpty()) lore.add(String.join(", ", harvest.correctTools()));
            if (!restricted) lore.add(text.deferred("lore.tool_unspecified", "No specific tool required."));
            boolean silkRequired = method.equals("silk") || method.equals("silk_without_shears");
            var hint = RecipeItem.of(silkRequired
                    ? "minecraft:enchanted_book" : "minecraft:book").withLore(lore);
            return new RecipeIngredient(List.of(hint), 1, WorldgenChest.TOOL_SLOT, RecipeIngredient.Role.INFO);
        }
        var choices = options.stream().map(id -> RecipeItem.of(id).withLore(lore)).toList();
        return new RecipeIngredient(choices, 1, WorldgenChest.TOOL_SLOT, RecipeIngredient.Role.TOOL);
    }

    private static RecipeResult result(HarvestRules.Drop drop, int slot, SourceText text) {
        var details = new ArrayList<String>();
        if (drop.min() != drop.max()) details.add(text.deferred("lore.amount", "Base quantity: {min}–{max}",
                "min", drop.min(), "max", drop.max()));
        if (!drop.chance().equals("100%")) {
            details.add(drop.chance().contains("/")
                    ? text.deferred("lore.fortune_chance", "Chance (Fortune 0, I, …): {chance}", "chance", drop.chance())
                    : text.deferred("lore.chance", "Drop chance: {chance}", "chance", drop.chance()));
        }
        if (drop.fortune()) details.add(text.deferred("lore.fortune", "Fortune can increase the yield."));
        var item = RecipeItem.of(drop.item());
        return new RecipeResult(details.isEmpty() ? item : item.withLore(details), drop.min(), slot, null);
    }

    private static List<String> location(WorldgenData.Feature feature, SourceText text) {
        var lines = new ArrayList<String>();
        String kind = switch (feature.type()) {
            case "minecraft:ore", "minecraft:scattered_ore" -> text.deferred("kind.ore", "Ore vein");
            case "minecraft:simple_block" -> text.deferred("kind.simple_block", "Single block");
            case "minecraft:flower", "minecraft:random_patch", "minecraft:no_bonemeal_flower" -> text.deferred("kind.random_patch", "Patch");
            default -> feature.type();
        };
        lines.add(text.deferred("lore.kind", "Generation: {value}", "value", kind));
        addLocations(lines, feature.worlds(), "world", "World: {value}", text);
        addLocations(lines, feature.dimensions(), "dimension", "Dimension: {value}", text);
        addLocations(lines, feature.biomes(), "biome", "Biome: {value}", text);
        if (feature.height() != null) {
            String height = switch (feature.height()) {
                case "MOTION_BLOCKING", "MOTION_BLOCKING_NO_LEAVES", "WORLD_SURFACE_WG", "WORLD_SURFACE" -> text.deferred("lore.surface", "Surface");
                case "OCEAN_FLOOR_WG", "OCEAN_FLOOR" -> text.deferred("lore.ocean_floor", "Ocean floor");
                default -> feature.height();
            };
            lines.add(text.deferred("lore.height", "Starting height: {value}", "value", height));
        }
        if (feature.attempts() != null) {
            lines.add(feature.rarity() == null
                    ? text.deferred("lore.chunk_attempts", "Placement attempts per chunk: {n}", "n", feature.attempts())
                    : text.deferred("lore.attempts", "Placement attempts: {n}", "n", feature.attempts()));
        }
        if (feature.rarity() != null) lines.add(text.deferred("lore.rarity", "Placement chance: 1 in {n}", "n", feature.rarity()));
        if (feature.veinSize() != null) lines.add(text.deferred("lore.size", "Vein size setting: {n}", "n", feature.veinSize()));
        addLocations(lines, feature.substrates(), "substrate", "Placement blocks: {value}", text);
        lines.add(text.deferred("lore.feature", "Feature: {id}", "id", feature.id()));
        return lines;
    }

    private static void addLocations(List<String> lines, List<String> ids, String key, String fallback, SourceText text) {
        for (int start = 0; start < ids.size(); start += 3) {
            String value = String.join(", ", ids.subList(start, Math.min(start + 3, ids.size())).stream()
                    .map(id -> locationName(key, id, text)).toList());
            lines.add(text.deferred("lore." + key, fallback, "value", value));
        }
    }

    private static String locationName(String key, String id, SourceText text) {
        if (key.equals("dimension") && List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end").contains(id)) {
            return text.deferred("dimension." + id.substring(10), id);
        }
        if (key.equals("biome") && id.matches("minecraft:[a-z0-9_]+")) return "<lang:biome.minecraft." + id.substring(10) + ">";
        if (key.equals("substrate") && id.matches("minecraft:[a-z0-9_]+")) return "<lang:block.minecraft." + id.substring(10) + ">";
        return id;
    }
}
