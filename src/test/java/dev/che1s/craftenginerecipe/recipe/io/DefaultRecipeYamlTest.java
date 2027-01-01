package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.gui.ChestPageResolver;
import dev.che1s.craftenginerecipe.gui.RecipeSlotMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DefaultRecipeYamlTest {
    @TempDir Path directory;
    private static final RecipeItem STONE = RecipeItem.of("minecraft:stone");
    private static final RecipeWorkstation STATION = new RecipeWorkstation("test:station", STONE, "Station");
    private static final RecipeIngredient INPUT = new RecipeIngredient(List.of(STONE), 64, -1, RecipeIngredient.Role.INGREDIENT);
    private static final RecipeResult OUTPUT = new RecipeResult(STONE, 1, -1, null);

    @Test
    void preservesAutomaticManualAndCustomLayoutsInSingleAndSplitYaml() throws Exception {
        var preset = DefaultRecipePage.GRID_3X3_3X3;
        var manual = preset.layout("Custom title", null, false);
        var custom = RecipeLayout.patterned(List.of("T◀X▶####N"), "Custom title");
        var automatic = DefaultRecipePage.select(74, 2);
        var inputs = new ArrayList<>(Collections.nCopies(74, INPUT));
        inputs.add(new RecipeIngredient(List.of(RecipeItem.of("cer_api", "note")), 1, automatic.noteSlot(),
                RecipeIngredient.Role.INFO));
        List<DisplayRecipe> sources = List.of(
                recipe("test:manual", manual, List.of(INPUT), List.of(OUTPUT)),
                recipe("test:custom", custom, List.of(INPUT), List.of(OUTPUT, OUTPUT)),
                recipe("test:auto", automatic.layout("Custom title", null, false).asAutomatic(),
                        inputs, List.of(OUTPUT, OUTPUT)));
        for (boolean split : List.of(false, true)) {
            Path data = directory.resolve(String.valueOf(split));
            var prepared = RecipeFileExporter.beginPrepare("test", sources);
            while (!prepared.advance(32, Long.MAX_VALUE)) { }
            RecipeFileExporter.exportPreparedReplacing(data.resolve("recipes"), "test", prepared.prepared(), () -> true, split);
            var restored = new CustomRecipeLoader(data).load().stream().collect(Collectors.toMap(DisplayRecipe::id, r -> r));
            for (var source : sources) {
                var result = restored.get(source.id());
                assertEquals(source.layout(), result.layout());
                assertEquals(source.ingredients().size(), result.ingredients().size());
                assertEquals(source.results().size(), result.results().size());
                assertEquals(RecipeSlotMap.chestPages(source), RecipeSlotMap.chestPages(result));
            }
        }
    }

    @Test
    void omittedMenuLayoutRoutesOnlyUnpositionedRecipesWithoutAnExplicitGraphic() throws Exception {
        Path file = directory.resolve("recipes/test.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                Workstation: {id: 'test:station', icon: {Material: 'minecraft:stone'}}
                Recipes:
                  'test:implicit':
                    Title: 'Bench'
                    Icons: {a: {Usage: result, Display: {Material: 'minecraft:stone'}}}
                  'test:placed':
                    Icons: {a: {Usage: result, Slot: 12, Display: {Material: 'minecraft:stone'}}}
                  'test:graphic':
                    Title: '<image:test:art>Bench'
                    Icons: {a: {Usage: result, Display: {Material: 'minecraft:stone'}}}
                  'test:manual':
                    Options: {Default-Layout: 4x4-4x2}
                    Icons: {a: {Usage: result, Display: {Material: 'minecraft:stone'}}}
                """);
        var recipes = new CustomRecipeLoader(directory).load().stream().collect(Collectors.toMap(DisplayRecipe::id, r -> r));
        assertTrue(recipes.get("test:implicit").layout().automatic());
        assertEquals("Bench", recipes.get("test:implicit").layout().title());
        assertFalse(recipes.get("test:placed").layout().automatic());
        assertEquals(12, recipes.get("test:placed").results().getFirst().slot());
        var graphical = recipes.get("test:graphic");
        assertFalse(graphical.layout().automatic());
        assertNull(ChestPageResolver.resolve(graphical, null, (r, p) -> fail("graphical layout incorrectly overflowed")));
        assertEquals(DefaultRecipePage.GRID_4X4_4X2, DefaultRecipePage.fromLayout(recipes.get("test:manual").layout()));
        assertFalse(recipes.get("test:manual").layout().automatic());
    }

    @Test
    void keepsExplicitApiControlAndNoteBindings() throws Exception {
        Path file = directory.resolve("recipes/old.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                Workstation: {id: 'test:station', icon: {Material: 'minecraft:stone'}}
                Layout: ['    A    ', '         ', '         ', '    F    ', '         ', 'B  C    D']
                Icons:
                  A: {Usage: button, Button: workstation}
                  B: {Usage: button, Button: previous}
                  C: {Usage: button, Button: back}
                  D: {Usage: button, Button: next}
                  E: {Usage: ingredient, Display: {Material: 'minecraft:stone'}}
                  F: {Usage: decoration, Display: {Material: 'cer-item:cer_api/note'}}
                  G: {Usage: result, Display: {Material: 'minecraft:stone'}}
                Recipes:
                  'cer_api:old/demo': {}
                  'cer_api:old/custom': {Title: '<image:test:old>Custom'}
                """);
        var recipes = new CustomRecipeLoader(directory).load().stream().collect(Collectors.toMap(DisplayRecipe::id, r -> r));
        var old = recipes.get("cer_api:old/demo");
        assertFalse(old.layout().automatic());
        assertEquals(31, old.ingredients().getLast().slot());
        assertEquals(4, old.layout().workstationSlot());
        assertFalse(recipes.get("cer_api:old/custom").layout().automatic());
    }

    @Test
    void structuredRecipeUsesAutomaticLayoutUnlessItSuppliesCoordinates() throws Exception {
        Path file = directory.resolve("recipes/classic.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                recipes:
                  'test:implicit':
                    workstation: {id: 'test:station', icon: 'minecraft:stone'}
                    layout: {title: 'Bench'}
                    results: [{item: 'minecraft:stone'}]
                  'test:placed':
                    workstation: {id: 'test:station', icon: 'minecraft:stone'}
                    results: [{item: 'minecraft:stone', slot: 12}]
                """);
        var recipes = new CustomRecipeLoader(directory).load().stream().collect(Collectors.toMap(DisplayRecipe::id, r -> r));
        assertTrue(recipes.get("test:implicit").layout().automatic());
        assertEquals("Bench", recipes.get("test:implicit").layout().title());
        assertFalse(recipes.get("test:placed").layout().automatic());
        assertEquals(12, recipes.get("test:placed").results().getFirst().slot());
    }

    private static DisplayRecipe recipe(String id, RecipeLayout layout, List<RecipeIngredient> inputs, List<RecipeResult> outputs) {
        return new DisplayRecipe(id, STATION, layout, inputs, outputs, List.of(), null, null);
    }
}
