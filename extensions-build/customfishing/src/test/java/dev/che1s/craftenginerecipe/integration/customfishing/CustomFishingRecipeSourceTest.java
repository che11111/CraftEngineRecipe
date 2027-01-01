package dev.che1s.craftenginerecipe.integration.customfishing;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomFishingRecipeSourceTest {
    @TempDir Path root;

    @Test
    void usesStationTitleAndLocalizesLootNamesOnTheResult() throws Exception {
        Path language = Files.createDirectory(this.root.resolve("lang"));
        Files.writeString(language.resolve("zh_CN.yml"), "loot-names:\n  owner.fish: 梭子鱼\n  diamond: 钻石\n");
        Files.writeString(language.resolve("en_US.yml"), "loot-names:\n  owner.fish: Pike Fish\n");
        var data = new FakeData(List.of(loot("owner.fish", "Original Fish", "ITEM"),
                loot("diamond", "Gem", "ITEM")), Map.of("diamond", new Stack(Material.DIAMOND, false)));
        var source = new CustomFishingRecipeSource(this.root, language, () -> true, data, SourceText.fallbacks(), null);
        var recipes = source.capture();
        var fish = recipes.stream().filter(r -> r.id().endsWith("owner.fish")).findFirst().orElseThrow();
        assertEquals("CustomFishing·Catch", fish.layout().localizedTitle("zh_CN"));
        assertEquals("Pike Fish", fish.results().getFirst().item().localizedName("en_US"));
        assertEquals("梭子鱼", fish.results().getFirst().item().localizedName("zh_CN"));
        assertEquals("customfishing:owner.fish", fish.results().getFirst().item().id());
        var diamond = recipes.stream().filter(r -> r.id().endsWith("diamond")).findFirst().orElseThrow();
        assertEquals("CustomFishing·Catch", diamond.layout().localizedTitle("zh_CN"));
        assertTrue(diamond.results().getFirst().item().localizedNames().isEmpty());
    }

    @Test
    void identifiesLootFromItsActualStackKeepingTaggedItemsAndEventIconsSeparate() {
        var loots = List.of(loot("ordinary_gem", "Sparkly!", "ITEM"), loot("marked_gem", "", "ITEM"),
                loot("station_event", "", "BLOCK"), loot("engine_gem", "", "ITEM"));
        var raw = new Stack(Material.DIAMOND, false);
        var marked = new Stack(Material.DIAMOND, true);
        var engine = new Stack(Material.PAPER, true);
        var data = new FakeData(loots, Map.of("ordinary_gem", raw, "marked_gem", marked,
                "station_event", raw, "engine_gem", engine));
        var source = new CustomFishingRecipeSource(this.root, () -> true, data, SourceText.fallbacks(), null);
        var items = new java.util.HashMap<String, String>();
        source.capture().forEach(recipe -> items.put(recipe.id(),
                dev.che1s.craftenginerecipe.api.CerItemId.format(recipe.results().getFirst().item())));
        assertEquals("cer-item:minecraft/minecraft:diamond", items.get("customfishing:fishing/ordinary_gem"));
        assertEquals("cer-item:customfishing/customfishing:marked_gem", items.get("customfishing:fishing/marked_gem"));
        assertEquals("cer-item:customfishing/customfishing:station_event", items.get("customfishing:fishing/station_event"));
        assertEquals("cer-item:craftengine/test:gem", items.get("customfishing:fishing/engine_gem"));
        assertEquals(Map.of("cer-item:customfishing/customfishing:ordinary_gem", "cer-item:minecraft/minecraft:diamond",
                "cer-item:customfishing/customfishing:engine_gem", "cer-item:craftengine/test:gem"), source.itemAliases());
    }

    private static final class Stack extends ItemStack {
        private final Material material;
        private final boolean tagged;
        Stack(Material material, boolean tagged) { this.material = material; this.tagged = tagged; }
        @Override public boolean hasItemMeta() { return tagged; }
        @Override public Material getType() { return material; }
        @Override public Stack clone() { return new Stack(material, tagged); }
    }

    @Test
    void expandsNestedConditionPoolsAndGroupFilters() throws Exception {
        Files.writeString(this.root.resolve("loot-conditions.yml"), """
                water_loots:
                  conditions:
                    in-water: true
                  list:
                    - 'group_for_each:ocean&no_star:+15'
                  sub-groups:
                    saltwater:
                      conditions:
                        biome:
                          - minecraft:ocean
                      list:
                        - 'group_for_each:ocean&silver_star:+3'
                lava_loots:
                  conditions:
                    in-lava: true
                  list:
                    - 'carp:+8'
                """);
        CustomFishingRecipeSource source = source(true, loots());

        assertTrue(source.ready());
        List<DisplayRecipe> recipes = source.capture();

        assertEquals(List.of(
                "customfishing:lava_loots/carp",
                "customfishing:other_loots/skeleton",
                "customfishing:water_loots/saltwater/sardine",
                "customfishing:water_loots/tuna"
        ), recipes.stream().map(DisplayRecipe::id).toList());

        DisplayRecipe tuna = recipes.get(3);
        assertEquals("customfishing:fishing", tuna.workstation().id());
        assertEquals("customfishing:tuna", tuna.results().getFirst().item().id());
        assertEquals("权重 +15", tuna.results().getFirst().note());
        assertEquals(-1, tuna.layout().previousSlot());
        assertEquals(-1, tuna.layout().backSlot());
        assertEquals(-1, tuna.layout().nextSlot());
        assertEquals(-1, tuna.layout().informationSlot());
        assertEquals(24, tuna.layout().workstationSlot());
        assertEquals(42, tuna.results().getFirst().slot());
        assertEquals(6, tuna.ingredients().getFirst().slot());
        assertEquals("minecraft:water_bucket", tuna.ingredients().getFirst().choices().getFirst().id());
        assertEquals("minecraft:lava_bucket", recipes.getFirst().ingredients().getFirst().choices().getFirst().id());
        assertTrue(tuna.description().stream().anyMatch(line ->
                line.contains("获得条件") && line.contains("In Water") && line.contains("true")),
                tuna.description().toString());
        assertTrue(tuna.description().stream().anyMatch(line -> line.contains("Ocean")));

        DisplayRecipe sardine = recipes.get(2);
        assertTrue(sardine.description().stream().anyMatch(line ->
                line.contains("条件分支") && line.contains("Saltwater")));
        assertTrue(sardine.description().stream().anyMatch(line ->
                line.contains("Biome") && line.contains("minecraft:ocean")));

        DisplayRecipe skeleton = recipes.get(1);
        assertEquals("customfishing:fishing", skeleton.workstation().id());
        assertTrue(skeleton.description().stream().anyMatch(line -> line.contains("Entity")));
        assertTrue(recipes.stream().map(recipe -> recipe.workstation().id()).distinct().count() == 1);
    }

    @Test
    void onlyThemesTheCurrentFishingLayout() {
        var sample = source(true, loots()).capture().getFirst();
        var original = sample.results().getFirst();
        var oldResult = new RecipeResult(original.item(), 1, 24, original.note());
        var legacy = new DisplayRecipe(sample.id(), sample.workstation(),
                new RecipeLayout(6, "Fishing", 4, 49, -1, -1, -1), List.of(), List.of(oldResult),
                List.of(), sample.permission(), sample.visibility());
        var provider = new CustomFishingRecipeSourceProvider();
        assertNull(provider.chestPresentation(legacy, null));

        var custom = new DisplayRecipe(sample.id(), sample.workstation(),
                new RecipeLayout(6, "<image:owner:fishing>", 4, 49, -1, -1, -1),
                List.of(), List.of(oldResult), List.of(), sample.permission(), sample.visibility());
        assertNull(provider.chestPresentation(custom, null));
    }

    @Test
    void fallsBackToASingleFishingPoolWithoutConditionFile() {
        CustomFishingRecipeSource source = source(true, loots().subList(0, 2));

        List<DisplayRecipe> recipes = source.capture();

        assertEquals(List.of(
                "customfishing:fishing/carp",
                "customfishing:fishing/sardine"
        ), recipes.stream().map(DisplayRecipe::id).toList());
        assertTrue(recipes.stream().allMatch(recipe ->
                recipe.workstation().id().equals("customfishing:fishing")));
    }

    @Test
    void revisionTracksConditionFilesAndDisabledSourcesCannotCapture() throws Exception {
        Path conditions = this.root.resolve("loot-conditions.yml");
        Files.writeString(conditions, "water_loots:\n  list:\n    - 'tuna:+1'\n");
        CustomFishingRecipeSource source = source(true, loots());
        long first = source.revision();

        Files.writeString(conditions, Files.readString(conditions) + "\n");
        assertTrue(source.revision() != first);

        CustomFishingRecipeSource disabled = source(false, loots());
        assertFalse(disabled.ready());
        assertThrows(IllegalStateException.class, disabled::capture);
    }

    private CustomFishingRecipeSource source(boolean enabled,
                                             List<CustomFishingDataSource.LootView> loots) {
        return new CustomFishingRecipeSource(
                this.root,
                () -> enabled,
                new FakeData(loots, Map.of()),
                SourceText.fallbacks(),
                null);
    }

    private static List<CustomFishingDataSource.LootView> loots() {
        return List.of(
                loot("carp", "Carp", "ITEM", "river", "no_star"),
                loot("sardine", "Sardine", "ITEM", "ocean", "silver_star"),
                loot("skeleton", "Skeleton", "ENTITY"),
                loot("tuna", "Tuna", "ITEM", "ocean", "no_star"));
    }

    private static CustomFishingDataSource.LootView loot(String id, String nick,
                                                         String type, String... groups) {
        return new CustomFishingDataSource.LootView(
                id, nick, type, List.of(groups),
                false, false, false, true, false);
    }

    private record FakeData(List<CustomFishingDataSource.LootView> loots, Map<String, ItemStack> items)
            implements CustomFishingDataSource {
        @Override
        public boolean ready() {
            return true;
        }

        @Override
        public ItemStack lootIcon(LootView loot) {
            return items.get(loot.id());
        }

        @Override
        public String craftEngineItemId(ItemStack stack) {
            return stack != null && stack.getType() == Material.PAPER ? "test:gem" : null;
        }

        @Override
        public ItemStack itemIcon(String itemId) {
            return null;
        }

        @Override
        public long runtimeFingerprint() {
            return 1L;
        }
    }
}
