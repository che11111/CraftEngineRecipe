package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BrewingPotionExportTest {
    @TempDir Path directory;
    private static final String BOTTLE = "minecraft:splash_potion";
    private static final String LINGERING = "minecraft:lingering_potion";
    private static final String LONG = "/potion/minecraft/long_swiftness";
    private static final String BREATH = "minecraft:dragon_breath";

    @Test
    void typedIngredientsAndResultsSurviveBothDocumentFormats() throws Exception {
        for (boolean split : List.of(false, true)) {
            var root = directory.resolve(Boolean.toString(split));
            var page = page(BOTTLE + LONG, BREATH, LINGERING + LONG);
            var prepared = RecipeFileExporter.beginPrepare("craftengine", List.of(page));
            while (!prepared.advance(32, Long.MAX_VALUE)) {}
            RecipeFileExporter.exportPreparedReplacing(root.resolve("recipes"), "craftengine", prepared.prepared(), () -> true, split);
            var loader = new CustomRecipeLoader(root);
            var docs = loader.readDocuments();
            var restored = loader.build(docs).getFirst();
            assertEquals(page.ingredients(), restored.ingredients());
            assertEquals(page.results(), restored.results());
        }
    }

    private static DisplayRecipe page(String bottle, String reagent, String result) {
        var ingredients = List.of(new RecipeIngredient(List.of(RecipeItem.of(bottle)), 1, 19, RecipeIngredient.Role.CONTAINER, QueryPolicy.NONE),
                new RecipeIngredient(List.of(RecipeItem.of(reagent)), 1, 20, RecipeIngredient.Role.INGREDIENT));
        return new DisplayRecipe("craftengine:brewing/minecraft/brewing/splash_potion_long_swiftness_dragon_breath",
                new RecipeWorkstation("minecraft:brewing", RecipeItem.of("minecraft:brewing_stand"), "酿造台"),
                RecipeLayout.page("酿造台", "brewing"), ingredients,
                List.of(new RecipeResult(RecipeItem.of(result), 1, 24, null, null, QueryPolicy.NONE)), List.of(), null, null);
    }
}
