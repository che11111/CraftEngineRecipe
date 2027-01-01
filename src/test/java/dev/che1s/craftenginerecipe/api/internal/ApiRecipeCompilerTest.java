package dev.che1s.craftenginerecipe.api.internal;

import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ApiRecipeCompilerTest {
    @Test
    void oneCompiledSnapshotRetainsEveryViewersItemLoreNoteAndStationLanguage() {
        LocalizedText stationName = text("工作台", "Workbench");
        LocalizedText itemName = text("物品", "Item");
        LocalizedText itemLore = text("物品说明", "Item details");
        LocalizedText noteName = text("提示", "Note");
        LocalizedText noteLore = text("提示说明", "Note details");
        ApiItem item = new ApiItem("minecraft:stick", itemName, List.of(itemLore), 2);
        ApiRecipe source = new ApiRecipe("localized", new ApiItem("minecraft:crafting_table", stationName),
                List.of(item), List.of(item), new ApiNote(noteName, List.of(noteLore)));
        var recipe = ApiRecipeCompiler.compile("test", source, "zh_CN").display();

        // 保留编译时回退值的兼容性，切换查看者时无需重新编译。
        assertEquals("工作台", recipe.workstation().name());
        assertEquals("Workbench", recipe.workstation().localizedName("en_US"));
        assertEquals("工作台", recipe.workstation().localizedName("zh_CN"));
        for (RecipeItem rendered : List.of(recipe.ingredients().getFirst().choices().getFirst(),
                recipe.results().getFirst().item())) {
            assertEquals("物品", rendered.name());
            assertEquals("Item", rendered.localizedName("en_US"));
            assertEquals(List.of("Item details"), rendered.localizedLore("en_US"));
            assertEquals(List.of("物品说明"), rendered.localizedLore("zh_CN"));
            assertEquals("Item", rendered.localizedName("fr_FR"));
        }
        RecipeItem note = recipe.ingredients().stream()
                .filter(ingredient -> ingredient.role() == RecipeIngredient.Role.INFO)
                .findFirst().orElseThrow().choices().getFirst();
        assertEquals("Note", note.localizedName("en_US"));
        assertEquals(List.of("Note details"), note.localizedLore("en_US"));
        assertEquals(List.of("提示说明"), note.localizedLore("zh_CN"));
        assertThrows(UnsupportedOperationException.class, () -> note.localizedLore().clear());
    }

    @Test
    void acceptsItemAddressesForApiStationsInputsAndResults() {
        var station = new ApiItem("cer-item:slimefun/ENHANCED_CRAFTING_TABLE");
        var variants = List.of(new ApiItem("cer-item:minecraft/minecraft:diamond"),
                new ApiItem("minecraft:diamond"));
        var source = new ApiRecipe("example", station, variants, List.of(new ApiItem("cer-item:customfishing/Fish.A")));
        var page = ApiRecipeCompiler.compile("example", source, "en_US").display();
        assertEquals("ENHANCED_CRAFTING_TABLE", page.workstation().name());
        assertEquals(station.identity(), ExternalRecipeSnapshot.identity(Key.of(page.workstation().id())));
        assertEquals(station.identity(), page.workstation().icon());
        assertTrue(page.ingredients().stream().allMatch(entry ->
                entry.choices().getFirst().equals(RecipeItem.of("minecraft:diamond"))));
        assertEquals(RecipeItem.of("customfishing", "Fish.A"), page.results().getFirst().item());
        for (String id : List.of("cer-item:craftengine/press:table", "press:table")) {
            var namespaced = new ApiRecipe("example", new ApiItem(id), List.of(), variants);
            assertEquals("press:table", ApiRecipeCompiler.compile("example", namespaced, "en_US").display().workstation().id());
        }
        assertThrows(IllegalArgumentException.class, () -> new ApiItem("cer-item:slimefun/"));
        assertThrows(IllegalArgumentException.class, () -> new ApiItem("fish"));
    }

    @Test
    void existingConstructorsAndMissingOverridesKeepTheirOriginalSemantics() {
        RecipeItem ordinary = new RecipeItem("minecraft", "minecraft:stick", null, null, null);
        assertNull(ordinary.localizedName("en_US"));
        assertNull(ordinary.localizedLore("en_US"));
        RecipeItem cleared = new RecipeItem("minecraft", "minecraft:stick", null, "", List.of(), Map.of());
        assertEquals("", cleared.localizedName("en_US"));
        assertEquals(List.of(), cleared.localizedLore("en_US"));
        RecipeWorkstation workstation = new RecipeWorkstation("test:station", ordinary, "Original");
        assertEquals("Original", workstation.localizedName("zh_CN"));
    }

    @Test
    void fallbackPreservesItemActionsAndLocalizedTextAcrossAChangeInArtwork() {
        var base = RecipeItem.of("minecraft:stone");
        var oversizedIcon = RecipeItem.of("minecraft:gold_block");
        var station = new RecipeWorkstation("test:station", base, "Press", text("压机", "Press"), oversizedIcon, QueryPolicy.NONE);
        var title = text("<shift:-8><image:test:old>", "Custom title");
        var custom = new RecipeLayout(6, RecipeLayout.JSON_TITLE_PREFIX + "{}", 0, 1, 2, 3, 4, List.of(), false, null, title);
        var first = new RecipeIngredient(List.of(base, oversizedIcon), 12, 6, RecipeIngredient.Role.TOOL, QueryPolicy.NONE);
        var info = new RecipeIngredient(List.of(base), 1, 7, RecipeIngredient.Role.INFO, QueryPolicy.NONE);
        var result = new RecipeResult(base, 2, 8, "result note", ignored -> List.of(), QueryPolicy.NONE);
        var source = new DisplayRecipe("test:example", station, custom, List.of(first, info), List.of(result),
                List.of("Description"), "test.view", player -> true);

        var target = DefaultRecipePage.select(source);
        assertEquals(DefaultRecipePage.GRID_2X2_2X2, target);
        var mapped = target.apply(source);
        assertTrue(mapped.layout().automatic());
        assertEquals(target, DefaultRecipePage.fromLayout(mapped.layout()));
        assertNull(mapped.layout().title());
        assertEquals("压机", mapped.layout().localizedTitle("zh_CN"));
        assertEquals("Custom title", mapped.layout().localizedTitle("en_US"));
        assertEquals(base, mapped.workstation().recipeIcon());
        assertEquals(QueryPolicy.NONE, mapped.workstation().query());
        assertEquals(List.of(base, oversizedIcon), mapped.ingredients().getFirst().choices());
        assertEquals(RecipeIngredient.Role.TOOL, mapped.ingredients().getFirst().role());
        assertEquals(RecipeIngredient.Role.INFO, mapped.ingredients().getLast().role());
        assertEquals(-1, mapped.ingredients().getLast().slot());
        assertEquals(12, mapped.ingredients().getFirst().amount());
        assertEquals(QueryPolicy.NONE, mapped.ingredients().getFirst().query());
        assertSame(result.viewerLore(), mapped.results().getFirst().viewerLore());
        assertEquals("result note", mapped.results().getFirst().note());
        assertEquals(QueryPolicy.NONE, mapped.results().getFirst().query());
        assertEquals("test.view", mapped.permission());
        assertSame(source.visibility(), mapped.visibility());
        assertEquals(DefaultRecipePage.GRID_2X2_2X2.noteSlot(), mapped.layout().informationSlot());
        assertEquals(source.description(), mapped.description());
    }

    private static LocalizedText text(String chinese, String english) {
        return LocalizedText.of(Map.of("zh_CN", chinese, "en_US", english));
    }
}
