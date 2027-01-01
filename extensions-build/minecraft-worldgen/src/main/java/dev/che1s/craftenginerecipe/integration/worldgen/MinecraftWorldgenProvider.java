package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.HarvestRules;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

public final class MinecraftWorldgenProvider implements RecipeSourceProvider {
    static final String ID = "minecraft_worldgen";
    static final String STATION = ID + ":natural_generation";
    @Override public String id() { return ID; }
    @Override public String displayName() { return "Minecraft World Generation"; }
    @Override public String defaultMode() { return "enabled"; }
    @Override public RecipeSource create(SourceContext context) { return new Source(context); }
    @Override public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        return WorldgenChest.present(recipe, ID, "cer_minecraft_worldgen_gui:recipe_world");
    }

    private record Source(SourceContext context) implements RecipeSource {
        @Override public String id() { return ID; }
        @Override public boolean ready() { return !Bukkit.getWorlds().isEmpty(); }
        @Override public long revision() { return 0L; }

        @Override public List<DisplayRecipe> capture() {
            var recipes = new ArrayList<DisplayRecipe>();
            var text = context.text(ID);
            String title = text.deferred("station.natural_generation", "Minecraft World Generation");
            var station = new RecipeWorkstation(STATION, RecipeItem.of("minecraft:grass_block"), title);
            for (World world : Bukkit.getWorlds()) {
                if (world.getGenerator() != null) {
                    context.logger().info("Skipping custom chunk generator in " + world.getName());
                    continue;
                }
                try {
                    var data = new LoadedGeneration(world);
                    var loot = new VanillaLoot(id -> data.document("predicate", id));
                    var harvests = new HashMap<Material, HarvestRules.Harvest>();
                    String prefix = ID + ":" + WorldgenPages.path(world.getKey().toString()) + "/";
                    for (var placed : data.placements().entrySet()) {
                        var json = data.placed(placed.getValue().value());
                        var output = VanillaFeatures.outputs(json, data::resolve);
                        if (output == null) continue;
                        var placement = VanillaFeatures.placement(VanillaFeatures.object(json), world.getMinHeight(), world.getMaxHeight());
                        for (var entry : output.blocks().entrySet()) {
                            String block = entry.getKey();
                            Material material = Material.matchMaterial(block);
                            if (material == null || !material.isBlock() || material.isAir()) continue;
                            var harvest = harvests.get(material);
                            if (harvest == null) {
                                harvest = loot.read(data.loot(material), correctTools(material));
                                harvests.put(material, harvest);
                            }
                            var feature = new WorldgenData.Feature(placed.getKey(), block, output.kind(), List.of(world.getName()),
                                    List.of(world.getKey().toString()), List.copyOf(placed.getValue().biomes()), placement.height(),
                                    placement.count(), placement.rarity(), output.size(), List.copyOf(entry.getValue()));
                            WorldgenPages.add(recipes, prefix, station, title, feature, material.isItem() ? block : null,
                                    harvest, harvest.correctTools(), text);
                        }
                    }
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException("Cannot read Minecraft worldgen for " + world.getName(), ex);
                }
            }
            return recipes.stream().sorted(Comparator.comparing(DisplayRecipe::id)).toList();
        }
    }

    private static List<String> correctTools(Material material) {
        var state = material.createBlockData();
        if (!state.requiresCorrectToolForDrops()) return List.of();
        var tools = new ArrayList<String>();
        for (Material candidate : Material.values()) {
            if (candidate.isLegacy() || !candidate.isItem()) continue;
            String name = candidate.name();
            if ((name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL") || name.endsWith("_AXE")
                    || name.endsWith("_HOE") || name.equals("SHEARS")) && state.isPreferredTool(new ItemStack(candidate))) {
                tools.add(candidate.getKey().toString());
            }
        }
        return tools;
    }
}
