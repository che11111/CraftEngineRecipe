package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeFileExporterTest {
    @TempDir
    Path directory;

    @Test
    void canonicalItemAliasesResolveSavedReferencesAcrossFilesInBothFormats() throws Exception {
        String old = "cer-item:customfishing/customfishing:shiny_loot";
        String canonical = "cer-item:minecraft/minecraft:diamond";
        var item = new RecipeItem("customfishing", "customfishing:shiny_loot", null, "Rare catch", null);
        var page = new DisplayRecipe("test:older_reference", new RecipeWorkstation("test:workstation",
                RecipeItem.of("minecraft:crafting_table"), null), RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(item, 2, 16, null)), List.of(), null, null);
        for (boolean split : List.of(false, true)) {
            var root = this.directory.resolve(Boolean.toString(split));
            var preparation = RecipeFileExporter.beginPrepare("thirdparty", List.of(page), Map.of(), Map.of(old, canonical));
            while (!preparation.advance(32, Long.MAX_VALUE)) { }
            RecipeFileExporter.exportPreparedReplacing(root.resolve("recipes"), "thirdparty",
                    preparation.prepared(), () -> true, split);
            var loader = new CustomRecipeLoader(root);
            var cursor = loader.beginBuild(loader.readDocuments());
            while (!cursor.complete()) cursor.advance(32, Long.MAX_VALUE);
            var result = cursor.recipes().getFirst().results().getFirst();
            Path output = root.resolve("recipes/thirdparty");
            String document = Files.readString(output.resolve(split ? "data/workstation.yml" : "workstation.yml"));
            assertTrue(document.contains("cer-recipe:thirdparty/test:older_reference"));
            assertTrue(document.contains("cer-station:thirdparty/test:workstation"));
            assertTrue(document.contains("cer-item:customfishing/customfishing:shiny_loot"));
            assertEquals(2, result.amount());
            assertEquals("minecraft:diamond", result.item().id());
            assertEquals("Rare catch", result.item().localizedName("en_US"));
            assertEquals(RecipeItem.of("minecraft:diamond"), cursor.itemAliases()
                    .get(CerItemId.format(CerItemId.parse(old))));
            if (split) {
                try (var files = Files.walk(root.resolve("recipes/thirdparty/layouts"))) {
                    String layoutDocument = Files.readString(files.filter(Files::isRegularFile).findFirst().orElseThrow());
                    assertTrue(layoutDocument.contains("cer-layout:thirdparty/"));
                }
            }
        }
    }

    @Test
    void directionalQueriesSurviveAnExportAndReloadIndependentlyOfItemIdentity() throws Exception {
        var item = RecipeItem.of("minecraft:crafting_table");
        var recipeOnly = new dev.che1s.craftenginerecipe.api.QueryPolicy(true, false);
        var usageOnly = new dev.che1s.craftenginerecipe.api.QueryPolicy(false, true);
        var placement = new dev.che1s.craftenginerecipe.api.RecipeIngredient(List.of(item), 1, 11,
                dev.che1s.craftenginerecipe.api.RecipeIngredient.Role.INFO, recipeOnly);
        DisplayRecipe page = new DisplayRecipe("test:lookup",
                new RecipeWorkstation("test:bench", item, "Bench").withQuery(usageOnly),
                RecipeLayout.defaults(), List.of(placement),
                List.of(new RecipeResult(item, 1, 16, null, null, usageOnly)), List.of(), null, null);
        RecipeFileExporter.export(this.directory.resolve("recipes"), "test", List.of(page));
        var loaded = new CustomRecipeLoader(this.directory).load().getFirst();
        assertEquals(recipeOnly, loaded.ingredients().getFirst().query());
        assertEquals(usageOnly, loaded.results().getFirst().query());
        assertEquals(usageOnly, loaded.workstation().query());
    }

    @Test
    void replacingAnExportSwapsTheCompleteDirectory() throws Exception {
        Path recipes = this.directory.resolve("recipes");
        RecipeFileExporter.Result first = RecipeFileExporter.export(
                recipes, "private", List.of(recipe("private:old")));
        assertTrue(first.installed());

        RecipeFileExporter.Result second = RecipeFileExporter.exportReplacing(
                recipes, "private", List.of(recipe("private:new")));

        assertTrue(second.installed());
        String contents;
        try (var paths = Files.walk(recipes.resolve("private"))) {
            Path file = paths.filter(Files::isRegularFile).findFirst().orElseThrow();
            contents = Files.readString(file);
        }
        assertTrue(contents.contains("private:new"));
        assertFalse(contents.contains("private:old"));
    }

    @Test
    void localizedItemNamesAreWrittenAsYamlLanguageMaps() throws Exception {
        RecipeItem wheat = new RecipeItem("minecraft", "minecraft:wheat", null,
                "Wheat", List.of(), Map.of(
                "en_US", "Wheat",
                "zh_CN", "小麦",
                "ja_JP", "小麦"));
        DisplayRecipe recipe = new DisplayRecipe("cultivation:wheat",
                new RecipeWorkstation("minecraft:cultivation",
                        RecipeItem.of("minecraft:farmland"), "Cultivation"),
                RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(wheat, 1, 16, null)),
                List.of(), null, null);

        RecipeFileExporter.export(this.directory.resolve("recipes"), "minecraft-cultivation",
                List.of(recipe));

        Path file;
        try (var paths = Files.walk(this.directory.resolve("recipes"))) {
            file = paths.filter(Files::isRegularFile).findFirst().orElseThrow();
        }
        String contents = Files.readString(file);
        assertTrue(contents.contains("en_US: Wheat"));
        assertTrue(contents.contains("zh_CN: 小麦"));
    }

    @Test
    void incrementalPreparationProducesTheSameCompleteDocumentsAsTheSynchronousApi() throws Exception {
        List<DisplayRecipe> source = List.of(recipe("private:third"), recipe("private:first"), recipe("private:second"));
        Path synchronous = this.directory.resolve("sync");
        Path staged = this.directory.resolve("staged");
        RecipeFileExporter.exportReplacing(synchronous, "private", source);
        var preparation = RecipeFileExporter.beginPrepare("private", source);
        assertThrows(IllegalStateException.class, preparation::prepared);
        int batches = 0;
        while (!preparation.advance(1, 2_000_000L)) batches++;
        assertTrue(batches > 1);
        assertEquals(3, preparation.prepared().recipes());
        assertEquals(1, preparation.prepared().files());
        RecipeFileExporter.exportPreparedReplacing(staged, "private", preparation.prepared(), () -> true);
        assertEquals(contents(synchronous.resolve("private")), contents(staged.resolve("private")));
    }

    @Test
    void completedPreparationCanRenderAndInstallOnAWorkerWithoutTouchingSourceStacks() throws Exception {
        Guard guard = new Guard();
        RecipeItem icon = new RecipeItem("audit", "source_item", new GuardStack(guard), "Item", List.of("Details"));
        DisplayRecipe recipe = new DisplayRecipe("private:guarded",
                new RecipeWorkstation("private:station", icon, "Station"), RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(icon, 1, 16, null)), List.of(), null, null);
        guard.reads.set(0);
        var preparation = RecipeFileExporter.beginPrepare("private", List.of(recipe));
        assertEquals(0, guard.reads.get());
        while (!preparation.advance(1, 2_000_000L)) { }
        int capturedReads = guard.reads.get();
        assertTrue(capturedReads > 0);
        var result = CompletableFuture.supplyAsync(() -> {
            try {
                return RecipeFileExporter.exportPreparedReplacing(this.directory.resolve("worker"), "private",
                        preparation.prepared(), () -> true);
            } catch (Exception error) {
                throw new RuntimeException(error);
            }
        }).get();
        assertTrue(result.installed());
        assertEquals(capturedReads, guard.reads.get());
    }

    @Test
    void cancellationAfterMovingTheOldDirectoryRestoresItAndCleansStaging() throws Exception {
        Path recipes = this.directory.resolve("cancel");
        RecipeFileExporter.exportReplacing(recipes, "private", List.of(recipe("private:old")));
        Map<String, String> previous = contents(recipes.resolve("private"));
        var preparation = RecipeFileExporter.beginPrepare("private", List.of(recipe("private:new")));
        while (!preparation.advance(32, 2_000_000L)) { }
        assertThrows(CancellationException.class, () -> RecipeFileExporter.exportPreparedReplacing(recipes, "private",
                preparation.prepared(), () -> {
                    try (var paths = Files.list(recipes)) {
                        return paths.noneMatch(path -> path.getFileName().toString().startsWith(".private-backup-"));
                    } catch (java.io.IOException error) { throw new RuntimeException(error); }
                }));
        assertEquals(previous, contents(recipes.resolve("private")));
        try (var paths = Files.list(recipes)) {
            assertEquals(List.of("private"), paths.map(path -> path.getFileName().toString()).toList());
        }
    }

    @Test
    void exportsDeferredLoreAndWorkstationTranslationsWithoutDroppingFallbacks() throws Exception {
        LocalizedText names = LocalizedText.of(Map.of("en_US", "Workbench", "zh_CN", "工作台"));
        RecipeItem item = new RecipeItem("minecraft", "minecraft:stick", null, "Stick", List.of("Details"),
                Map.of(), List.of(LocalizedText.of(Map.of("en_US", "Details", "zh_CN", "说明"))));
        DisplayRecipe recipe = new DisplayRecipe("private:localized",
                new RecipeWorkstation("private:station", item, "Workbench", names), RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(item, 1, 16, null)), List.of(), null, null);
        RecipeFileExporter.exportReplacing(this.directory.resolve("localized"), "private", List.of(recipe));
        String yaml = contents(this.directory.resolve("localized/private")).values().iterator().next();
        assertTrue(yaml.contains("Name-Translations:"));
        assertTrue(yaml.contains("Lore-Translations:"));
        assertTrue(yaml.contains("工作台"));
        assertTrue(yaml.contains("说明"));
    }

    @Test
    void exportsASeparateRecipeDisplayIconForTheWorkstation() throws Exception {
        RecipeItem displayIcon = RecipeItem.of("minecraft:furnace");
        DisplayRecipe recipe = new DisplayRecipe("private:display-icon",
                new RecipeWorkstation("private:station",
                        RecipeItem.of("minecraft:crafting_table"), "Workbench",
                        null, displayIcon),
                RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(RecipeItem.of("minecraft:stone"), 1, 16, null)),
                List.of(), null, null);

        RecipeFileExporter.exportReplacing(
                this.directory.resolve("display-icon"), "private", List.of(recipe));

        String yaml = contents(this.directory.resolve("display-icon/private"))
                .values().iterator().next();
        assertTrue(yaml.contains("icon:"));
        assertTrue(yaml.contains("display-icon:"));
        assertTrue(yaml.contains("minecraft:furnace"));
    }

    @Test
    void preferredWorkstationFileNameKeepsTheProjectionInItsOwnDocument() throws Exception {
        DisplayRecipe original = recipe("farmersdelight:cooking_5fpot/default/stew",
                "farmersdelight:cooking_pot");
        DisplayRecipe projection = recipe("kc:fd-stockpot/farmersdelight/cooking_5fpot/default/stew",
                "kc:stockpot");
        Path recipes = this.directory.resolve("preferred");
        var preparation = RecipeFileExporter.beginPrepare("farmersdelight",
                List.of(original, projection), Map.of("kc:stockpot", "kaleidoscope-stockpot"));
        while (!preparation.advance(32, 2_000_000L)) {
        }

        RecipeFileExporter.exportPreparedReplacing(
                recipes, "farmersdelight", preparation.prepared(), () -> true);

        assertTrue(Files.isRegularFile(recipes.resolve("farmersdelight/cooking_pot.yml")));
        Path projectionFile = recipes.resolve("farmersdelight/kaleidoscope-stockpot.yml");
        assertTrue(Files.isRegularFile(projectionFile));
        String projectionYaml = Files.readString(projectionFile);
        assertTrue(projectionYaml.contains("id: cer-station:kaleidoscope/kc:stockpot"));
        assertTrue(projectionYaml.contains("kc:fd-stockpot/farmersdelight/cooking_5fpot/default/stew"));
    }

    @Test
    void replacingAnExportRemovesAProjectionFileThatIsNoLongerGenerated() throws Exception {
        Path recipes = this.directory.resolve("cleanup");
        var projected = RecipeFileExporter.beginPrepare("farmersdelight",
                List.of(recipe("kc:fd-stockpot/farmersdelight/stew", "kc:stockpot")),
                Map.of("kc:stockpot", "kaleidoscope-stockpot"));
        while (!projected.advance(32, 2_000_000L)) {
        }
        RecipeFileExporter.exportPreparedReplacing(
                recipes, "farmersdelight", projected.prepared(), () -> true);
        Path stale = recipes.resolve("farmersdelight/kaleidoscope-stockpot.yml");
        assertTrue(Files.isRegularFile(stale));

        var originalsOnly = RecipeFileExporter.beginPrepare("farmersdelight",
                List.of(recipe("farmersdelight:cooking_5fpot/default/stew",
                        "farmersdelight:cooking_pot")));
        while (!originalsOnly.advance(32, 2_000_000L)) {
        }
        RecipeFileExporter.exportPreparedReplacing(
                recipes, "farmersdelight", originalsOnly.prepared(), () -> true);

        assertFalse(Files.exists(stale));
        assertTrue(Files.isRegularFile(recipes.resolve("farmersdelight/cooking_pot.yml")));
    }

    @Test
    void rejectsUnsafePreferredWorkstationFileNames() throws Exception {
        var preparation = RecipeFileExporter.beginPrepare("farmersdelight",
                List.of(recipe("kc:fd-stockpot/farmersdelight/stew", "kc:stockpot")),
                Map.of("kc:stockpot", "../kaleidoscope-stockpot"));
        while (!preparation.advance(32, 2_000_000L)) {
        }

        assertThrows(IllegalArgumentException.class, () -> RecipeFileExporter.exportPreparedReplacing(
                this.directory.resolve("unsafe"), "farmersdelight",
                preparation.prepared(), () -> true));
    }

    private static Map<String, String> contents(Path directory) throws Exception {
        Map<String, String> contents = new LinkedHashMap<>();
        try (var paths = Files.walk(directory)) {
            for (Path file : paths.filter(Files::isRegularFile).sorted().toList()) {
                contents.put(directory.relativize(file).toString(), Files.readString(file));
            }
        }
        return contents;
    }

    private static final class Guard {
        private final Thread owner = Thread.currentThread();
        private final AtomicInteger reads = new AtomicInteger();
        private void touch() {
            assertSame(this.owner, Thread.currentThread(), "source stack used outside its owning scheduler");
            this.reads.incrementAndGet();
        }
    }
    private static final class GuardStack extends ItemStack {
        private final Guard guard;
        private GuardStack(Guard guard) { this.guard = guard; }
        @Override public GuardStack clone() { this.guard.touch(); return new GuardStack(this.guard); }
        @Override public ItemMeta getItemMeta() { this.guard.touch(); return null; }
        @Override public ItemStack asOne() { this.guard.touch(); return this; }
        @Override public byte[] serializeAsBytes() { this.guard.touch(); return new byte[]{1, 2, 3}; }
    }

    private static DisplayRecipe recipe(String id) {
        return recipe(id, "private:station");
    }

    private static DisplayRecipe recipe(String id, String workstationId) {
        return new DisplayRecipe(id,
                new RecipeWorkstation(workstationId,
                        RecipeItem.of("minecraft:crafting_table"), "Private"),
                RecipeLayout.defaults(), List.of(),
                List.of(new RecipeResult(RecipeItem.of("minecraft:stone"), 1, 16, null)),
                List.of(), null, null);
    }

    @Test
    void localizedRecipeTitlesAreWrittenToTheWorkstationDocumentHeader() throws Exception {
        var recipe = new DisplayRecipe("test:translated", new RecipeWorkstation(
                "test:workstation", RecipeItem.of("minecraft:crafting_table"), "测试工作站"),
                new RecipeLayout(6, "测试工作站", 4, 49, 45, 48, 53, List.of(), false, null,
                        LocalizedText.of(Map.of("zh_CN", "测试工作站", "en_US", "Test Workstation"))),
                List.of(), List.of(new RecipeResult(RecipeItem.of("minecraft:diamond"), 1, 16, null)),
                List.of(), null, null);

        RecipeFileExporter.export(this.directory.resolve("recipes"), "test", List.of(recipe));

        Path file;
        try (var paths = Files.walk(this.directory.resolve("recipes/test"))) {
            file = paths.filter(Files::isRegularFile).findFirst().orElseThrow();
        }
        String contents = Files.readString(file);
        assertTrue(contents.contains("Title:"));
        assertTrue(contents.contains("en_us: Test Workstation"));
        assertTrue(contents.contains("zh_cn: 测试工作站"));
        var loaded = new CustomRecipeLoader(this.directory).load().getFirst();
        assertEquals("Test Workstation", loaded.layout().localizedTitle("en_US"));
        assertEquals("测试工作站", loaded.layout().localizedTitle("zh_CN"));
    }
}
