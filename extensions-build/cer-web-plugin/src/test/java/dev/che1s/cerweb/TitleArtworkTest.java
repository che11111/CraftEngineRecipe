package dev.che1s.cerweb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.momirealms.craftengine.core.font.BedrockImageRenderMode;
import net.momirealms.craftengine.core.font.BitmapImage;
import net.momirealms.craftengine.core.util.Key;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

class TitleArtworkTest {
    @Test
    void decodesInheritedFontBitmapCellAndStopsAtTheVisibleKegLabel() {
        var font = Key.of("brewinandchewin:default");
        var glyph =
                new BitmapImage(
                        Key.of("brewinandchewin:keg"),
                        font,
                        108,
                        -4,
                        "brewinandchewin:gui/keg_menu.png",
                        new int[][] {{'一', '上'}},
                        BedrockImageRenderMode.GLYPH);
        var title =
                GsonComponentSerializer.gson()
                        .deserialize(
                                """
                                {"text":"","extra":[{"font":"minecraft:default","text":""},
                                 {"font":"brewinandchewin:default","text":"","extra":["上"]},
                                 {"text":""},{"bold":true,"text":"发酵桶"},{"text":""}]}
                                """);
        var artwork =
                TitleArtwork.read(
                        title,
                        "minecraft:default",
                        Map.of(0xf805, -6, 0xf813, -128, 0xf810, -32, 0xf802, -3),
                        (f, cp) ->
                                f.equals(font) && cp == '上'
                                        ? Optional.of(glyph)
                                        : Optional.empty());
        assertEquals(
                List.of(
                        new TitleArtwork.Layer(
                                "brewinandchewin:gui/keg_menu.png", 0, 1, 1, 2, 108, -4, -6)),
                artwork.layers());
        assertEquals(-163, artwork.labelShift());
    }
}
