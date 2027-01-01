package dev.che1s.cerweb;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.zip.*;

import javax.imageio.ImageIO;

class PackAssetsTest {
    @TempDir Path root;

    @Test
    void selectsIndexedStringOrFallsBackToNumericModel() throws Exception {
        Path archive = root.resolve("compat.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(archive))) {
            add(out, "assets/minecraft/items/brick.json", json("""
                    {"model":{"type":"select","property":"minecraft:custom_model_data","index":1,
                      "cases":[{"when":["pylon:brick","pylon:other"],"model":{"type":"model","model":"pylon:item/brick"}}],
                      "fallback":{"type":"range_dispatch","property":"minecraft:custom_model_data",
                        "entries":[{"threshold":42,"model":{"type":"model","model":"slimefun:item/ingot"}}],
                        "fallback":{"type":"empty"}}}}
                    """));
            for (var id : List.of("pylon:item/brick", "slimefun:item/ingot")) {
                var path = id.split(":");
                add(out, "assets/" + path[0] + "/models/" + path[1] + ".json",
                        json("{\"textures\":{\"layer0\":\"" + id + "\"}}"));
                var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, path[0].equals("pylon") ? 0xff00ff00 : 0xffff0000);
                add(out, "assets/" + path[0] + "/textures/" + path[1] + ".png", png(image));
            }
        }
        try (var packs = new PackAssets()) {
            packs.add(archive);
            var pylon = new Catalog.Icon(null, "minecraft:brick", 42, "test:brick", null, 16, null,
                    List.of(), List.of("unused", "pylon:brick"));
            assertEquals(0xff00ff00, packs.icon(pylon).getRGB(0, 0));
            assertEquals(0xffff0000, packs.icon(new Catalog.Icon(null, "minecraft:brick", 42, "test:ingot")).getRGB(0, 0));
            assertEquals(0, packs.icon(new Catalog.Icon(null, "minecraft:brick", 0, "minecraft:brick")).getRGB(0, 0));
        }
    }

    @Test
    void mergedPackSelectsTheExactRuntimeModelAndLeavesVanillaFallbackAvailable() throws Exception {
        Path archive = root.resolve("slimefun.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(archive))) {
            add(
                    out,
                    "assets/minecraft/items/stick.json",
                    """
                    {"model":{"type":"minecraft:range_dispatch","property":"minecraft:custom_model_data",
                    "entries":[{"threshold":100,"model":{"type":"minecraft:model","model":"slimefun:item/cane"}}],
                    "fallback":{"type":"minecraft:model","model":"minecraft:item/stick"}}}
                    """
                            .getBytes(StandardCharsets.UTF_8));
            for (String id : new String[] {"minecraft:stick", "slimefun:cane"}) {
                String[] parts = id.split(":");
                add(
                        out,
                        "assets/" + parts[0] + "/models/item/" + parts[1] + ".json",
                        ("{\"textures\":{\"layer0\":\"" + parts[0] + ":item/" + parts[1] + "\"}}")
                                .getBytes(StandardCharsets.UTF_8));
                var img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
                img.setRGB(7, 9, parts[0].equals("minecraft") ? 0xff112233 : 0xffaabbcc);
                var bytes = new ByteArrayOutputStream();
                ImageIO.write(img, "png", bytes);
                add(
                        out,
                        "assets/" + parts[0] + "/textures/item/" + parts[1] + ".png",
                        bytes.toByteArray());
            }
        }
        try (var packs = new PackAssets()) {
            packs.add(archive);
            var custom =
                    packs.icon(new Catalog.Icon(null, "minecraft:stick", 100, "slimefun:cane"));
            var vanilla =
                    packs.icon(new Catalog.Icon(null, "minecraft:stick", 0, "minecraft:stick"));
            assertEquals(0xffaabbcc, custom.getRGB(7, 9));
            assertEquals(0xff112233, vanilla.getRGB(7, 9));
            assertNull(packs.texture("example:../../outside"));
        }
    }

    @Test
    void overflowingWorkstationFitsTheTwoSlotCanvasWithoutClippingItsEdges() throws Exception {
        Path model = root.resolve("assets/test/models/item/station.json");
        Files.createDirectories(model.getParent());
        Files.writeString(
                model,
                """
                {"display":{"gui":{"translation":[8,-8,0],"scale":[3,3,3]}},
                 "textures":{"front":"test:item/front"},
                 "elements":[{"from":[0,0,0],"to":[16,16,16],
                  "faces":{"south":{"texture":"#front","uv":[0,0,16,16]}}}]}
                """);
        Path png = root.resolve("assets/test/textures/item/front.png");
        Files.createDirectories(png.getParent());
        var pixels = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) pixels.setRGB(x, y, x == 0 || x == 15 ? 0xff00ff00
                    : x < 8 ? 0xffff0000 : 0xff0000ff);
        ImageIO.write(pixels, "png", png.toFile());
        try (var packs = new PackAssets()) {
            packs.add(root);
            var icon =
                    packs.icon(
                            new Catalog.Icon(
                                    "test:station", "minecraft:paper", 0, "cer:station", null, 32, null));
            assertNotNull(icon);
            assertEquals(256, icon.getWidth());
            assertTrue((icon.getRGB(0, 128) & 0xff00) > 0);
            assertTrue((icon.getRGB(255, 128) & 0xff00) > 0);
            assertTrue((icon.getRGB(32, 128) & 0xff0000) > 0);
            assertTrue((icon.getRGB(224, 128) & 0xff) > 0);
        }
    }

    @Test
    void generatedModelUsesObjectSpriteAndNeverShowsTheExplicitModelsCarrier() throws Exception {
        var sheet = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) sheet.setRGB(x, y, 0xffaabbcc);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(sheet, "png", bytes);
        try (var packs = new PackAssets()) {
            packs.add(Map.of(
                    "assets/minecraft/textures/item/nether_brick.png", bytes.toByteArray(),
                    "assets/test/items/mixed.json", json("""
                            {"model":{"type":"composite","models":[{"type":"model","model":"test:item/base"},
                             {"type":"model","model":"test:block/generated_glass"}]}}
                            """),
                    "assets/test/models/item/base.json", json("""
                            {"textures":{"layer0":"minecraft:item/nether_brick"}}
                            """),
                    "assets/test/items/glass.json", json("""
                            {"model":{"type":"model","model":"test:block/generated_glass"}}
                            """),
                    "assets/test/models/block/generated_glass.json", json("""
                            {"textures":{"all":{"sprite":"test:block/glass","force_translucent":true}},
                             "display":{"gui":{"rotation":[30,225,0],"scale":[0.625,0.625,0.625]}},
                             "elements":[{"from":[0,0,0],"to":[16,16,16],"faces":{
                             "north":{"texture":"#all"},"up":{"texture":"#all"},"east":{"texture":"#all"}}}]}
                            """),
                    "assets/test/textures/block/glass.png", bytes.toByteArray()));
            var glass = packs.icon(new Catalog.Icon("test:glass", "minecraft:nether_brick", 0, "test:glass"));
            assertNotNull(glass);
            assertEquals(256, glass.getWidth());
            assertEquals(0, glass.getRGB(0, 0));
            assertNotEquals(0, glass.getRGB(128, 76));
            var mixed = packs.icon(new Catalog.Icon("test:mixed", "minecraft:paper", 0, "test:mixed"));
            assertEquals(256, mixed.getWidth());
            assertEquals(0xffaabbcc, mixed.getRGB(0, 0));
            assertEquals(glass.getRGB(128, 76), mixed.getRGB(128, 76));
            assertNull(packs.icon(new Catalog.Icon("test:missing", "minecraft:nether_brick", 0, "test:missing")));
        }
    }

    @Test
    void generatedSpriteRespectsTranslationAndScaleOnOversizedCanvas() throws Exception {
        var texture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 3; x < 13; x++) texture.setRGB(x, y, 0xffd2ae76);
        var sprite = com.google.gson.JsonParser.parseString("""
                {"display":{"gui":{"scale":[2,2,2],"translation":[8,-8,0]}}}
                """).getAsJsonObject();
        var projected = ModelRenderer.sprite(sprite, texture, 32);
        assertEquals(256, projected.getWidth());
        for (int y = 0; y < projected.getHeight(); y++)
            for (int x = 0; x < projected.getWidth(); x++) {
                int expected = x >= 48 && x < 208 ? 0xffd2ae76 : 0;
                assertEquals(expected, projected.getRGB(x, y));
            }
    }

    @Test
    void mobHeadUsesEntitySkinInsteadOfTheSkullTemplatesSoulSandParticle() throws Exception {
        var zombie = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        var g = zombie.createGraphics();
        g.setColor(java.awt.Color.GREEN);
        g.fillRect(0, 0, 32, 16);
        g.dispose();
        var png = new ByteArrayOutputStream();
        ImageIO.write(zombie, "png", png);
        try (var packs = new PackAssets()) {
            packs.add(Map.of(
                    "assets/minecraft/items/zombie_head.json", json("""
                            {"model":{"type":"minecraft:special","base":"minecraft:item/template_skull",
                             "model":{"type":"minecraft:head","kind":"zombie"}}}
                            """),
                    "assets/minecraft/models/item/template_skull.json", json("""
                            {"display":{"gui":{"rotation":[30,45,0],"translation":[0,3,0]}},
                             "textures":{"particle":"minecraft:block/soul_sand"}}
                            """),
                    "assets/minecraft/textures/entity/zombie/zombie.png", png.toByteArray()));
            var icon = packs.icon(new Catalog.Icon(null, "minecraft:zombie_head", 0, "extension:mob_drop"));
            assertNotNull(icon);
            assertEquals(0, icon.getRGB(0, 0));
            assertTrue((icon.getRGB(128, 128) & 0xff00) > 0);
        }
    }

    @Test
    void decoratedPotSpecialModelRendersBothBodySidesAndItsRaisedNeck() throws Exception {
        var base = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        var graphics = base.createGraphics();
        graphics.setColor(java.awt.Color.RED);
        graphics.fillRect(0, 0, 32, 32);
        graphics.dispose();
        var side = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        graphics = side.createGraphics();
        graphics.setColor(java.awt.Color.GREEN);
        graphics.fillRect(0, 0, 16, 16);
        graphics.dispose();
        try (var packs = new PackAssets()) {
            packs.add(Map.of(
                    "assets/minecraft/items/decorated_pot.json", json("""
                            {"model":{"type":"minecraft:special","base":"minecraft:item/decorated_pot",
                             "model":{"type":"minecraft:decorated_pot"}}}
                            """),
                    "assets/minecraft/models/item/decorated_pot.json", json("""
                            {"display":{"gui":{"rotation":[30,45,0],"scale":[0.6,0.6,0.6]}},
                             "textures":{"particle":"minecraft:block/terracotta"}}
                            """),
                    "assets/minecraft/textures/entity/decorated_pot/decorated_pot_base.png", png(base),
                    "assets/minecraft/textures/entity/decorated_pot/decorated_pot_side.png", png(side)));
            var icon = packs.icon(new Catalog.Icon(null, "minecraft:decorated_pot", 0,
                    "pylon:manual_hydraulic_purifier", null, 16, null,
                    List.of(), List.of("pylon:manual_hydraulic_purifier")));
            assertNotNull(icon);
            assertEquals(0, icon.getRGB(0, 0));
            assertTrue(countPixels(icon, 0, 128, color -> color.getGreen() > 100) > 1000);
            assertTrue(countPixels(icon, 128, 256, color -> color.getGreen() > 100) > 1000);
            assertTrue(countPixels(icon, color -> color.getRed() > 100) > 1000);
            assertTrue((icon.getRGB(128, 28) & 0xff0000) > 0);
        }
    }

    @Test
    void bannerSpecialModelUsesItsDyeColorAndFrontPatternUvs() throws Exception {
        var banner = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 42; y++) {
            for (int x = 0; x < 42; x++) banner.setRGB(x, y, 0xffffffff);
        }
        for (int y = 0; y < 42; y++) {
            for (int x = 44; x < 52; x++) banner.setRGB(x, y, 0xff805020);
        }
        for (int y = 42; y < 44; y++) {
            for (int x = 0; x < 22; x++) banner.setRGB(x, y, 0xff805020);
        }
        var baseMask = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 42; y++) {
            for (int x = 0; x < 42; x++) baseMask.setRGB(x, y, 0xffffffff);
        }
        var stripe = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 25; y < 41; y++) {
            for (int x = 1; x < 1 + (y - 24); x++) stripe.setRGB(x, y, 0xffffffff);
        }
        try (var packs = new PackAssets()) {
            packs.add(Map.of(
                    "assets/minecraft/items/white_banner.json", json("""
                            {"model":{"type":"minecraft:special","base":"minecraft:item/template_banner",
                             "model":{"type":"minecraft:banner","color":"white"}}}
                            """),
                    "assets/minecraft/items/red_banner.json", json("""
                            {"model":{"type":"minecraft:special","base":"minecraft:item/template_banner",
                             "model":{"type":"minecraft:banner","color":"red"}}}
                            """),
                    "assets/minecraft/models/item/template_banner.json", json("""
                            {"display":{"gui":{"rotation":[30,20,0],"translation":[0,-3.25,0],
                             "scale":[0.5325,0.5325,0.5325]}},"textures":{"particle":"minecraft:block/oak_planks"}}
                            """),
                    "assets/minecraft/textures/entity/banner/banner_base.png", png(banner),
                    "assets/minecraft/textures/entity/banner/base.png", png(baseMask),
                    "assets/minecraft/textures/entity/banner/stripe_bottom.png", png(stripe)));

            var white = packs.icon(new Catalog.Icon(null, "minecraft:white_banner", 0, "minecraft:white_banner"));
            var patterned = packs.icon(new Catalog.Icon(null, "minecraft:red_banner", 0, "minecraft:red_banner",
                    null, 16, null, List.of(new Catalog.BannerLayer(
                            "minecraft:entity/banner/stripe_bottom", 0x00ff00))));
            assertNotNull(white);
            assertNotNull(patterned);
            assertTrue(countPixels(white, color -> color.getRed() > 180
                    && color.getGreen() > 180 && color.getBlue() > 180) > 0);
            assertTrue(countPixels(white, color -> color.getRed() > color.getGreen() * 1.25
                    && color.getGreen() > color.getBlue() * 1.2) > 0);
            assertTrue(countPixels(patterned, color -> color.getRed() > color.getGreen() * 1.3) > 0);
            assertTrue(countPixels(patterned, color -> color.getGreen() > color.getRed() * 1.3
                    && color.getGreen() > color.getBlue() * 1.3) > 0);
            assertTrue(countPixels(patterned, 0, patterned.getWidth() / 2,
                    color -> color.getGreen() > color.getRed() * 1.3)
                    > countPixels(patterned, patterned.getWidth() / 2, patterned.getWidth(),
                            color -> color.getGreen() > color.getRed() * 1.3));
        }
    }

    @Test
    void airAndEmptyModelsLeaveDecorativeSlotsTransparent() throws Exception {
        try (var packs = new PackAssets()) {
            packs.add(Map.of("assets/test/items/empty.json", json("{\"model\":{\"type\":\"minecraft:empty\"}}")));
            for (String id : new String[] {"minecraft:air", "test:empty"}) {
                var image = packs.icon(new Catalog.Icon(id, "minecraft:clock", 0, "display:timer"));
                assertNotNull(image);
                assertEquals(0, image.getRGB(8, 8));
            }
        }
    }

    @Test
    void animatedBlockModelKeepsEveryTextureFrameInPlayingOrder() throws Exception {
        var sheet = new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) sheet.setRGB(x, y, 0xffff0000);
        for (int y = 16; y < 32; y++)
            for (int x = 0; x < 16; x++) sheet.setRGB(x, y, 0xff00ff00);
        try (var packs = new PackAssets()) {
            packs.add(Map.of(
                    "assets/test/items/animated_fluid.json", json("""
                            {"model":{"type":"minecraft:model","model":"test:block/animated_fluid"}}
                            """),
                    "assets/test/models/block/animated_fluid.json", json("""
                            {"textures":{"fluid":"test:block/animated_fluid"},
                             "elements":[{"from":[0,0,0],"to":[16,16,16],
                              "faces":{"south":{"texture":"#fluid","uv":[0,0,16,16]}}}]}
                            """),
                    "assets/test/textures/block/animated_fluid.png", png(sheet),
                    "assets/test/textures/block/animated_fluid.png.mcmeta", json("""
                            {"animation":{"frametime":2,"frames":[1,0]}}
                            """)));
            var image = packs.iconImage(
                    new Catalog.Icon("test:animated_fluid", "minecraft:white_stained_glass",
                            0, "test:animated_fluid"));
            assertNotNull(image);
            assertEquals(2, image.frames().size());
            assertEquals(List.of(2, 2), image.frameTicks());
            int first = image.frames().getFirst().getRGB(128, 128);
            int second = image.frames().get(1).getRGB(128, 128);
            assertTrue((first & 0xff00) > (first & 0xff0000));
            assertTrue((second & 0xff0000) > (second & 0xff00));
            assertEquals(first, packs.icon(new Catalog.Icon(
                    "test:animated_fluid", "minecraft:white_stained_glass",
                    0, "test:animated_fluid")).getRGB(128, 128));
        }
    }

    private static byte[] json(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] png(BufferedImage image) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static long countPixels(BufferedImage image, java.util.function.Predicate<java.awt.Color> predicate) {
        return countPixels(image, 0, image.getWidth(), predicate);
    }

    private static long countPixels(BufferedImage image, int xStart, int xEnd,
            java.util.function.Predicate<java.awt.Color> predicate) {
        long count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = xStart; x < xEnd; x++) {
                int argb = image.getRGB(x, y);
                if ((argb >>> 24) != 0 && predicate.test(new java.awt.Color(argb, true))) count++;
            }
        }
        return count;
    }

    @Test
    void noVanillaDownloadUntilAcceptedAndLocalJarWorksOffline() throws Exception {
        assertNull(VanillaAssets.resolve(root, "", "26.3", false));
        Files.write(root.resolve("client.jar"), new byte[] {1});
        assertEquals(
                root.resolve("client.jar"),
                VanillaAssets.resolve(root, "client.jar", "26.3", false));
    }

    private static void add(ZipOutputStream out, String entry, byte[] data) throws Exception {
        out.putNextEntry(new ZipEntry(entry));
        out.write(data);
        out.closeEntry();
    }
}
