package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtensionResourceTest {
    @Test
    void providerAndManifestRequireOnlyTheLibHost() throws Exception {
        var provider = new KaleidoscopeRecipeSourceProvider();
        var dependencies = yaml("extension.yml").getMapList("dependencies.plugins");
        assertEquals(1, dependencies.size());
        var host = dependencies.getFirst();
        assertEquals("KaleidoscopeLib", provider.requiredPluginName());
        assertEquals("net.kaleidoscope.lib.bukkit.KaleidoscopeLibPlugin", provider.requiredPluginMainClass());
        assertEquals(provider.requiredPluginName(), host.get("name"));
        assertEquals(List.of(provider.requiredPluginMainClass()), host.get("main-classes"));
        assertEquals(Boolean.TRUE, host.get("primary"));
    }

    @Test
    void navigationIncludesEveryApplianceAndShipsLocalizedInstructions() throws Exception {
        var navigation = yaml("workstation-presets.yml").getMapList("navigation").stream()
                .map(row -> row.get("id").toString()).toList();
        var addons = List.of("threading", "grill", "oil_press", "shaker", "pressing_tub", "barrel", "freezer", "star_dust");
        assertEquals(15, navigation.size());
        assertEquals(navigation.size(), Set.copyOf(navigation).size());
        for (String type : addons) assertTrue(navigation.contains("kc:" + type), type);
        for (String locale : yaml("extension.yml").getStringList("supported-languages")) {
            var lang = yaml("lang/" + locale + ".yml");
            for (String id : navigation) {
                assertFalse(lang.getString("appliance." + id.substring(3), "").isBlank(), locale + " " + id);
            }
            for (String type : addons) {
                assertFalse(lang.getString("station." + type, "").isBlank(), locale + " " + type);
            }
            for (String key : List.of("cookbook.exact.title", "cookbook.exact.input", "cookbook.proportional.title",
                    "cookbook.proportional.input", "cookbook.proportional.yield")) {
                assertFalse(lang.getString(key, "").isBlank(), locale + " " + key);
            }
        }
    }

    @Test
    void packagesOwnLanguageAndInteractiveNoteModel() throws Exception {
        assertNotNull(resource("lang/zh_CN.yml"));
        assertNotNull(resource("lang/en_US.yml"));
        YamlConfiguration items = yaml("resourcepack/cer_kc_gui/configuration/items.yml");
        assertEquals("paper", items.getString("items.cer_kc_gui:note.material"));
        assertEquals("cer_kc_gui:item/note", items.getString("items.cer_kc_gui:note.model.path"));
        try (InputStream input = resource(
                "resourcepack/cer_kc_gui/resourcepack/assets/cer_kc_gui/textures/item/note.png")) {
            BufferedImage image = ImageIO.read(input);
            assertEquals(16, image.getWidth());
            assertEquals(16, image.getHeight());
            assertTrue(image.getColorModel().hasAlpha());
        }
    }

    @Test
    void eachSavedImageIdReferencesItsWorkstationTexture() throws Exception {
        var images = yaml("resourcepack/cer_kc_gui/configuration/gui.yml").getConfigurationSection("images");
        assertNotNull(images);
        for (String station : List.of("chopping_board", "millstone", "pot", "shawarma",
                "stockpot", "steamer", "teapot")) {
            String id = KaleidoscopeRecipeSource.backgroundImage("kc:" + station);
            String alias = id.replace(":standard_", ":");
            assertEquals(id, images.getString(alias + ".ref"));
            assertEquals(id.replace(":", ":gui/") + ".png", images.getString(id + ".file"));
        }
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
