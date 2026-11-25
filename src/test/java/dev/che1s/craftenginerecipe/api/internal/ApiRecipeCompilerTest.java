package dev.che1s.craftenginerecipe.api.internal;

import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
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

    private static LocalizedText text(String chinese, String english) {
        return LocalizedText.of(Map.of("zh_CN", chinese, "en_US", english));
    }
}
