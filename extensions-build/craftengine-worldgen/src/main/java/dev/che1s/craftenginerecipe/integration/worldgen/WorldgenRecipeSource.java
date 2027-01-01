package dev.che1s.craftenginerecipe.integration.worldgen;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.HarvestRules;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import dev.che1s.craftenginerecipe.api.extension.YamlTree;
import net.momirealms.craftengine.core.plugin.CraftEngine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;

final class WorldgenRecipeSource implements RecipeSource {
    private final SourceContext context;

    WorldgenRecipeSource(SourceContext context) { this.context = context; }

    @Override public String id() { return WorldgenRecipeProvider.ID; }
    @Override public boolean ready() { return context.craftEngineDataReady(); }
    @Override public long revision() { return context.craftEngineDataGeneration(); }

    @Override
    public List<DisplayRecipe> capture() {
        if (!ready()) throw new IllegalStateException("CraftEngine data is still loading");
        var data = CraftEngineWorldgenData.load();
        var tools = new WorldgenTools(CraftEngine.instance().itemManager());
        return recipes(data, tools::resolve, context.text(id()));
    }

    static List<DisplayRecipe> recipes(WorldgenData data, BiFunction<List<String>, Integer, List<String>> tools,
                                       SourceText text) {
        String title = text.deferred("station.vanilla_feature", "Minecraft World Generation");
        var station = new RecipeWorkstation(WorldgenRecipeProvider.STATION, RecipeItem.of("minecraft:grass_block"), title);
        var recipes = new ArrayList<DisplayRecipe>();
        for (var feature : data.features()) {
            var block = data.blocks().get(feature.blockId());
            if (block == null) continue;
            var item = data.blockItems().get(feature.blockId());
            var harvest = HarvestRules.parse(YamlTree.map(block.get("loot")), YamlTree.map(block.get("settings")), item);
            var available = tools.apply(harvest.correctTools(), harvest.breakPower());
            WorldgenPages.add(recipes, WorldgenRecipeProvider.ID + ":", station, title, feature, item, harvest, available, text);
        }
        return recipes.stream().sorted(Comparator.comparing(DisplayRecipe::id)).toList();
    }

}
