package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CatalogInputsTest {
    @Test void miningANaturallyGeneratedBlockDoesNotRequireTheBlockInInventory() {
        var ore = RecipeItem.of("minecraft:iron_ore");
        var block = new RecipeIngredient(List.of(ore), 1, 6, RecipeIngredient.Role.INGREDIENT);
        var additive = new RecipeIngredient(List.of(RecipeItem.of("minecraft:coal")), 1, 7, RecipeIngredient.Role.INGREDIENT);
        for (String stationId : List.of("minecraft_worldgen:natural_generation", "craftengine_worldgen:natural_generation",
                "example:press")) {
            var station = new RecipeWorkstation(stationId, ore, "Station");
            var layout = new RecipeLayout(6, "Test", -1, -1, -1, -1, -1);
            var recipe = new DisplayRecipe("example:iron_ore", station, layout, List.of(block, additive),
                    List.of(new RecipeResult(ore, 1, 42, null)), List.of(), null, null);
            assertEquals(stationId.equals("example:press"), Catalog.isCraftingInput(recipe, block), stationId);
            assertTrue(Catalog.isCraftingInput(recipe, additive), stationId);
        }
    }

    @Test void treeProductsRemainSearchableAndOnlyFixedYieldsCountTowardCraftingPlans() {
        var log = RecipeItem.of("minecraft:oak_log");
        var leaves = RecipeItem.of("minecraft:oak_leaves");
        var results = List.of(new RecipeResult(log, 1, 5, null), new RecipeResult(leaves, 1, 6, null));
        for (String id : List.of("minecraft:tree_growth", "example:press")) {
            var station = new RecipeWorkstation(id, log, "Station");
            var layout = new RecipeLayout(6, "Test", -1, -1, -1, -1, -1);
            var recipe = new DisplayRecipe("example:oak", station, layout, List.of(), results, List.of(), null, null);
            var products = Catalog.products(recipe);
            String logId = CerItemId.format(log);
            String leafId = CerItemId.format(leaves);
            assertEquals(List.of(logId, leafId), products.outputs());
            assertEquals(id.equals("minecraft:tree_growth") ? Map.of() : Map.of(logId, 1L, leafId, 1L), products.yields());
        }
    }

    @Test void recipeTitlesReplaceTheSourceWorkstationNameWithItsLocalizedName() {
        assertEquals("Vanilla·Crafting Table",
                Catalog.replaceWorkstationTitle("原版·工作台", "原版·工作台", "Vanilla·Crafting Table"));
        assertEquals("<white>Vanilla·Crafting Table</white>",
                Catalog.replaceWorkstationTitle(
                        "<white>原版·工作台</white>", "原版·工作台", "Vanilla·Crafting Table"));
        assertEquals("Custom Recipe",
                Catalog.replaceWorkstationTitle("Custom Recipe", "原版·工作台", "Vanilla·Crafting Table"));
        assertEquals("原版·工作台",
                Catalog.replaceWorkstationTitle("原版·工作台", "原版·工作台", "原版·工作台"));
    }
}
