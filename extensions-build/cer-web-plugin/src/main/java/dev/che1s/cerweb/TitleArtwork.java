package dev.che1s.cerweb;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.momirealms.craftengine.core.font.BitmapImage;
import net.momirealms.craftengine.core.font.OffsetFont;
import net.momirealms.craftengine.core.util.Key;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

/** 物品栏标题文字之前的字体图形，按 Minecraft 的绘制顺序排列。 */
record TitleArtwork(List<Layer> layers, int labelShift) {
    record Layer(
            String file,
            int row,
            int column,
            int rows,
            int columns,
            int height,
            int ascent,
            int shift) {}

    static TitleArtwork read(
            Component title,
            String offsetFont,
            Map<Integer, Integer> advances,
            BiFunction<Key, Integer, Optional<BitmapImage>> lookup) {
        var reader = new Reader(offsetFont, advances, lookup);
        reader.visit(title, "minecraft:default");
        return reader.layers.isEmpty()
                ? null
                : new TitleArtwork(List.copyOf(reader.layers), reader.shift);
    }

    static Map<Integer, Integer> advances(OffsetFont offsets) {
        if (offsets == null) return Map.of();
        Map<Integer, Integer> result = new HashMap<>();
        for (int size :
                new int[] {
                    1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 32, 48, 64, 128, 256
                }) {
            for (int n : new int[] {size, -size}) {
                String glyph = offsets.createOffset(n, (chars, font) -> chars);
                if (glyph != null && glyph.codePointCount(0, glyph.length()) == 1)
                    result.put(glyph.codePointAt(0), n);
            }
        }
        return result;
    }

    private static final class Reader {
        final BiFunction<Key, Integer, Optional<BitmapImage>> lookup;
        final Map<Integer, Integer> advances;
        final String offsetFont;
        final List<Layer> layers = new ArrayList<>();
        int shift;

        Reader(
                String offsetFont,
                Map<Integer, Integer> advances,
                BiFunction<Key, Integer, Optional<BitmapImage>> lookup) {
            this.lookup = lookup;
            this.advances = advances;
            this.offsetFont = offsetFont;
        }

        boolean visit(Component component, String inheritedFont) {
            String font = component.font() == null ? inheritedFont : component.font().asString();
            if (!(component instanceof TextComponent text)) return false;
            for (var chars = text.content().codePoints().iterator(); chars.hasNext(); ) {
                int cp = chars.nextInt();
                Integer advance = font.equals(offsetFont) ? advances.get(cp) : null;
                if (advance != null) {
                    shift += advance;
                    continue;
                }
                BitmapImage bitmap = lookup.apply(Key.of(font), cp).orElse(null);
                if (bitmap == null) return false; // 普通标题文字从这里开始。
                int[][] grid = bitmap.codepointGrid();
                for (int row = 0; row < grid.length; row++)
                    for (int col = 0; col < grid[row].length; col++)
                        if (grid[row][col] == cp) {
                            layers.add(
                                    new Layer(
                                            bitmap.file(),
                                            row,
                                            col,
                                            bitmap.rows(),
                                            bitmap.columns(),
                                            bitmap.height(),
                                            bitmap.ascent(),
                                            shift));
                            shift = 0;
                            break;
                        }
            }
            for (Component child : component.children()) if (!visit(child, font)) return false;
            return true;
        }
    }
}
