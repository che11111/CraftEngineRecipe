package dev.che1s.craftenginerecipe.integration.craftengine;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.TreeGrowthRecipe;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import net.momirealms.craftengine.bukkit.block.behavior.BushBlockBehavior;
import net.momirealms.craftengine.bukkit.block.behavior.SaplingBlockBehavior;
import net.momirealms.craftengine.bukkit.util.BlockStateUtils;
import net.momirealms.craftengine.core.block.BlockDefinition;
import net.momirealms.craftengine.core.item.behavior.BlockItem;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;

final class CraftEngineTrees {
    private final Map<Key, BlockDefinition> blocks = CraftEngineBlocks.loadedBlocks();
    private final Map<String, String> items = new HashMap<>();
    private final Map<String, String> stateOwners = new HashMap<>();

    private CraftEngineTrees() {
        var registered = CraftEngine.instance().itemManager().loadedItems();
        for (BlockDefinition block : blocks.values()) {
            String id = block.id().asString();
            Key item = block.defaultState().settings().itemId();
            if (item != null && (registered.containsKey(item) || vanillaItem(item.asString()))) {
                items.put(id, item.asString());
            }
            // The feature codec writes CE's internal per-state registry IDs, e.g. craftengine:... .
            for (var state : block.variantProvider().states()) {
                String internal = BlockStateUtils.getBlockOwnerIdFromState(state.customBlockState().minecraftState()).asString();
                stateOwners.put(internal, id);
            }
        }
        registered.values().stream().sorted(Comparator.comparing(item -> item.id().asString())).forEach(item ->
                item.behavior().let(BlockItem.class, behavior ->
                        items.putIfAbsent(behavior.block().asString(), item.id().asString())));
    }

    static List<DisplayRecipe> capture(SourceContext context) {
        List<DisplayRecipe> result = new ArrayList<>();
        var saplings = CraftEngineBlocks.loadedBlocks().values().stream()
                .filter(block -> block.defaultState().behavior().getFirst(SaplingBlockBehavior.class) != null)
                .sorted(Comparator.comparing(block -> block.id().asString())).toList();
        if (saplings.isEmpty()) return result;
        CraftEngineTrees trees = new CraftEngineTrees();
        for (var block : saplings) {
            try {
                trees.addPages(context, block, result);
            } catch (ReflectiveOperationException | RuntimeException ex) {
                context.logger().log(Level.WARNING, "Cannot export CraftEngine tree " + block.id(), ex);
            }
        }
        return result;
    }

    private void addPages(SourceContext context, BlockDefinition block, List<DisplayRecipe> recipes) throws ReflectiveOperationException {
        var behavior = block.defaultState().behavior();
        var sapling = behavior.getFirst(SaplingBlockBehavior.class);
        if (sapling.feature == null) {
            context.logger().warning("No declared tree providers for structure " + sapling.structure + " on sapling " + block.id());
            return;
        }
        String input = items.get(block.id().asString());
        if (input == null) {
            context.logger().warning("No sapling item for CraftEngine tree " + block.id());
            return;
        }
        var products = new LinkedHashSet<RecipeItem>();
        for (String state : TreeFeatureProducts.read(LoadedTreeFeature.read(sapling.feature), LoadedTreeFeature::provider)) {
            String owner = stateOwners.getOrDefault(state, state);
            String item = items.getOrDefault(owner, vanillaItem(owner) ? owner : null);
            if (item == null) {
                context.logger().warning("No item for tree output " + owner + " on sapling " + block.id());
            } else {
                products.add(RecipeItem.of(item));
            }
        }
        if (products.isEmpty()) {
            context.logger().warning("No tree outputs for feature " + sapling.feature + " on sapling " + block.id());
            return;
        }
        var soils = soils(block, behavior.getFirst(BushBlockBehavior.class));
        DecimalFormat percent = new DecimalFormat("0.##%", DecimalFormatSymbols.getInstance(Locale.ROOT));
        var notes = List.of(context.text("cultivation").deferred("tree.ce_growth",
                "Light above the sapling: {min}–{max}. Chance to advance per random tick: {tick}. Bone meal: {meal}.",
                "min", sapling.lightRequirement, "max", sapling.maxLightRequirement, "tick", percent.format(sapling.growSpeed),
                "meal", percent.format(sapling.boneMealSuccessChance)));
        String id = "craftengine_cultivation:tree/" + block.id().namespace() + "/" + block.id().value();
        List<RecipeItem> outputs = List.copyOf(products);
        for (int start = 0; start < outputs.size(); start += 4) {
            String page = start == 0 ? id : id + "/page_" + (start / 4 + 1);
            recipes.add(TreeGrowthRecipe.create(context, page, RecipeItem.of(input), 1, soils,
                    outputs.subList(start, Math.min(start + 4, outputs.size())), notes));
        }
    }

    private List<RecipeItem> soils(BlockDefinition sapling, BushBlockBehavior bush) throws ReflectiveOperationException {
        if (bush == null) return List.of();
        Set<Object> explicit = bush.blockStatesCanSurviveOn.get();
        var tags = new ArrayList<Key>();
        Set<Material> taggedMaterials = new HashSet<>();
        for (Object tag : bush.tagsCanSurviveOn) {
            String name = tag.getClass().getMethod("location").invoke(tag).toString();
            tags.add(Key.of(name));
            var bukkitTag = Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.fromString(name), Material.class);
            if (bukkitTag != null) taggedMaterials.addAll(bukkitTag.getValues());
        }
        var choices = new TreeSet<String>();
        for (Material material : Material.values()) {
            if (material.isLegacy() || !material.isBlock() || !material.isItem() || material.isAir()) continue;
            boolean matchedTag = taggedMaterials.contains(material);
            if (matchedTag) {
                if (!bush.blacklistMode) choices.add(material.getKey().toString());
            } else if (BlockStateUtils.getPossibleBlockStates(Key.of(material.getKey().toString())).stream()
                    .anyMatch(state -> explicit.contains(state) != bush.blacklistMode)) {
                choices.add(material.getKey().toString());
            }
        }
        for (BlockDefinition block : blocks.values()) {
            String item = items.get(block.id().asString());
            if (item == null || block == sapling) continue;
            boolean canPlant = block.variantProvider().states().stream().anyMatch(state -> {
                var substrate = state.customBlockState();
                boolean listed = explicit.contains(substrate.minecraftState()) || tags.stream()
                        .anyMatch(tag -> BlockStateUtils.isTag(substrate.minecraftState(), tag));
                return listed != bush.blacklistMode;
            });
            if (canPlant) choices.add(item);
        }
        return choices.stream().map(RecipeItem::of).toList();
    }

    private static boolean vanillaItem(String id) {
        if (!id.startsWith("minecraft:")) return false;
        Material material = Material.matchMaterial(id);
        return material != null && material.isItem() && !material.isAir();
    }
}
