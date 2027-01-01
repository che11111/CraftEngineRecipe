package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class FtpSitePlanTest {
    @Test
    void changesOnlyAffectedObjectsAndKeepsRelativeUrlsValid(@TempDir Path site) throws Exception {
        for (String dir : new String[]{"assets/fonts", "assets/sounds", "css", "lang/zh_CN", "textures",
                "data", "data/item-data", "data/recipe-parts"}) {
            Files.createDirectories(site.resolve(dir));
        }
        String texture = "textures/" + sha("texture") + ".png";
        String animated = "textures/" + sha("animated") + ".gif";
        Files.writeString(site.resolve(texture), "texture");
        Files.writeString(site.resolve(animated), "animated");
        Files.writeString(site.resolve("index.html"), "<head><link href=\"css/site.css\"></head><a href=\"#browse\"></a>");
        Files.writeString(site.resolve("css/site.css"), "@import '../assets/fonts/font.css'; a{background:url('../" + texture + "#a')}");
        Files.writeString(site.resolve("assets/fonts/font.css"), "@font-face{src:url(test.woff2)}");
        Files.writeString(site.resolve("assets/fonts/test.woff2"), "font");
        Files.writeString(site.resolve("assets/sounds/test.ogg"), "sound");
        Files.writeString(site.resolve("data/graph-icons.js"), "offline");
        Files.writeString(site.resolve("lang/zh_CN/ui.js"), "one");
        Files.writeString(site.resolve("data/item-data/part-000.js"), "item data");
        Files.writeString(site.resolve("data/recipe-parts/part-000.js"), "recipe data");

        var first = FtpSitePlan.build(site);
        Map<String,FtpSitePlan.Asset> objects = first.assets().stream().collect(Collectors.toMap(FtpSitePlan.Asset::path, Function.identity()));
        assertEquals(9, objects.size());
        assertTrue(objects.containsKey(texture));
        assertTrue(objects.containsKey(animated));
        assertTrue(first.index().contains("href=\"#browse\""));
        assertTrue(first.index().contains("\"lang/zh_CN/ui.js\":\"cer-objects/" + sha("one") + ".js\""));
        assertTrue(first.index().contains("\"assets/sounds/test.ogg\":\"cer-objects/" + sha("sound") + ".ogg\""));
        assertTrue(first.index().contains(
                "\"data/item-data/part-000.js\":\"cer-objects/" + sha("item data") + ".js\""));
        assertTrue(first.index().contains(
                "\"data/recipe-parts/part-000.js\":\"cer-objects/" + sha("recipe data") + ".js\""));
        String fonts = "@font-face{src:url(\"" + sha("font") + ".woff2\")}";
        String style = "@import \"" + sha(fonts) + ".css\"; a{background:url(\"../" + texture + "#a\")}";
        assertTrue(first.index().contains("href=\"cer-objects/" + sha(style) + ".css\""));
        try (var in = objects.get("cer-objects/" + sha(style) + ".css").open()) {
            assertEquals(style, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        Files.writeString(site.resolve("data/graph-icons.js"), "new offline icons");
        assertEquals(first.id(), FtpSitePlan.build(site).id());
        Files.writeString(site.resolve("lang/zh_CN/ui.js"), "two");
        var next = FtpSitePlan.build(site);
        assertNotEquals(first.id(), next.id());
        assertEquals(1L, next.assets().stream().filter(a -> !objects.containsKey(a.path())).count());
    }

    private static String sha(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}
