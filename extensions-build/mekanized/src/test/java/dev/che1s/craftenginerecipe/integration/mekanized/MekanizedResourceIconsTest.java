package dev.che1s.craftenginerecipe.integration.mekanized;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class MekanizedResourceIconsTest {
    private static final String ASSETS = "/resourcepack/cer_mekanized/resourcepack/assets/cer_mekanized/";

    @Test
    void everyResourceHasAnItemModelAndABakedSprite() throws IOException {
        assertEquals(92, MekanizedResourceIcons.MODELS.size());
        for (var entry : MekanizedResourceIcons.MODELS.entrySet()) {
            String id = entry.getKey();
            assertEquals("cer_mekanized:" + id, entry.getValue().toString());
            String modelId = "cer_mekanized:item/" + id;
            var definition = json("items/" + id).getAsJsonObject("model");
            assertEquals("minecraft:model", definition.get("type").getAsString());
            assertEquals(modelId, definition.get("model").getAsString());
            var model = json("models/item/" + id);
            assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            assertEquals(modelId, model.getAsJsonObject("textures").get("layer0").getAsString());
            var icon = image(id);
            assertEquals(16, icon.getWidth());
            assertEquals(16, icon.getHeight());
            assertTrue((icon.getRGB(5, 5) >>> 24) > 0, id);
        }
    }

    @Test
    void preservesSlurryAndFluidColorsAndLeavesRealBucketsAndUnknownResourcesAlone() throws IOException {
        assertEquals(0xb1a48327, image("resource/mekanized/dirty_gold").getRGB(5, 5));
        assertEquals(0xb1f2cd67, image("resource/mekanized/clean_gold").getRGB(5, 5));
        assertEquals(0xe7aac232, image("resource/mekanized/fluid/bioethanol").getRGB(5, 5));
        assertNull(MekanizedResourceIcons.MODELS.get("mekanized:bioethanol_bucket"));
        assertNull(MekanizedResourceIcons.MODELS.get("tag/mekanized/ores"));
        assertNull(MekanizedResourceIcons.MODELS.get("resource/mekanized/unknown"));
    }

    private static JsonObject json(String path) throws IOException {
        try (var reader = new InputStreamReader(resource(path + ".json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static BufferedImage image(String id) throws IOException {
        try (var stream = resource("textures/item/" + id + ".png")) {
            return ImageIO.read(stream);
        }
    }

    private static InputStream resource(String path) {
        var stream = MekanizedResourceIconsTest.class.getResourceAsStream(ASSETS + path);
        assertNotNull(stream, path);
        return stream;
    }
}
