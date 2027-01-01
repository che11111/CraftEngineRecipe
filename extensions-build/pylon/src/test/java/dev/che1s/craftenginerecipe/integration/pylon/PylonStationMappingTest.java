package dev.che1s.craftenginerecipe.integration.pylon;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PylonStationMappingTest {
    @Test
    void vanillaRecipeTypesUseCerWorkstationIds() {
        assertEquals("minecraft:crafting", PylonRecipeSource.vanillaStationId("minecraft:crafting_shaped"));
        assertEquals("minecraft:crafting", PylonRecipeSource.vanillaStationId("minecraft:crafting_shapeless"));
        assertEquals("minecraft:smelting", PylonRecipeSource.vanillaStationId("minecraft:smelting"));
        assertEquals("minecraft:campfire_cooking", PylonRecipeSource.vanillaStationId("minecraft:campfire_cooking"));
        assertEquals("minecraft:smithing", PylonRecipeSource.vanillaStationId("minecraft:smithing_trim"));
    }

    @Test
    void vanillaIconsMatchTheirWorkstations() {
        assertEquals("minecraft:brewing_stand", PylonStations.icon("minecraft:brewing", null, null).id());
        assertEquals("minecraft:smithing_table", PylonStations.icon("minecraft:smithing", null, null).id());
    }

    @Test
    void allPylonStationsAreListedOnceAndTranslated() throws Exception {
        var ids = yaml("workstation-presets.yml").getMapList("navigation").stream()
                .map(entry -> entry.get("id").toString()).toList();
        assertEquals(32, ids.size());
        assertEquals(ids.size(), ids.stream().distinct().count());
        assertTrue(ids.contains("pylon:condensation_separator"));
        for (String locale : List.of("en_US", "zh_CN", "zh_TW")) {
            var lang = yaml("lang/" + locale + ".yml");
            for (String id : ids) {
                assertTrue(lang.isString("station." + id.substring("pylon:".length())), locale + " " + id);
            }
            for (String key : List.of("chance", "fluid-batch", "steam", "coolant")) {
                assertTrue(lang.getString("process." + key, "").contains("{value}"), locale + " " + key);
            }
            assertTrue(lang.isString("process.condensation"));
            assertTrue(lang.isString("process.oil"));
        }
    }

    private YamlConfiguration yaml(String path) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + path)) {
            assertNotNull(input, path);
            var yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            return yaml;
        }
    }

    @Test
    void pylonProcessTypesKeepTheirOwnWorkstations() {
        assertNull(PylonRecipeSource.vanillaStationId("pylon:assembling"));
        assertNull(PylonRecipeSource.vanillaStationId("pylon:smeltery"));
    }

    @Test
    void vanillaRecipesUseCerNativePagesAndSlots() {
        assertEquals("crafting", PylonRecipeSource.nativePage("minecraft:crafting_shaped"));
        assertEquals("campfire", PylonRecipeSource.nativePage("minecraft:campfire_cooking"));
        assertEquals(10, PylonRecipeSource.nativeInputSlot("minecraft:crafting", 0, 0));
        assertEquals(30, PylonRecipeSource.nativeInputSlot("minecraft:crafting", 8, 0));
        assertEquals(14, PylonRecipeSource.nativeInputSlot("minecraft:smelting", 0, 0));
        assertEquals(22, PylonRecipeSource.nativeInputSlot("minecraft:campfire_cooking", 0, 0));
        assertEquals(25, PylonRecipeSource.nativeOutputSlot("minecraft:smelting", 0));
    }
}
