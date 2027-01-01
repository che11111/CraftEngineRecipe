package dev.che1s.cerweb;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

/** 配方面板背景及折叠物品栏的图像。相同背景共用一次渲染。 */
record RecipePanel(String kind, int rows, TitleArtwork custom) {
    private static final int CHEST_LOWER_Y = 126, CHEST_LOWER_HEIGHT = 96;
    private static final int CHEST_TRAILING_ROW = 1, CHEST_BOTTOM_FRAME = 8;
    private static final int INVENTORY_HEIGHT = 4 * 18 + 4;

    record InventoryFold(int from, int to, int height) {}

    // 坐标位于按箱子行数裁切前的 generic_54.png 上，包含起止像素。
    static InventoryFold chestInventoryFold() {
        int end = CHEST_LOWER_Y + CHEST_LOWER_HEIGHT + CHEST_TRAILING_ROW - CHEST_BOTTOM_FRAME;
        return new InventoryFold(end - INVENTORY_HEIGHT, end - 1, INVENTORY_HEIGHT);
    }

    record Gui(String file, int height, int textX, String foldedFile, int foldedHeight) {}

    Gui render(PackAssets assets, Path stage, Set<String> missing)
            throws IOException {
        boolean chest = kind.equals("chest");
        String container =
                switch (kind) {
                    case "chest" -> "generic_54";
                    case "crafting" -> "crafting_table";
                    case "smithing" -> "smithing";
                    case "blasting" -> "blast_furnace";
                    case "smoking" -> "smoker";
                    case "brewing" -> "brewing_stand";
                    case "stonecutting" -> "stonecutter";
                    default -> "furnace";
                };
        int chestCut = 17 + rows * 18;
        int height = chest ? chestCut + CHEST_LOWER_HEIGHT + CHEST_TRAILING_ROW : 166;
        var image = new BufferedImage(176, height, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        String base = "minecraft:gui/container/" + container;
        var vanilla = assets.texture(base);
        if (vanilla != null) {
            int cut = chest ? chestCut : height;
            region(g, vanilla, 0, cut, 0);
            if (chest) region(g, vanilla, CHEST_LOWER_Y, CHEST_LOWER_HEIGHT, cut);
        } else {
            missing.add(base);
            g.setColor(new Color(198, 198, 198));
            g.fillRoundRect(0, 0, 176, height, 5, 5);
            if (chest)
                for (int i = 0; i < rows * 9; i++) {
                    g.setColor(Color.DARK_GRAY);
                    g.fillRect(7 + i % 9 * 18, 17 + i / 9 * 18, 18, 18);
                    g.setColor(new Color(145, 145, 145));
                    g.fillRect(8 + i % 9 * 18, 18 + i / 9 * 18, 16, 16);
                }
        }
        int textX = 8;
        var bg = custom;
        if (bg != null) {
            for (var layer : bg.layers()) {
                textX += layer.shift();
                var texture = assets.texture(layer.file());
                if (texture == null) {
                    missing.add(layer.file());
                    continue;
                }
                int cellWidth = texture.getWidth() / layer.columns();
                int cellHeight = texture.getHeight() / layer.rows();
                var overlay = texture.getSubimage(layer.column() * cellWidth, layer.row() * cellHeight,
                        cellWidth, cellHeight);
                float scale = (float) layer.height() / cellHeight;
                g.drawImage(overlay, textX, 13 - layer.ascent(),
                        Math.round(cellWidth * scale), layer.height(), null);
                int right = cellWidth - 1;
                outer:
                for (; right >= 0; right--)
                    for (int y = 0; y < cellHeight; y++)
                        if ((overlay.getRGB(right, y) >>> 24) != 0) break outer;
                textX += Math.round((right + 1) * scale) + 1;
            }
            textX += bg.labelShift();
        }
        g.dispose();
        BufferedImage folded = foldInventory(image, chest);
        return new Gui(StaticSite.writeTexture(stage, image), height, textX, StaticSite.writeTexture(stage, folded), folded.getHeight());
    }

    static BufferedImage foldInventory(BufferedImage full, boolean chest) {
        // 底框从快捷栏下方开始。原版箱子面板拼合完成后，
        // 贴图底部还包含一行额外的透明像素。
        int frame = chest ? CHEST_BOTTOM_FRAME : 7;
        int width = full.getWidth();
        int height = full.getHeight() - INVENTORY_HEIGHT;
        var folded = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        folded.getRaster().setRect(full.getSubimage(0, 0, width, height - frame).getRaster());
        folded.getRaster().setRect(0, height - frame,
                full.getSubimage(0, full.getHeight() - frame, width, frame).getRaster());
        return folded;
    }

    private static void region(Graphics2D g, BufferedImage texture, int sourceY, int h, int destY) {
        double factor = texture.getWidth() / 256.0;
        g.drawImage(
                texture,
                0,
                destY,
                176,
                destY + h,
                0,
                (int) (sourceY * factor),
                (int) (176 * factor),
                (int) ((sourceY + h) * factor),
                null);
    }
}
