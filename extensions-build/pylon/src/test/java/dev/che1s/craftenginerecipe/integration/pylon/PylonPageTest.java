package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.RecipeLayout;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PylonPageTest {
    @Test
    void emptyDescriptionsDoNotGenerateInformationButtonsOrSharedYamlAliases() {
        for (PylonPage page : PylonPage.values()) {
            assertEquals(-1, page.layout("title", false).informationSlot());
            assertTrue(page.layout("title", true).informationSlot() >= 0);
        }
    }

    @Test
    void informationHotspotsUseTheArrowsPaintedOnEachBackground() {
        assertEquals(24, PylonPage.FLOW.layout(null, true).informationSlot());
        assertEquals(23, PylonPage.EXCHANGE.layout(null, true).informationSlot());
        assertEquals(23, PylonPage.GRID.layout(null, true).informationSlot());
        assertEquals(24, PylonPage.CRAFTING.layout(null, true).informationSlot());
        assertEquals(23, PylonPage.SMELTERY.layout(null, true).informationSlot());
        assertEquals(23, PylonPage.ASSEMBLY.layout(null, true).informationSlot());
        assertEquals(22, PylonPage.MILLING.layout(null, true).informationSlot());
        assertEquals(25, PylonPage.ALTAR.layout(null, true).informationSlot());
    }

    @Test
    void craftingKeepsTheThreeByThreePatternBetweenTheStationAndSingleResult() {
        for (String type : new String[]{"crafting_shaped", "crafting_shapeless"}) {
            var page = PylonPage.select(type, 9, 1);
            assertSame(PylonPage.CRAFTING, page);
            assertEquals(19, page.layout(null, true).workstationSlot());
            assertEquals(25, page.outputSlot(0));
            for (int index = 0; index < 9; index++) {
                assertEquals(12 + index / 3 * 9 + index % 3, page.inputSlot(index));
            }
        }
        assertSame(PylonPage.GRID, PylonPage.select("crafting_shaped", 9, 2));
    }

    @Test
    void sparseAltarKeepsRingAndCatalystInSeparateSlots() {
        PylonPage altar = PylonPage.select("shimmer_altar", 9, 1);
        assertEquals(11, altar.inputSlot(0));
        assertEquals(22, altar.inputSlot(3));
        assertEquals(20, altar.inputSlot(7));
        assertEquals(21, altar.inputSlot(8));
        var layout = altar.layout(null, true);
        assertEquals(RecipeLayout.INGREDIENT_MARKER, layout.symbolAt(21));
        assertEquals(RecipeLayout.RESULT_MARKER, layout.symbolAt(26));
    }

    @Test
    void multichannelAndWeightedOutputsHaveRoomForEveryResult() {
        assertSame(PylonPage.EXCHANGE, PylonPage.select("heat_exchanger", 2, 2));
        var separator = PylonPage.select("condensation_separator", 1, 3);
        assertSame(PylonPage.GRID, separator);
        assertEquals(24, separator.outputSlot(0));
        assertEquals(25, separator.outputSlot(1));
        assertEquals(26, separator.outputSlot(2));
        var mill = PylonPage.select("grindstone", 1, 9);
        assertSame(PylonPage.MILLING, mill);
        assertEquals(34, mill.outputSlot(8));
        assertSame(PylonPage.ASSEMBLY, PylonPage.select("assembling", 6, 6));
        assertSame(PylonPage.GRID, PylonPage.select("mixing_pot", 7, 1));
        assertEquals(18, PylonPage.GRID.layout(null, true).workstationSlot());
        for (int index = 0; index < 9; index++) {
            assertEquals(11 + index / 3 * 9 + index % 3, PylonPage.GRID.inputSlot(index));
        }
        var smeltery = PylonPage.select("smeltery", 2, 4);
        assertSame(PylonPage.SMELTERY, smeltery);
        assertEquals(19, smeltery.inputSlot(0));
        assertEquals(20, smeltery.inputSlot(1));
        assertEquals(24, smeltery.outputSlot(0));
        assertEquals(34, smeltery.outputSlot(3));
        assertSame(PylonPage.GRID, PylonPage.select("smeltery", 3, 4));
    }
}
