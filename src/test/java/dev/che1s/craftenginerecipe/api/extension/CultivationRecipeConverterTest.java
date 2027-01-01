package dev.che1s.craftenginerecipe.api.extension;

import com.google.gson.JsonParser;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.gui.ChestPageResolver;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import dev.che1s.craftenginerecipe.recipe.io.CustomRecipeLoader;
import dev.che1s.craftenginerecipe.recipe.io.RecipeFileExporter;
import dev.che1s.craftenginerecipe.recipe.presentation.RecipePresentation;
import org.junit.jupiter.api.io.TempDir;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CultivationRecipeConverterTest {
    @Test
    void cultivationTextIsResolvedWhenTheRecipeIsRenderedForAPlayer() {
        SourceText text = new SourceText() {
            @Override
            public String text(String key, String fallback, Object... arguments) {
                return has(key) ? "translated-" + key : fallback;
            }

            @Override
            public boolean has(String key) {
                return key.equals("station") || key.equals("seed.lore") || key.equals("note.wheat");
            }

            @Override
            public String deferred(String key, String fallback, Object... arguments) {
                return has(key) ? "<cer-lang:cultivation:" + key + ">" : text(key, fallback, arguments);
            }
        };
        SourceContext context = context(text);

        DisplayRecipe recipe = CultivationRecipeConverter.convert(JsonParser.parseString("""
                {"crops":[{
                  "id":"minecraft:wheat",
                  "seeds":["minecraft:wheat_seeds"],
                  "products":["minecraft:wheat","minecraft:wheat_seeds","minecraft:potato","minecraft:carrot"],
                  "substrates":["minecraft:farmland"],
                  "note":"旧的中文说明"
                }]}
                """).getAsJsonObject(), "minecraft", context).getFirst();

        assertEquals(List.of(10, 12), recipe.ingredients().stream().map(i -> i.slot()).toList());
        assertEquals(List.of(14, 15, 23, 24), recipe.results().stream().map(r -> r.slot()).toList());
        assertEquals(-1, recipe.layout().previousSlot());
        assertEquals(-1, recipe.layout().backSlot());
        assertEquals(-1, recipe.layout().nextSlot());
        assertEquals(-1, recipe.layout().informationSlot());
        assertEquals("<cer-lang:cultivation:station>", recipe.layout().title());
        assertTrue(recipe.ingredients().getFirst().choices().getFirst().lore()
                .contains("<cer-lang:cultivation:seed.lore>"));
        assertTrue(recipe.results().getFirst().item().lore().stream()
                .anyMatch(line -> line.contains("<cer-lang:cultivation:note.wheat>")));
        assertTrue(recipe.results().getFirst().item().localizedNames().containsKey("zh_CN"));
    }

    @Test
    void treePageSurvivesExportAndIndexesSaplingsAndGeneratedBlocks(@TempDir Path data) throws Exception {
        var soils = List.of(RecipeItem.of("minecraft:dirt"), RecipeItem.of("minecraft:podzol"));
        var sapling = RecipeItem.of("demo:palm_sapling");
        var products = List.of(RecipeItem.of("demo:palm_log"), RecipeItem.of("demo:palm_leaves"),
                RecipeItem.of("demo:coconut"), RecipeItem.of("minecraft:vine"));
        var tree = TreeGrowthRecipe.create(context(SourceText.fallbacks()), "craftengine_cultivation:tree/demo/palm",
                sapling, 4, soils, products, List.of("2×2"));
        String owner = "craftengine_cultivation";
        RecipeFileExporter.export(data.resolve("recipes"), owner, List.of(tree));
        var loader = CustomRecipeLoader.allSources(data);
        var restored = loader.build(loader.readDocuments()).getFirst();
        assertEquals(List.of(1, 3), restored.ingredients().stream().map(i -> i.slot()).toList());
        assertEquals(4, restored.ingredients().getFirst().amount());
        var soil = restored.ingredients().get(1);
        assertEquals(RecipeIngredient.Role.INFO, soil.role());
        assertFalse(restored.consumes(soil));
        assertEquals(soils.stream().map(RecipeItem::id).toList(), soil.choices().stream().map(RecipeItem::id).toList());
        assertEquals(List.of(5, 6, 14, 15), restored.results().stream().map(r -> r.slot()).toList());
        assertEquals(tree.description(), restored.description());
        assertEquals("minecraft:oak_sapling", restored.workstation().icon().id());
        assertEquals("Vanilla·Trees", restored.workstation().name());
        assertEquals("cer_vanilla_gui:recipe_tree", RecipePresentation.backgroundImage(restored.workstation().id()));
        assertNull(ChestPageResolver.resolve(restored, null, (r, page) -> fail("Tree UI overflowed")));
        var index = new ExternalRecipeSnapshot.Builder();
        var entry = new RecipeEntry(owner, null, restored, () -> true);
        index.add(entry);
        var snapshot = index.prepare();
        assertEquals("cer-station:minecraft_cultivation/minecraft:tree_growth", entry.stationAddress());
        assertEquals(List.of(entry), snapshot.usages().get(ExternalRecipeSnapshot.key(sapling)));
        assertFalse(snapshot.usages().containsKey(ExternalRecipeSnapshot.key(soils.getFirst())));
        for (var product : products) {
            assertEquals(List.of(entry), snapshot.results().get(ExternalRecipeSnapshot.key(product)));
        }
    }

    private static SourceContext context(SourceText text) {
        return new SourceContext() {
            @Override public Plugin sourcePlugin() { return null; }
            @Override public Path coreDataFolder() { return Path.of("."); }
            @Override public Path extensionJar() { return Path.of("extension.jar"); }
            @Override public Path extensionDataFolder() { return Path.of("."); }
            @Override public String extensionVersion() { return "1"; }
            @Override public String minecraftVersion() { return "26.3"; }
            @Override public Logger logger() { return Logger.getAnonymousLogger(); }
            @Override public SourceText text(String integrationId) { return text; }
            @Override public Function<String, String> resourcePackTranslation() { return key -> null; }
            @Override public Function<String, String> itemDisplayName() { return key -> null; }
            @Override public Map<String, String> localizedItemNames(String id) {
                return Map.of("en_US", id, "zh_CN", "名称-" + id);
            }
            @Override public long translationRevision() { return 0; }
            @Override public boolean chinese() { return false; }
            @Override public boolean sourceEnabled(String sourceId) { return true; }
            @Override public Function<String, String> coreText() { return key -> "Cultivation"; }
        };
    }
}
