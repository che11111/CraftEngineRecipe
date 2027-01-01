package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.recipe.io.CustomRecipeLoader;
import dev.che1s.craftenginerecipe.recipe.presentation.RecipePresentation;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.che1s.craftenginerecipe.api.*;
import org.junit.jupiter.api.Test;
import net.kyori.adventure.text.Component;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PublicRecipeCatalogTest {
    private final RecipeItem hidden = RecipeItem.of("brewinandchewin:recipe_fluid_source_scarlet_cheese");
    private final RecipeItem visible = RecipeItem.of("minecraft:milk_bucket");
    private final RecipeWorkstation station = new RecipeWorkstation("example:keg", visible, "Keg");

    private DisplayRecipe recipe(List<RecipeItem> choices, RecipeIngredient.Role role, RecipeItem output) {
        return new DisplayRecipe("example:cheese", station, RecipeLayout.page("Keg", "crafting"),
                List.of(new RecipeIngredient(choices, 3, 10, role)), List.of(new RecipeResult(output, 2, 24, null)),
                List.of(), null, null);
    }

    @Test
    void filtersHiddenBeforeIndexingAndDoesNotPublishIncompleteRequiredInputs() {
        var allowed = (java.util.function.Predicate<RecipeItem>) item -> !item.equals(hidden);
        assertNull(PublicRecipeCatalog.visibleRecipe(recipe(List.of(visible), RecipeIngredient.Role.INGREDIENT, hidden), allowed));
        assertNull(PublicRecipeCatalog.visibleRecipe(recipe(List.of(hidden), RecipeIngredient.Role.INGREDIENT, visible), allowed));
        var filtered = PublicRecipeCatalog.visibleRecipe(recipe(List.of(hidden, visible), RecipeIngredient.Role.INGREDIENT, visible), allowed);
        assertEquals(List.of(visible), filtered.ingredients().getFirst().choices());
        assertEquals(3, filtered.ingredients().getFirst().amount());
        assertTrue(PublicRecipeCatalog.visibleRecipe(recipe(List.of(hidden), RecipeIngredient.Role.INFO, visible), allowed).ingredients().isEmpty());
    }

    @Test
    void recipeDocumentFromAnUnknownSourceWorksWithoutAProvider(@TempDir Path directory) throws Exception {
        var recipes = Files.createDirectories(directory.resolve("recipes/smiths"));
        Files.writeString(recipes.resolve("bench.yml"), """
                recipes:
                  smiths:diamond:
                    layout: {rows: 3}
                    workstation: {id: smiths:bench, icon: minecraft:crafting_table}
                    ingredients: [{id: minecraft:stone, slot: 10}]
                    results: [{id: minecraft:diamond, slot: 16}]
                """);
        var loader = new CustomRecipeLoader(directory, Set.of(), ignored -> false);
        var recipe = loader.load().getFirst();
        var entry = new RecipeEntry("recipes", null, recipe, () -> true);
        assertSame(recipe, PublicRecipeCatalog.visibleEntry(entry, node -> node == null, item -> true));
        assertEquals("smiths:bench", recipe.workstation().id());
        assertNull(RecipePresentation.nativePage(recipe));
        var privateRecipe = new DisplayRecipe(recipe.id(), recipe.workstation(), recipe.layout(), recipe.ingredients(),
                recipe.results(), List.of(), null, viewer -> fail("Public catalogs must never run a player callback"));
        assertNull(PublicRecipeCatalog.visibleEntry(new RecipeEntry("recipes", null, privateRecipe, () -> true),
                node -> true, item -> true));
    }

    @Test
    void publishesCanonicalIdentitiesAndPreservesRecipeSpecificPresentation() {
        RecipeItem input = detailedItem("customfishing", "customfishing:diamond");
        RecipeItem output = detailedItem("slimefun_item", "slimefun_item:result");
        RecipeItem stationIcon = detailedItem("customfishing", "customfishing:bench");
        var translations = LocalizedText.of(Map.of("zh_CN", "工作台", "en_US", "Workbench"));
        var query = new QueryPolicy(true, false);
        var sourceStation = new RecipeWorkstation("example:workbench", stationIcon, "工作台", translations, null, query);
        var ingredients = List.of(new RecipeIngredient(List.of(input), 3, 10, RecipeIngredient.Role.TOOL, query));
        var result = new RecipeResult(output, 4, 24, "说明", player -> List.of(Component.text("查看者说明")), query);
        var source = new DisplayRecipe("example:combined", sourceStation, RecipeLayout.page("标题", "crafting"),
                ingredients, List.of(result), List.of("配方说明"), "example.view", null);
        var snapshot = aliases(Map.of(input, RecipeItem.of("minecraft:diamond"),
                output, RecipeItem.of("garden:result"), stationIcon, RecipeItem.of("minecraft:crafting_table")));
        var entry = new RecipeEntry("example", null, source, () -> true);

        Map<String, String> exportedAliases = new LinkedHashMap<>();
        var published = PublicRecipeCatalog.canonicalRecipe(
                PublicRecipeCatalog.visibleEntry(entry, permission -> true, item -> true), snapshot, exportedAliases);
        assertEquals(Map.of(
                "cer-item:customfishing/customfishing:diamond", "cer-item:minecraft/minecraft:diamond",
                "cer-item:slimefun_item/slimefun_item:result", "cer-item:craftengine/garden:result",
                "cer-item:customfishing/customfishing:bench", "cer-item:minecraft/minecraft:crafting_table"), exportedAliases);

        assertEquals("minecraft", published.ingredients().getFirst().choices().getFirst().provider());
        assertEquals("minecraft:diamond", published.ingredients().getFirst().choices().getFirst().id());
        assertEquals("craftengine", published.results().getFirst().item().provider());
        assertEquals("garden:result", published.results().getFirst().item().id());
        assertEquals("minecraft:crafting_table", published.workstation().icon().id());
        assertPresentation(input, published.ingredients().getFirst().choices().getFirst());
        assertPresentation(output, published.results().getFirst().item());
        assertPresentation(stationIcon, published.workstation().icon());
        assertEquals(3, published.ingredients().getFirst().amount());
        assertEquals(10, published.ingredients().getFirst().slot());
        assertEquals(RecipeIngredient.Role.TOOL, published.ingredients().getFirst().role());
        assertSame(query, published.ingredients().getFirst().query());
        assertEquals(4, published.results().getFirst().amount());
        assertEquals(24, published.results().getFirst().slot());
        assertEquals(result.note(), published.results().getFirst().note());
        assertSame(result.viewerLore(), published.results().getFirst().viewerLore());
        assertSame(query, published.results().getFirst().query());
        assertEquals(sourceStation.id(), published.workstation().id());
        assertEquals(sourceStation.name(), published.workstation().name());
        assertSame(translations, published.workstation().localizedText());
        assertSame(query, published.workstation().query());
        assertSame(source.layout(), published.layout());
        assertEquals(source.description(), published.description());
        assertEquals(source.permission(), published.permission());
        assertSame(input, source.ingredients().getFirst().choices().getFirst());
        assertSame(output, source.results().getFirst().item());
    }

    @Test
    void keepsDecorationIdentitiesAndEnlargedStationPresentationIcons() {
        var decoration = RecipeItem.of("display", "display:paper");
        var enlarged = RecipeItem.of("display", "display:workbench");
        var sourceStation = new RecipeWorkstation("example:workbench", visible, "工作台", null, enlarged);
        var source = new DisplayRecipe("example:decorated", sourceStation, RecipeLayout.page("标题", "crafting"),
                List.of(new RecipeIngredient(List.of(decoration), 1, 10, RecipeIngredient.Role.INFO)),
                List.of(new RecipeResult(visible, 1, 24, null)), List.of(), null, null);
        var snapshot = aliases(Map.of(decoration, RecipeItem.of("minecraft:paper"),
                enlarged, RecipeItem.of("minecraft:crafting_table")));

        var exportedAliases = new LinkedHashMap<String, String>();
        var published = PublicRecipeCatalog.canonicalRecipe(source, snapshot, exportedAliases);
        assertTrue(exportedAliases.isEmpty());

        assertSame(source, published);
        assertSame(decoration, published.ingredients().getFirst().choices().getFirst());
        assertSame(enlarged, published.workstation().displayIcon());
    }

    @Test
    void hiddenOriginalIdentitiesAndRecipePermissionsStillBlockCanonicalItems() {
        var privateItem = RecipeItem.of("private", "private:diamond");
        var canonical = RecipeItem.of("minecraft:diamond");
        var snapshot = aliases(Map.of(privateItem, canonical));
        var allowed = (java.util.function.Predicate<RecipeItem>) item -> !item.provider().equals("private");
        var hiddenOutput = recipe(List.of(visible), RecipeIngredient.Role.INGREDIENT, privateItem);
        var hiddenInput = recipe(List.of(privateItem), RecipeIngredient.Role.INGREDIENT, visible);
        var hiddenStation = new DisplayRecipe("example:station", new RecipeWorkstation("example:bench", privateItem, null),
                RecipeLayout.page("标题", "crafting"), List.of(), List.of(new RecipeResult(visible, 1, 24, null)),
                List.of(), null, null);
        var permissionDenied = new DisplayRecipe("example:permission", station, RecipeLayout.page("标题", "crafting"),
                List.of(), List.of(new RecipeResult(privateItem, 1, 24, null)), List.of(), "private.view", null);

        var exportedAliases = new LinkedHashMap<String, String>();
        for (var source : List.of(hiddenOutput, hiddenInput, hiddenStation)) {
            var entry = new RecipeEntry("example", null, source, () -> true);
            assertNull(PublicRecipeCatalog.canonicalRecipe(
                    PublicRecipeCatalog.visibleEntry(entry, permission -> true, allowed), snapshot, exportedAliases));
        }
        assertNull(PublicRecipeCatalog.canonicalRecipe(PublicRecipeCatalog.visibleEntry(
                new RecipeEntry("example", null, permissionDenied, () -> true), permission -> false, item -> true), snapshot, exportedAliases));
        assertTrue(exportedAliases.isEmpty());
    }

    @Test
    void sourceVisibilityIsCheckedBeforeCanonicalNamespaceIdentity() {
        var sourceItem = RecipeItem.of("customfishing", "customfishing:diamond");
        var canonical = RecipeItem.of("minecraft:diamond");
        var snapshot = aliases(Map.of(sourceItem, canonical));
        var source = recipe(List.of(sourceItem), RecipeIngredient.Role.INGREDIENT, sourceItem);
        var entry = new RecipeEntry("customfishing", null, source, () -> true);
        var checked = new java.util.ArrayList<RecipeItem>();

        var published = PublicRecipeCatalog.canonicalRecipe(PublicRecipeCatalog.visibleEntry(entry, permission -> true, item -> {
            checked.add(item);
            return !item.equals(canonical);
        }), snapshot, new LinkedHashMap<>());

        assertNotNull(published);
        assertFalse(checked.contains(canonical));
        assertEquals(canonical.id(), published.results().getFirst().item().id());
    }

    private static ExternalRecipeSnapshot aliases(Map<RecipeItem, RecipeItem> mappings) {
        Map<Key, Key> aliases = new LinkedHashMap<>();
        Map<Key, RecipeItem> items = new LinkedHashMap<>();
        mappings.forEach((source, canonical) -> {
            Key key = ExternalRecipeSnapshot.key(canonical);
            aliases.put(ExternalRecipeSnapshot.key(source), key);
            items.put(key, canonical);
        });
        return new ExternalRecipeSnapshot(items, Map.of(), Map.of(), Map.of(), Map.of(), List.of(),
                SearchIndex.fromNames(Map.of()), ItemIdentityIndex.EMPTY, aliases);
    }

    private static RecipeItem detailedItem(String provider, String id) {
        return new RecipeItem(provider, id, new TestStack(), "配方名称", List.of("配方说明"),
                Map.of("zh_CN", "本地化名称", "en_US", "Localized name"),
                List.of(LocalizedText.of(Map.of("zh_CN", "本地化说明", "en_US", "Localized lore"))));
    }

    private static void assertPresentation(RecipeItem source, RecipeItem published) {
        assertEquals(source.name(), published.name());
        assertEquals(source.lore(), published.lore());
        assertEquals(source.localizedNames(), published.localizedNames());
        assertEquals(source.localizedLore(), published.localizedLore());
        assertArrayEquals(source.icon().serializeAsBytes(), published.icon().serializeAsBytes());
    }

    private static final class TestStack extends ItemStack {
        @Override public Material getType() { return Material.PAPER; }
        @Override public byte[] serializeAsBytes() { return new byte[]{1, 2, 3}; }
        @Override public TestStack clone() { return new TestStack(); }
        @Override public int hashCode() { return 1; }
        @Override public boolean equals(Object other) { return other instanceof TestStack; }
    }
}
