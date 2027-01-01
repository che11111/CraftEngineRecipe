package dev.che1s.craftenginerecipe.integration.pylon;

import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PylonRecipeSourceTest {
    record LegacyChoice(List<String> getRepresentativeItems) {}
    record CurrentChoice(List<String> getExampleItems) {}
    record TransitionalChoice(List<String> getExampleItems, List<String> getRepresentativeItems) {}
    record FluidChoice(double getAmount) {}
    record FluidWithAmount(double amount) {}
    record Element(String element, float weight) {}

    @Test
    void acceptsBothRebarItemChoiceApisWithoutReplacingEmptyChoices() {
        var mold = List.of("ingot_mold");
        assertEquals(mold, PylonRecipeSource.exampleItems(new LegacyChoice(mold)));
        assertEquals(mold, PylonRecipeSource.exampleItems(new CurrentChoice(mold)));
        assertTrue(PylonRecipeSource.exampleItems(new TransitionalChoice(List.of(), mold)).isEmpty());
        assertThrows(IllegalStateException.class, () -> PylonRecipeSource.exampleItems(new Object()));
    }

    @Test
    void brokenGetterIsNotTreatedAsAnOlderApi() {
        var choice = new Object() {
            public List<String> getExampleItems() { throw new IllegalStateException("registry not ready"); }
            public List<String> getRepresentativeItems() { return List.of(); }
        };
        var error = assertThrows(IllegalStateException.class, () -> PylonRecipeSource.exampleItems(choice));
        assertEquals("registry not ready", error.getMessage());
    }

    @Test
    void heatIconsRespectBothFormsOfTheConfiguredBlockKeys() {
        Keyed lava = () -> NamespacedKey.minecraft("lava");
        assertEquals(Material.LAVA_BUCKET, PylonRecipeSource.heatIcon(lava));
        assertEquals(Material.FLINT_AND_STEEL, PylonRecipeSource.heatIcon(NamespacedKey.minecraft("fire")));
        assertEquals(Material.FLINT_AND_STEEL, PylonRecipeSource.heatIcon(NamespacedKey.minecraft("soul_fire")));
        assertNull(PylonRecipeSource.heatIcon(NamespacedKey.minecraft("campfire")));
        assertNull(PylonRecipeSource.heatIcon(new NamespacedKey("custom", "lava")));
    }

    @Test
    void scalesNormalizedRecipesToWholeMillibuckets() {
        assertRatio(1, 0.15 / 0.85, 1 / 0.85, 17, 3, 20);
        assertRatio(1, 0.04 / 0.96, 1 / 0.96, 24, 1, 25);
        assertRatio(0.8, 0.2, 1, 4, 1, 5);
        assertRatio(1, 0.5, 0.144, 250, 125, 36);
        assertEquals(1, PylonRecipeSource.fluidBatch(List.of(new FluidChoice(30)),
                List.of(new FluidWithAmount(15), new FluidWithAmount(5), new FluidWithAmount(10))));
    }

    private void assertRatio(double first, double second, double output, int a, int b, int c) {
        int batch = PylonRecipeSource.fluidBatch(List.of(new FluidChoice(first), new FluidChoice(second)),
                List.of(new FluidWithAmount(output)));
        assertEquals(a, PylonRecipeSource.fluidAmount(first, batch));
        assertEquals(b, PylonRecipeSource.fluidAmount(second, batch));
        assertEquals(c, PylonRecipeSource.fluidAmount(output, batch));
    }

    @Test
    void neverScalesJustTheFluidPartOfAnItemRecipeOrOverflows() {
        assertEquals(1, PylonRecipeSource.fluidBatch(List.of(new FluidChoice(0.25), "item"),
                List.of(new FluidWithAmount(0.5))));
        assertEquals(1, PylonRecipeSource.fluidBatch(List.of(new FluidChoice(0.25)), List.of("item")));
        assertEquals(1, PylonRecipeSource.fluidBatch(List.of(new FluidChoice(0.25)),
                List.of(new FluidWithAmount(Integer.MAX_VALUE))));
        assertEquals(Integer.MAX_VALUE, PylonRecipeSource.fluidAmount(3_000_000_000d, 1));
        assertEquals(1, PylonRecipeSource.fluidBatch(List.of(new FluidChoice(Math.PI)),
                List.of(new FluidWithAmount(1))));
    }

    @Test
    void grindstoneWeightsAreNormalizedAndIdenticalOutputsAreMerged() {
        var chances = PylonRecipeSource.outputChances(List.of(
                new Element("coal", 0.5f), new Element("copper", 0.4f), new Element("tin", 0.3f)));
        assertEquals(Map.of("coal", "41.67", "copper", "33.33", "tin", "25"), chances);
        assertEquals(Map.of("coal", "75", "tin", "25"), PylonRecipeSource.outputChances(List.of(
                new Element("coal", 2), new Element("coal", 1), new Element("tin", 1))));
        assertTrue(PylonRecipeSource.outputChances(List.of(new Element("tin", 0.3f))).isEmpty());
    }
}
