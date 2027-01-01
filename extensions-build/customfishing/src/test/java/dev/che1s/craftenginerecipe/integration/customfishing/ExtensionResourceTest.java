package dev.che1s.craftenginerecipe.integration.customfishing;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ExtensionResourceTest {
    private static final List<String> LOCALES = List.of(
            "en_US", "zh_CN", "zh_TW", "ja_JP", "ko_KR",
            "de_DE", "fr_FR", "es_ES", "ru_RU");

    @Test
    void declaresCustomFishingDependencyAndAllLanguages() throws Exception {
        YamlConfiguration extension = yaml("extension.yml");
        assertEquals("customfishing", extension.getString("id"));
        assertEquals("1.2.0.7", extension.getString("version"));
        assertEquals("星露谷钓鱼", extension.getString("names.zh_CN"));
        assertEquals("星露谷釣魚", extension.getString("names.zh_TW"));
        Map<?, ?> dependency = extension.getMapList("dependencies.plugins").getFirst();
        assertEquals("CustomFishing", dependency.get("name"));
        assertEquals("net.momirealms.customfishing.bukkit.BukkitBootstrap",
                ((List<?>) dependency.get("main-classes")).getFirst());
        assertEquals(LOCALES, extension.getStringList("supported-languages"));
        for (String locale : LOCALES) {
            assertNotNull(resource("lang/" + locale + ".yml"), locale);
        }
    }

    @Test
    void shipsOceanTextureAndRegistersItsFullSizeGlyph() throws Exception {
        String pack = "resourcepack/cer_cf_gui/";
        assertEquals(List.of("cer_cf_gui"), yaml("extension.yml").getStringList("resource-packs"));
        assertEquals("cer_cf_gui", yaml(pack + "pack.yml").getString("namespace"));
        var image = yaml(pack + "configuration/gui.yml").getConfigurationSection("images.cer_cf_gui:recipe_ocean_fishing");
        assertNotNull(image);
        assertEquals("cer_cf_gui:gui/recipe_ocean_fishing.png", image.getString("file"));
        assertEquals("minecraft:gui", image.getString("font"));
        assertEquals(256, image.getInt("height"));
        assertEquals(13, image.getInt("ascent"));
        try (var input = resource(pack + "resourcepack/assets/cer_cf_gui/textures/gui/recipe_ocean_fishing.png")) {
            assertNotNull(input);
            var texture = ImageIO.read(input);
            assertEquals(256, texture.getWidth());
            assertEquals(256, texture.getHeight());
            for (int slot : List.of(6, 24, 42, 43, 51, 52)) {
                int x = 8 + 18 * (slot % 9);
                int y = 18 + 18 * (slot / 9);
                assertEquals(0xff373737, texture.getRGB(x - 1, y + 8), "slot " + slot);
                assertEquals(0xff8b8b8b, texture.getRGB(x + 8, y + 8), "slot " + slot);
                assertEquals(0xffffffff, texture.getRGB(x + 16, y + 8), "slot " + slot);
            }
        }
    }

    @Test
    void packagesFishingLootWorkstations() throws Exception {
        assertEquals(List.of(
                "customfishing:fishing"
        ), yaml("workstation-presets.yml").getMapList("navigation").stream()
                .map(entry -> String.valueOf(entry.get("id")))
                .toList());
        assertEquals("customfishing", yaml("category-presets.yml").getMapList("presets")
                .getFirst().get("id"));
    }

    private InputStream resource(String path) {
        return getClass().getClassLoader().getResourceAsStream(path);
    }

    private YamlConfiguration yaml(String path) throws Exception {
        try (InputStream input = resource(path)) {
            assertNotNull(input, path);
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
        }
    }
}
