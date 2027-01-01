package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class KaleidoscopeStationsTest {
    @Test
    void grillingUsesLiveResultsAndKeepsTheWholeOilBatchAndResidue() {
        var recipes = capture(new Grilling(), true);
        assertEquals(3, recipes.size());
        assertTrue(recipes.stream().allMatch(r -> "kaleidoscope_grilling.recipe.browse".equals(r.permission())));
        var grill = station(recipes, "grill");
        assertEquals("test:edited_skewer", grill.results().getFirst().item().id());
        assertEquals("kaleidoscope_grilling:grill", grill.workstation().icon().id());

        var press = station(recipes, "oil_press");
        assertEquals(4, amount(press, "test:cake"));
        assertEquals(2, press.results().size());
        assertTrue(press.results().stream().anyMatch(r -> r.item().id().equals("test:oil_bucket") && r.amount() == 2));
        assertTrue(press.results().stream().anyMatch(r -> r.item().id().equals("test:residue") && r.amount() == 4));
    }

    @Test
    void threadingPreservesSlotOrderAndSkipsUnresolvedTags() {
        var recipes = capture(new Grilling(), false);
        assertTrue(recipes.stream().allMatch(r -> r.permission() == null));
        var skewer = station(recipes, "threading");
        assertEquals("test:threaded", skewer.results().getFirst().item().id());
        assertEquals(1, amount(skewer, "minecraft:stick"));
        var food = skewer.ingredients().stream().filter(i -> !i.choices().contains(RecipeItem.of("minecraft:stick")))
                .map(i -> i.choices().stream().map(RecipeItem::id).toList()).toList();
        assertEquals(List.of(List.of("test:beef", "test:pork"), List.of("test:onion")), food);
    }

    @Test
    void tavernUsesTheConfiguredReleaseWindowAndResolvedFluidContainers() {
        var recipes = capture(new Tavern(), true);
        assertEquals(3, recipes.size());
        assertTrue(recipes.stream().allMatch(r -> "kaleidoscope_tavern.recipe.browse".equals(r.permission())));
        var shaker = station(recipes, "shaker");
        assertTrue(shaker.description().stream().anyMatch(line -> line.contains("72") && line.contains("85")));
        assertTrue(shaker.ingredients().stream().anyMatch(i -> i.role() == RecipeIngredient.Role.CONTAINER
                && i.choices().contains(RecipeItem.of("kaleidoscope_tavern:empty_glassware"))));

        var tub = station(recipes, "pressing_tub");
        assertEquals("test:juice_bucket", tub.results().getFirst().item().id());
        assertEquals(1, amount(tub, "minecraft:bucket"));
        assertTrue(tub.description().stream().anyMatch(line -> line.contains("250")));

        var barrel = station(recipes, "barrel");
        assertEquals(3, amount(barrel, "test:juice_bucket"));
        assertEquals(1, amount(barrel, "test:yeast"));
        assertEquals(1, amount(barrel, "test:bottle"));
    }

    @Test
    void skipsDisabledBrewingAndUncollectablePressingRecipes() {
        var recipes = capture(new Tavern() {
            @Override public boolean allowsBrewing(Barrel recipe) { return false; }
            @Override public Book pressingRecipes() {
                return new Book(List.of(new Pressing(Set.of("test:fruit"), "test:unknown", 125)));
            }
        }, false);
        assertEquals(List.of("kc:shaker"), recipes.stream().map(r -> r.workstation().id()).toList());
    }

    @Test
    void freezerResolvesPartialBucketsAndMilkWithoutInventingItemsForCustomFluids() {
        var recipes = capture(new WorldLiquor() {
            @Override public Book freezerRecipes() {
                return new Book(List.of("test:juice", "minecraft:milk", "test:mystery").stream()
                        .map(id -> new Freezer(id, id, 500, List.of(), "test:sorbet", 1, 1200, Set.of())).toList());
            }
        }, true);
        assertEquals(1, amount(recipes.getFirst(), "test:juice_bucket"));
        assertEquals(1, amount(recipes.get(1), "minecraft:milk_bucket"));
        RecipeIngredient note = recipes.getLast().ingredients().getFirst();
        assertEquals(RecipeIngredient.Role.INFO, note.role());
        assertEquals("test:mystery (500 mB)", note.choices().getFirst().name());
    }

    @Test
    void freezerUsesTavernLiquidsButKeepsItsOwnPermissionAndYield() {
        var freezer = station(capture(new WorldLiquor(), true), "freezer");
        assertEquals("kaleidoscope_world_liquor.recipe.browse", freezer.permission());
        assertEquals(1, amount(freezer, "test:juice_bucket"));
        assertEquals(1, amount(freezer, "minecraft:sugar"));
        assertEquals(1, amount(freezer, "minecraft:bowl"));
        assertEquals(2, freezer.results().getFirst().amount());
        assertTrue(freezer.description().stream().anyMatch(line -> line.contains("1200")));
    }

    @Test
    void starDustIsRequiredAlongsideOneOfTheUpgradeInputs() {
        var recipes = capture(new Nether(), true);
        assertEquals(1, recipes.size());
        var dust = station(recipes, "star_dust");
        assertEquals("kaleidoscope_nether.recipe.browse", dust.permission());
        assertEquals(1, amount(dust, "kaleidoscope_nether:star_dust"));
        assertTrue(dust.ingredients().stream().anyMatch(i -> i.choices().size() == 2));
        assertEquals(3, dust.results().getFirst().amount());
    }

    private static List<DisplayRecipe> capture(Object module, boolean permissions) {
        var out = new ArrayList<DisplayRecipe>();
        KaleidoscopeStations.append(module, SourceText.fallbacks(), permissions, out);
        return out;
    }

    private static DisplayRecipe station(List<DisplayRecipe> recipes, String type) {
        var matching = recipes.stream().filter(r -> r.workstation().id().equals("kc:" + type)).toList();
        assertEquals(1, matching.size(), type);
        return matching.getFirst();
    }

    private static int amount(DisplayRecipe recipe, String id) {
        return recipe.ingredients().stream().filter(i -> i.choices().contains(RecipeItem.of(id)))
                .mapToInt(RecipeIngredient::amount).sum();
    }

    public record Book(List<?> all) {}
    public record Station(String id, String station, List<Set<String>> ingredients, String result,
                          int count, int ticks, String carrier, String remainder) {}
    public record Skewers(List<Skewer> recipes) {}
    public record Skewer(String raw, String result, List<Set<String>> ingredients) {}
    public record Pressing(Set<String> ingredients, String fluid, int amount) {}
    public record Barrel(String id, String fluid, List<Set<String>> ingredients, Set<String> carriers,
                         String result, int unitTime) {}
    public record Freezer(String id, String fluid, int amount, List<Set<String>> ingredients, String result,
                          int count, int ticks, Set<String> carriers) {}
    public record Settings(ShakerSettings shaker, BarrelSettings barrel) {}
    public record ShakerSettings(int recipeStart, int recipeEnd) {}
    public record BarrelSettings(int capacityMb) {}
    public record Container(String filled, int amount) {}
    public record Stars(Map<String, Upgrade> recipes) {}
    public record Upgrade(Set<String> inputs, String result, int count) {}

    public static class Grilling {
        public String namespace() { return "kaleidoscope_grilling"; }
        public Book recipes() {
            return new Book(List.of(
                    new Station("test:grill", "grill", List.of(Set.of("test:threaded")), "test:edited_skewer", 1, 800, "", ""),
                    new Station("test:press", "oil_press", Collections.nCopies(4, Set.of("test:cake")),
                            "test:oil_bucket", 2, 160, "", "test:residue")));
        }
        public Skewers skewers() {
            return new Skewers(List.of(
                    new Skewer("test:raw", "test:threaded", List.of(Set.of("test:pork", "test:beef"), Set.of("test:onion"))),
                    new Skewer("test:empty", "test:empty", List.of(Set.of()))));
        }
    }

    public static class Tavern {
        public String namespace() { return "kaleidoscope_tavern"; }
        public Book recipes() {
            return new Book(List.of(new Station("test:shake", "shaker", Collections.nCopies(3, Set.of("test:fruit")),
                    "test:cocktail", 1, 100, "", "")));
        }
        public Settings brewingSettings() { return new Settings(new ShakerSettings(72, 86), new BarrelSettings(3000)); }
        public Book pressingRecipes() { return new Book(List.of(new Pressing(Set.of("test:fruit"), "test:juice", 250))); }
        public boolean allowsBrewing(Barrel recipe) { return true; }
        public Book barrelRecipes() {
            return new Book(List.of(new Barrel("test:brew", "test:juice", List.of(Set.of("test:yeast")),
                    Set.of("test:bottle"), "test:wine", 2400)));
        }
        public Fluids barrelFluids() { return new Fluids(); }
    }

    public static class Fluids {
        public Container empty(String item, String fluid, int amount) {
            return item.equals("minecraft:bucket") && fluid.equals("test:juice") && amount >= 1000
                    ? new Container("test:juice_bucket", 1000) : null;
        }
    }

    public static class WorldLiquor {
        public String namespace() { return "kaleidoscope_world_liquor"; }
        public Book recipes() { return new Book(List.of()); }
        public Tavern tavern() { return new Tavern(); }
        public Book freezerRecipes() {
            return new Book(List.of(new Freezer("test:ice", "test:juice", 1000, List.of(Set.of("minecraft:sugar")),
                    "test:sorbet", 2, 1200, Set.of("minecraft:bowl"))));
        }
    }

    public static class Nether {
        public String namespace() { return "kaleidoscope_nether"; }
        public Book recipes() { return new Book(List.of()); }
        public Stars stars() {
            return new Stars(Map.of("test:star", new Upgrade(Set.of("test:dust", "test:ore"), "test:gem", 3),
                    "test:empty", new Upgrade(Set.of(), "test:missing", 1)));
        }
    }
}
