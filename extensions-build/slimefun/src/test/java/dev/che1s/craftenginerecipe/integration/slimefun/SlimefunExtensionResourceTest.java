package dev.che1s.craftenginerecipe.integration.slimefun;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlimefunExtensionResourceTest {
    @Test
    void packagesDefinitionTranslationsAndWorkstationPresets() throws Exception {
        YamlConfiguration extension = yaml("extension.yml");
        assertEquals("slimefun", extension.getString("id"));
        assertEquals("1.2.0.5", extension.getString("version"));
        assertTrue(extension.getStringList("resource-packs").contains("cer_slimefun_gui"));
        assertEquals(List.of("minecraft:slime_block"),
                extension.getStringList("integration-button.icons"));

        for (String locale : extension.getStringList("supported-languages")) {
            assertNotNull(resource("lang/" + locale + ".yml"), locale);
            assertNotNull(yaml("lang/" + locale + ".yml").getString("note.amount"), locale);
        }
        assertEquals("<white>粘液科技·{station}</white>",
                yaml("lang/zh_CN.yml").getString("recipe.station-title"));
        YamlConfiguration presets = yaml("workstation-presets.yml");
        assertTrue(presets.getMapList("navigation").stream()
                .anyMatch(entry -> "slimefun:enhanced_crafting_table".equals(entry.get("id"))));
        YamlConfiguration categoryPresets = yaml("category-presets.yml");
        assertTrue(categoryPresets.getMapList("presets").stream()
                .anyMatch(entry -> "slimefun".equals(entry.get("id"))
                        && "player".equals(entry.get("visibility"))
                        && Boolean.TRUE.equals(entry.get("sort-by-namespace"))
                        && Boolean.TRUE.equals(entry.get("hide-items-without-recipes"))));

        YamlConfiguration resourcePack = yaml("resourcepack/cer_slimefun_gui/pack.yml");
        assertEquals("cer_slimefun_gui", resourcePack.getString("namespace"));
        assertEquals("0.5.0", resourcePack.getString("version"));
        assertEquals("cer_slimefun_gui:gui/recipe_slimefun_3x3.png", yaml(
                "resourcepack/cer_slimefun_gui/configuration/gui.yml")
                .getString("images.cer_slimefun_gui:recipe_gui_3x3.file"));
        assertEquals(13, yaml("resourcepack/cer_slimefun_gui/configuration/gui.yml")
                .getInt("images.cer_slimefun_gui:recipe_gui_3x3.ascent"));
        assertEquals("cer_slimefun_gui:gui/recipe_slimefun_6x6.png", yaml(
                "resourcepack/cer_slimefun_gui/configuration/gui.yml")
                .getString("images.cer_slimefun_gui:recipe_gui_6x6.file"));
        assertEquals(13, yaml("resourcepack/cer_slimefun_gui/configuration/gui.yml")
                .getInt("images.cer_slimefun_gui:recipe_gui_6x6.ascent"));
        for (String gui : List.of("recipe_slimefun_3x3.png", "recipe_slimefun_6x6.png")) {
            try (InputStream input = resource("resourcepack/cer_slimefun_gui/resourcepack/assets/"
                    + "cer_slimefun_gui/textures/gui/" + gui)) {
                var image = ImageIO.read(input);
                assertNotNull(image, gui);
                assertEquals(256, image.getWidth(), gui);
                assertEquals(256, image.getHeight(), gui);
            }
        }
        assertNull(getClass().getClassLoader().getResource(
                "resourcepack/cer_slimefun_gui/resourcepack/assets/cer_slimefun_gui/items"));
        assertNull(getClass().getClassLoader().getResource(
                "resourcepack/cer_slimefun_gui/resourcepack/assets/cer_slimefun_gui/models"));
        assertNull(getClass().getClassLoader().getResource(
                "resourcepack/cer_slimefun_gui/resourcepack/assets/minecraft/items/crafting_table.json"));
        assertNull(getClass().getClassLoader().getResource(
                "resourcepack/cer_slimefun_gui/resourcepack/assets/slimefun/textures/"
                        + "slimefun/technical_components/basic_circuit_board.png"));
        assertNull(getClass().getClassLoader().getResource("slimefun-model-index.yml"));
        assertNull(getClass().getClassLoader().getResource(
                "slimefun-item-models.generated.yml"));
    }

    private InputStream resource(String path) {
        InputStream input = getClass().getClassLoader().getResourceAsStream(path);
        assertNotNull(input, path);
        return input;
    }

    private YamlConfiguration yaml(String path) throws Exception {
        try (InputStream input = resource(path)) {
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
        }
    }

}
