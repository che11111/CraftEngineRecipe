package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaticSiteResourcesTest {
    @Test
    void exportedScriptsAndStylesMatchTheSourceTree(@TempDir Path site) throws IOException {
        Path source = Path.of("src/main/resources/site");
        StaticSite.copyBundledAssets(site);
        var files = scriptsAndStyles(source);
        assertEquals(files, scriptsAndStyles(site));
        for (Path file : files) {
            assertEquals(-1L, Files.mismatch(source.resolve(file), site.resolve(file)), file.toString());
        }
    }

    @Test
    void customFaviconKeepsDefaultLogoAndPublishesBothImages(@TempDir Path base) throws IOException {
        Path site = Files.createDirectory(base.resolve("site"));
        StaticSite.copyBundledAssets(site);
        Files.createDirectories(site.resolve("data"));
        Files.writeString(site.resolve("data/recipes.js"), "");
        Files.createDirectories(site.resolve("assets/fonts"));
        Files.writeString(site.resolve("assets/fonts/fonts.css"), "");
        Path source = Files.write(base.resolve("服务器图标.ICO"), new byte[]{0, 0, 1, 0});
        var settings = new org.bukkit.configuration.file.YamlConfiguration();
        settings.set("website.favicon", source.getFileName().toString());
        SiteBranding.read(settings).installImages(base, site);
        assertEquals(-1L, Files.mismatch(source, site.resolve("assets/favicon.ico")));
        String html = Files.readString(site.resolve("index.html"));
        assertTrue(html.contains("src=\"assets/CraftEngineRecipe.png\""));
        assertTrue(html.contains("href=\"assets/favicon.ico\""));
        var plan = FtpSitePlan.build(site);
        var icon = plan.assets().stream().filter(asset -> asset.path().endsWith(".ico")).findFirst().orElseThrow();
        assertTrue(plan.index().contains("href=\"" + icon.path() + "\""));
    }

    private static Set<Path> scriptsAndStyles(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile)
                    .map(root::relativize)
                    .filter(path -> path.toString().endsWith(".js") || path.toString().endsWith(".css"))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    @Test
    void entryPageCanLoadBundledAssetsFromTheirPublicPaths(@TempDir Path site) throws Exception {
        StaticSite.copyBundledAssets(site);
        String html = Files.readString(site.resolve("index.html"));
        var links = Pattern.compile("(?:src|href)=\"([^\"#]+)\"").matcher(html);
        var generated = Set.of("data/recipes.js", "assets/fonts/fonts.css");
        while (links.find()) {
            String path = links.group(1);
            if (!generated.contains(path)) {
                assertTrue(Files.isRegularFile(site.resolve(path)), path);
            }
        }
    }

    @Test
    void animatedIconsArePublishedAsLoopingPngsAndPreserveAlphaAndTiming(@TempDir Path site) throws Exception {
        Files.createDirectories(site.resolve("textures"));
        var first = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        var second = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        var firstGraphics = first.createGraphics();
        firstGraphics.setColor(new java.awt.Color(255, 0, 0, 144));
        firstGraphics.fillRect(1, 1, 7, 14);
        firstGraphics.setColor(new java.awt.Color(0, 0, 255, 194));
        firstGraphics.fillRect(8, 1, 7, 14);
        firstGraphics.dispose();
        var secondGraphics = second.createGraphics();
        secondGraphics.setColor(new java.awt.Color(0, 255, 0, 114));
        secondGraphics.fillRect(1, 1, 7, 14);
        secondGraphics.setColor(new java.awt.Color(255, 255, 0, 163));
        secondGraphics.fillRect(8, 1, 7, 14);
        secondGraphics.dispose();
        Path file = Path.of(StaticSite.writeTexture(site,
                new PackAssets.IconImage(List.of(first, second), List.of(2, 10))));
        assertTrue(file.toString().endsWith(".png"));
        byte[] bytes = Files.readAllBytes(site.resolve(file));
        assertEquals((byte) 0x89, bytes[0]);
        assertEquals("PNG", new String(bytes, 1, 3, java.nio.charset.StandardCharsets.US_ASCII));
        var chunks = pngChunks(bytes);
        var animation = chunks.stream().filter(chunk -> chunk.type().equals("acTL")).findFirst().orElseThrow();
        assertEquals(2, int32(animation.data(), 0));
        assertEquals(0, int32(animation.data(), 4), "zero plays means loop forever");
        var controls = chunks.stream().filter(chunk -> chunk.type().equals("fcTL")).toList();
        assertEquals(2, controls.size());
        double[] expectedMilliseconds = {100, 500};
        for (int index = 0; index < controls.size(); index++) {
            byte[] control = controls.get(index).data();
            int numerator = uint16(control, 20);
            int denominator = uint16(control, 22);
            assertEquals(expectedMilliseconds[index], 1000.0 * numerator / denominator, 0.001);
        }
        assertEquals(1, chunks.stream().filter(chunk -> chunk.type().equals("IDAT")).count());
        assertEquals(1, chunks.stream().filter(chunk -> chunk.type().equals("fdAT")).count());

        BufferedImage firstFrame = javax.imageio.ImageIO.read(site.resolve(file).toFile());
        assertEquals(196, visiblePixels(firstFrame));
        assertEquals(144, firstFrame.getRGB(2, 2) >>> 24);
        assertEquals(194, firstFrame.getRGB(9, 2) >>> 24);
    }

    private static int visiblePixels(BufferedImage image) {
        int visible = 0;
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++)
                if ((image.getRGB(x, y) >>> 24) != 0) visible++;
        return visible;
    }

    private record PngChunk(String type, byte[] data) {}

    private static List<PngChunk> pngChunks(byte[] png) {
        var chunks = new java.util.ArrayList<PngChunk>();
        int offset = 8;
        while (offset + 12 <= png.length) {
            int length = int32(png, offset);
            String type = new String(png, offset + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
            byte[] data = java.util.Arrays.copyOfRange(png, offset + 8, offset + 8 + length);
            chunks.add(new PngChunk(type, data));
            offset += length + 12;
        }
        assertEquals(png.length, offset);
        return chunks;
    }

    private static int int32(byte[] value, int offset) {
        return (value[offset] & 255) << 24
                | (value[offset + 1] & 255) << 16
                | (value[offset + 2] & 255) << 8
                | value[offset + 3] & 255;
    }

    private static int uint16(byte[] value, int offset) {
        return (value[offset] & 255) << 8 | value[offset + 1] & 255;
    }
}
