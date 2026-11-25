package dev.che1s.craftenginerecipe.recipe.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RecipeBuildCursorTest {
    @TempDir Path data;

    @Test
    void singleStepBuildPreservesOrderAndMatchesSynchronousLoading() throws Exception {
        this.write("a.yml", recipe("test:first"));
        this.write("nested/b.yml", recipe("test:second"));
        CustomRecipeLoader loader = new CustomRecipeLoader(this.data);
        var documents = loader.readDocuments();
        var cursor = loader.beginBuild(documents);
        int steps = 0;
        while (!cursor.complete()) {
            assertTrue(cursor.advance(1, 2_000_000L).size() <= 1);
            assertTrue(++steps < 20);
        }
        assertEquals(List.of("test:first", "test:second"), cursor.recipes().stream().map(r -> r.id()).toList());
        assertEquals(loader.build(documents), cursor.recipes());
    }

    @Test
    void menuDocumentsCanAlsoBeBuiltAcrossTicks() throws Exception {
        this.write("original.yml", recipe("test:first"));
        var original = new CustomRecipeLoader(this.data).load();
        Path exportedData = this.data.resolve("exported-data");
        RecipeFileExporter.exportReplacing(exportedData.resolve("recipes"), "test", original);
        CustomRecipeLoader loader = new CustomRecipeLoader(exportedData);
        var documents = loader.readDocuments();
        var cursor = loader.beginBuild(documents);
        while (!cursor.complete()) cursor.advance(1, 1);
        assertEquals(loader.build(documents), cursor.recipes());
        assertEquals("test:first", cursor.recipes().getFirst().id());
    }

    @Test
    void aLaterFailureCannotBeMistakenForACompletePartialBuild() throws Exception {
        this.write("a.yml", recipe("test:same"));
        this.write("b.yml", recipe("test:same"));
        CustomRecipeLoader loader = new CustomRecipeLoader(this.data);
        var cursor = loader.beginBuild(loader.readDocuments());
        assertThrows(IOException.class, () -> {
            while (!cursor.complete()) cursor.advance(1, 1);
        });
        assertFalse(cursor.complete());
        assertThrows(IllegalStateException.class, cursor::recipes);
    }

    @Test
    void stagingBackupAndExampleFilesDoNotEnterLoadingOrExportDetection() throws Exception {
        this.write(".test-export-123/crafting.yml", recipe("test:duplicate"));
        this.write(".test-backup-123/crafting.yml", recipe("test:duplicate"));
        this.write("examples/example.yml", recipe("test:duplicate"));
        assertEquals(List.of(), new CustomRecipeLoader(this.data).load());
        assertFalse(RecipeFiles.isRecipe(Path.of(".test-export-123/crafting.yml")));
        assertTrue(RecipeFiles.isRecipe(Path.of("test/CRAFTING.YAML")));
    }

    private void write(String name, String content) throws IOException {
        Path file = this.data.resolve("recipes").resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static String recipe(String id) {
        return "recipes:\n  " + id + ":\n    layout: {rows: 3}\n"
                + "    workstation: {id: test:table, icon: minecraft:crafting_table}\n"
                + "    ingredients:\n      - {id: minecraft:stone, slot: 10}\n"
                + "    results:\n      - {id: minecraft:cobblestone, slot: 16}\n";
    }
}
