package dev.che1s.craftenginerecipe.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CerAddressTest {
    @Test
    void itemAddressesRequireTheirDeclaredPrefix() {
        assertFalse(CerItemId.isAddress("cer:info_icon"));
        RecipeItem item = RecipeItem.of("slimefun", "slimefun:grandmas_walking_stick");

        assertEquals("cer-item:slimefun/slimefun:grandmas_walking_stick", CerItemId.format(item));
        assertEquals(item, CerItemId.parse(CerItemId.format(item)));
        assertThrows(IllegalArgumentException.class, () -> CerItemId.parse("cer:slimefun/slimefun:grandmas_walking_stick"));
        assertFalse(CerItemId.isAddress("cer:slimefun/slimefun:grandmas_walking_stick"));
    }

    @Test
    void recipeStationAndLayoutAddressesKeepTheSourceSeparateFromTheNativeId() {
        CerAddress recipe = CerAddress.recipe("craftengine", "craftengine:smelting/minecraft/iron_ingot");
        CerAddress station = CerAddress.station("craftengine", "minecraft:smelting");
        CerAddress layout = CerAddress.layout("craftengine", "furnace/1");

        assertEquals("cer-recipe:craftengine/craftengine:smelting/minecraft/iron_ingot", recipe.toString());
        assertEquals("cer-station:craftengine/minecraft:smelting", station.toString());
        assertEquals("cer-layout:craftengine/furnace/1", layout.toString());
        assertEquals(recipe, CerAddress.parse(recipe.toString(), CerAddress.Kind.RECIPE));
        assertEquals(station, CerAddress.parse(station.toString(), CerAddress.Kind.STATION));
        assertEquals(layout.toString(), CerAddress.canonicalLayoutReference(layout.toString()));
        assertEquals("craftengine:furnace", CerAddress.canonicalLayoutReference("craftengine:furnace"));
    }

    @Test
    void rejectsAddressesWithoutBothSourceAndIdentifier() {
        assertThrows(IllegalArgumentException.class,
                () -> CerItemId.parse("cer-item:slimefun/"));
        assertThrows(IllegalArgumentException.class,
                () -> CerAddress.parse("cer-recipe:/craftengine:smelting", CerAddress.Kind.RECIPE));
        assertThrows(IllegalArgumentException.class,
                () -> CerAddress.recipe("Invalid Source", "craftengine:smelting"));
    }
}
