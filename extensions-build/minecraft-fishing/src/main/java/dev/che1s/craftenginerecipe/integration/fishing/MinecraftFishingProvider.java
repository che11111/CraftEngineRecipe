package dev.che1s.craftenginerecipe.integration.fishing;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.Bukkit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class MinecraftFishingProvider implements RecipeSourceProvider {
    static final String ID = "minecraft_fishing";
    static final String STATION = ID + ":fishing";
    static final String BACKGROUND = "cer_cf_gui:recipe_ocean_fishing";
    private static final int WATER_SLOT = 6;
    private static final int ROD_SLOT = 24;
    private static final int CATCH_SLOT = 42;

    @Override public String id() { return ID; }
    @Override public String displayName() { return "Minecraft Fishing"; }
    @Override public String defaultMode() { return "enabled"; }

    @Override
    public RecipeSource create(SourceContext context) {
        return new RecipeSource() {
            @Override public String id() { return ID; }
            @Override public boolean ready() { return Bukkit.getServer() != null && !Bukkit.getWorlds().isEmpty(); }
            @Override public long revision() { return context.translationRevision(); }

            @Override
            public List<DisplayRecipe> capture() {
                return pages(VanillaFishingLoot.load(context.logger()), context.text(ID));
            }
        };
    }

    @Override
    public ChestPresentation chestPresentation(DisplayRecipe recipe, SourceContext context) {
        var layout = recipe.layout();
        if (!recipe.workstation().id().equals(STATION) || !recipe.id().startsWith(ID + ":")
                || layout.rows() != 6 || layout.nativeUi() || layout.page() != null || layout.workstationSlot() != ROD_SLOT
                || layout.informationSlot() >= 0 || layout.previousSlot() >= 0 || layout.backSlot() >= 0 || layout.nextSlot() >= 0
                || customTitle(layout.title()) || layout.titleTranslations() != null
                    && layout.titleTranslations().translations().values().stream().anyMatch(MinecraftFishingProvider::customTitle)
                || recipe.ingredients().size() != 1 || recipe.ingredients().getFirst().slot() != WATER_SLOT
                || recipe.ingredients().getFirst().role() != RecipeIngredient.Role.INFO
                || recipe.results().size() != 1 || recipe.results().getFirst().slot() != CATCH_SLOT) return null;
        return new ChestPresentation(recipe, BACKGROUND);
    }

    private static boolean customTitle(String title) {
        return title != null && (title.startsWith(RecipeLayout.JSON_TITLE_PREFIX) || title.contains("<image:"));
    }

    static List<DisplayRecipe> pages(List<VanillaFishingLoot.Catch> catches, SourceText text) {
        String title = text.deferred("station", "Vanilla·Fishing");
        var workstation = new RecipeWorkstation(STATION, RecipeItem.of("minecraft:fishing_rod"), title);
        var layout = new RecipeLayout(6, title, ROD_SLOT, -1, -1, -1, -1);
        var pages = new ArrayList<DisplayRecipe>();
        Map<String, Integer> occurrences = new HashMap<>();
        for (var entry : catches) {
            String table = entry.tableId();
            String base = ID + ":" + table.replace(':', '/') + "/" + entry.itemId().replace(':', '/');
            int number = occurrences.merge(base, 1, Integer::sum);
            String id = number == 1 ? base : base + "/variant_" + number;
            List<String> notes = notes(entry, text);
            var water = RecipeItem.of("minecraft:water_bucket").withName("<lang:block.minecraft.water>");
            var location = new RecipeIngredient(List.of(water), 1, WATER_SLOT, RecipeIngredient.Role.INFO);
            var result = new RecipeResult(RecipeItem.of(entry.itemId()), entry.count(), CATCH_SLOT, null);
            pages.add(new DisplayRecipe(id, workstation, layout, List.of(location), List.of(result), notes, null, null));
        }
        return pages.stream().sorted(Comparator.comparing(DisplayRecipe::id)).toList();
    }

    private static List<String> notes(VanillaFishingLoot.Catch entry, SourceText text) {
        var notes = new ArrayList<String>();
        String pool = switch (entry.tableId()) {
            case "minecraft:gameplay/fishing/fish" -> text.deferred("pool.fish", "Fish");
            case "minecraft:gameplay/fishing/junk" -> text.deferred("pool.junk", "Junk");
            case "minecraft:gameplay/fishing/treasure" -> text.deferred("pool.treasure", "Treasure");
            default -> entry.tableId();
        };
        notes.add(text.deferred("note.pool", "Catch pool: {pool}", "pool", pool));
        notes.add(text.deferred("note.water", "Fish with a rod in water."));
        if (entry.openWater()) notes.add(text.deferred("note.open_water", "The bobber must be in open water."));
        if (!entry.biomes().isEmpty()) {
            String biomes = entry.biomes().stream().map(MinecraftFishingProvider::biomeName)
                    .collect(Collectors.joining(", "));
            notes.add(text.deferred("note.biomes", "Fishing biomes: {biomes}", "biomes", biomes));
        }
        if (entry.enchanted()) notes.add(text.deferred("note.enchanted", "Enchantments are rolled when the item is caught."));
        if (entry.damaged()) notes.add(text.deferred("note.damaged", "Remaining durability varies."));
        return List.copyOf(notes);
    }

    private static String biomeName(String id) {
        if (id.startsWith("#")) return id;
        return "<lang:biome." + id.replace(':', '.').replace('/', '.') + ">";
    }
}
