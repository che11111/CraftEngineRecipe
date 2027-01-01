package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SplitRecipeTest {
    @TempDir Path data;

    @Test void splitExportAndIncrementalReloadPreserveRolesSlotsTitlesAndLanguages() throws Exception {
        RecipeItem item = new RecipeItem("slimefun", "slimefun:press", null, null, null,
                Map.of("en_US","Press", "zh_CN","压机"),
                List.of(LocalizedText.of(Map.of("zh_CN","耐用","en_US","Durable"))));
        var layout = new RecipeLayout(1, "Press", 0, -1, -1, -1, -1, List.of(), false, null,
                LocalizedText.of(Map.of("en_US","Press", "zh_CN","压制")));
        var input = new RecipeIngredient(List.of(RecipeItem.of("minecraft:iron_block")), 2, 3,
                RecipeIngredient.Role.INGREDIENT);
        var recipe = new DisplayRecipe("test:iron", new RecipeWorkstation("test:press", item, "Press"),
                layout, List.of(input), List.of(new RecipeResult(item, 1, 8, null)), List.of(), null, null);
        var prep = RecipeFileExporter.beginPrepare("slimefun", List.of(recipe));
        while (!prep.advance(1, Long.MAX_VALUE)) {}
        Path recipes = data.resolve("recipes");
        RecipeFileExporter.exportPreparedReplacing(recipes, "slimefun", prep.prepared(), () -> true, true);
        var loader = CustomRecipeLoader.allSources(data);
        var before = loader.readDocuments();
        var restored = loader.build(before).getFirst();
        assertEquals("压制", restored.layout().localizedTitle("zh_CN"));
        assertEquals(3, restored.ingredients().getFirst().slot());
        assertEquals(2, restored.ingredients().getFirst().amount());
        assertEquals(8, restored.results().getFirst().slot());
        var display = restored.results().getFirst().item();
        assertEquals("slimefun", display.provider());
        assertEquals("压机", display.localizedName("zh_CN"));
        assertEquals(List.of("Durable"), display.localizedLore("en_US"));
        String relative = "slimefun/lang/zh_CN/press.yml";
        Path lang = recipes.resolve(relative);
        Files.writeString(lang, Files.readString(lang).replace("耐用", "新说明"));
        var after = loader.readDocuments(List.of(relative), before);
        assertEquals(List.of("新说明"), loader.build(after).getFirst().results().getFirst().item().localizedLore("zh_CN"));
    }
}
