package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ItemTintsTest {
    @Test
    void potionLiquidUsesTheStackColourOrPackDefaultAndLeavesTheBottleUntinted() throws Exception {
        var bottle = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        bottle.setRGB(1, 0, 0xffabcdef);
        try (var assets = new PackAssets()) {
            assets.add(Map.of(
                    "assets/minecraft/items/splash_potion.json", json("""
                            {"model":{"type":"model","model":"minecraft:item/splash_potion",
                             "tints":[{"type":"minecraft:potion","default":-13083194}]}}
                            """),
                    "assets/minecraft/models/item/splash_potion.json", json("""
                            {"textures":{"layer0":"test:item/liquid","layer1":"test:item/bottle"}}
                            """),
                    "assets/test/textures/item/liquid.png", png(solid(2, 1, 0xffffffff)),
                    "assets/test/textures/item/bottle.png", png(bottle)));
            for (Integer colour : java.util.Arrays.asList(null, 0xff0022, 0x0080ff)) {
                var icon = new Catalog.Icon(null, "minecraft:splash_potion", 0, "minecraft:splash_potion",
                        null, 16, colour);
                var image = assets.icon(icon);
                assertEquals(0xff000000 | (colour == null ? 0x385dc6 : colour), image.getRGB(0, 0));
                assertEquals(0xffabcdef, image.getRGB(1, 0));
            }
        }
    }

    @Test
    void grayscalePngUsesTheClientsRawSamplesBeforeConstantTint() throws Exception {
        var gray = new BufferedImage(1, 1, BufferedImage.TYPE_BYTE_GRAY);
        gray.getRaster().setSample(0, 0, 0, 92);
        try (var assets = new PackAssets()) {
            assets.add(Map.of(
                    "assets/test/items/pad.json", json("""
                            {"model":{"type":"model","model":"test:item/pad","tints":[
                             {"type":"constant","value":-9321636}]}}
                            """),
                    "assets/test/models/item/pad.json", json("""
                            {"textures":{"layer0":"test:block/pad"}}
                            """),
                    "assets/test/textures/block/pad.png", png(gray)));
            var image = assets.icon(new Catalog.Icon("test:pad", "minecraft:paper", 0, "test:pad"));
            assertEquals(ItemTints.multiply(0xff5c5c5c, 0x71c35c), image.getRGB(0, 0));
        }
    }

    @Test
    void selectedModelTintsGeneratedLayersAndPreservesUncolouredLayers() throws Exception {
        var overlay = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        overlay.setRGB(1, 0, 0xffabcdef);
        try (var assets = new PackAssets()) {
            assets.add(Map.of(
                    "assets/test/items/plant.json", json("""
                            {"model":{"type":"select","property":"display_context","cases":[
                            {"when":"gui","model":{"type":"model","model":"test:item/plant",
                            "tints":[{"type":"minecraft:constant","value":[0,1,0]}]}}]}}
                            """),
                    "assets/test/models/item/plant.json", json("""
                            {"textures":{"layer0":"test:block/gray","layer1":"test:block/overlay"}}
                            """),
                    "assets/test/textures/block/gray.png", png(solid(2, 1, 0x80d0d0d0)),
                    "assets/test/textures/block/overlay.png", png(overlay)));
            var image = assets.icon(new Catalog.Icon("test:plant", "minecraft:paper", 0, "test:plant"));
            assertNotNull(image);
            assertEquals(0x8000cf00, image.getRGB(0, 0)); // Java2D 以 8 位透明度混合颜色时会进行舍入。
            assertEquals(0xffabcdef, image.getRGB(1, 0));
            assertEquals(0x80d0d0d0, assets.texture("test:block/gray").getRGB(0, 0));
        }
    }

    @Test
    void grassUsesResourcePackClimateMapOnlyOnFacesWithTintIndex() throws Exception {
        var climate = solid(256, 256, 0xff8100ff);
        climate.setRGB(63, 159, 0xff008040); // 温度为 0.75，降水量为 0.5。
        try (var assets = new PackAssets()) {
            assets.add(Map.of(
                    "assets/test/items/cube.json", json("""
                            {"model":{"type":"model","model":"test:block/cube",
                            "tints":[{"type":"minecraft:grass","temperature":0.75,"downfall":0.5}]}}
                            """),
                    "assets/test/models/block/cube.json", json("""
                            {"textures":{"all":"test:block/white"},"elements":[
                             {"from":[0,0,0],"to":[8,16,16],"faces":{"south":{"texture":"#all","tintindex":0}}},
                             {"from":[8,0,0],"to":[16,16,16],"faces":{"south":{"texture":"#all"}}}]}
                            """),
                    "assets/test/textures/block/white.png", png(solid(16, 16, 0xffffffff)),
                    "assets/minecraft/textures/colormap/grass.png", png(solid(256, 256, 0xff0000ff))));
            assets.add(Map.of("assets/minecraft/textures/colormap/grass.png", png(climate)));
            var image = assets.icon(new Catalog.Icon("test:cube", "minecraft:paper", 0, "test:cube"));
            assertNotNull(image);
            assertEquals(0xff007339, image.getRGB(image.getWidth() / 4, image.getHeight() / 2));
            assertEquals(0xffe5e5e5, image.getRGB(3 * image.getWidth() / 4, image.getHeight() / 2));
        }
    }

    private static BufferedImage solid(int width, int height, int colour) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) image.setRGB(x, y, colour);
        return image;
    }

    private static byte[] png(BufferedImage image) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    private static byte[] json(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
