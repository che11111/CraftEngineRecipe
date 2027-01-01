package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StaticSitePanelTest {
    @Test
    void foldedPanelsKeepEveryRecipeAndBottomFramePixel() {
        checkPanel(166, false, 83, 159);
        var atlas = RecipePanel.chestInventoryFold();
        assertEquals(new RecipePanel.InventoryFold(139, 214, 76), atlas);
        for (int rows = 1; rows <= 6; rows++) {
            int chestCut = 17 + 18 * rows;
            assertEquals(30 + 18 * rows, chestCut + atlas.from() - 126);
            assertEquals(106 + 18 * rows, chestCut + atlas.to() + 1 - 126);
            checkPanel(114 + 18 * rows, true, 30 + 18 * rows, 106 + 18 * rows);
        }
    }

    private void checkPanel(int height, boolean chest, int inventoryStart, int inventoryEnd) {
        var full = new BufferedImage(176, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < full.getWidth(); x++)
                full.setRGB(x, y, (x % 3 * 127 << 24) | (y << 16) | x);
        var folded = RecipePanel.foldInventory(full, chest);
        assertEquals(height - inventoryEnd + inventoryStart, folded.getHeight());
        for (int y = 0; y < folded.getHeight(); y++) {
            int sourceY = y < inventoryStart ? y : inventoryEnd + y - inventoryStart;
            assertArrayEquals(full.getRGB(0, sourceY, 176, 1, null, 0, 176),
                    folded.getRGB(0, y, 176, 1, null, 0, 176));
        }
    }
}
