package dev.che1s.craftenginerecipe.integration.kaleidoscope;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class KaleidoscopeRecipeSourceTest {
    @Test
    void capturesEveryRuntimeFamilyInOneSnapshotAndKeepsTheirIdentitiesSeparate() {
        Registry registry = new Registry();
        registry.accurate.put(Appliance.STEAMER, List.of(accurate()));
        registry.flex.put(Appliance.POT, List.of(flex()));
        registry.chopping = List.of(chopping("SINGLE_EXTRA"));
        registry.teapot = List.of(teapot());

        List<DisplayRecipe> entries = source(registry).capture();

        assertEquals(1, registry.snapshots);
        assertFalse(registry.reading);
        assertEquals(4, entries.size());
        assertEquals(4, entries.stream().map(DisplayRecipe::id).distinct().count());
        assertTrue(entries.stream().allMatch(entry -> entry.id().startsWith("kc:")));
        assertTrue(entries.stream().allMatch(entry -> entry.permission().equals("kaleidoscopecookery.recipe.browse")));
        assertTrue(entries.stream().allMatch(entry -> entry.workstation().id().startsWith("kc:")));
        assertTrue(entries.stream().allMatch(entry -> entry.layout().pattern().equals(List.of(
                "     AAAA", "     AAAA", "     AAAA", "         ", "     BBBB", "     BBBB"))));
        assertEquals("KaleidoscopeLib", KaleidoscopeRecipeSource.PLUGIN_NAME);
    }

    @Test
    void keepsExactBatchesOfOneDishAndRepeatedIngredientSlotsInTheSameSnapshot() {
        Registry registry = new Registry();
        K leaf = k("kaleidoscopecookery:fresh_tea_leaves");
        K result = k("kaleidoscopecookery:dried_tea_leaves");
        var single = new Exact(k("kaleidoscopecookery:tea_dry_1"), result, Appliance.POT,
                List.of(leaf), List.of(), null, 1, 200, 3, List.of());
        var batch = new Exact(k("kaleidoscopecookery:tea_dry_2"), result, Appliance.POT,
                List.of(leaf, leaf), List.of(), k("minecraft:air"), 2, 200, 3, List.of());
        registry.dishes.put(Appliance.POT, Map.of(result, List.of(
                new Variant(single, false), new Variant(batch, false))));

        var entries = source(registry).capture();

        assertEquals(1, registry.snapshots);
        assertEquals(List.of("kc:flex/exact/pot/kaleidoscopecookery/tea_dry_1",
                        "kc:flex/exact/pot/kaleidoscopecookery/tea_dry_2"),
                entries.stream().map(DisplayRecipe::id).toList());
        assertTrue(entries.stream().allMatch(entry -> "kc:pot".equals(entry.workstation().id())
                && "kaleidoscopecookery.recipe.browse".equals(entry.permission())));
        assertTrue(entries.stream().flatMap(entry -> entry.ingredients().stream())
                .noneMatch(i -> i.role() == RecipeIngredient.Role.CONTAINER));
        var second = entries.getLast();
        var inputs = second.ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.INGREDIENT).toList();
        assertEquals(List.of(5, 6), inputs.stream().map(RecipeIngredient::slot).toList());
        assertTrue(inputs.stream().allMatch(i -> i.amount() == 1 && i.choices().equals(List.of(RecipeItem.of(leaf.value())))));
        assertEquals(1, entries.getFirst().results().getFirst().amount());
        assertEquals(2, second.results().getFirst().amount());
        assertEquals(result.value(), second.results().getFirst().item().id());
        assertTrue(second.description().stream().anyMatch(text -> text.contains("200 tick")));
        assertTrue(second.description().stream().anyMatch(text -> text.contains("翻炒次数") && text.contains("3")));
    }

    @Test
    void separatesFixedAndProportionalBatchesEvenWithTheSameId() {
        Registry registry = new Registry();
        var recipe = new Exact(k("test:shared"), k("test:tea"), Appliance.POT,
                List.of(k("test:leaf")), List.of(), null, 1, 200, 3, List.of());
        registry.dishes.put(Appliance.POT, Map.of(recipe.result(), List.of(
                new Variant(recipe, false), new Variant(recipe, true), new Variant(recipe, false))));

        assertEquals(List.of("kc:flex/exact/pot/test/shared", "kc:flex/proportional/pot/test/shared"),
                source(registry).capture().stream().map(DisplayRecipe::id).toList());
    }

    @Test
    void keepsAlsoAcceptAsOneInputWithoutMixingMenuOverrides() {
        Registry registry = new Registry();
        var a = accurate();
        var c = chopping("SINGLE_EXTRA");
        var alt = k("test:alternative");
        registry.accurate.put(Appliance.STEAMER, List.of(a, new Accurate(a.id(), alt, a.results(),
                a.rotations(), a.resultCount(), a.lore(), a.cookingTime()), a));
        registry.chopping = List.of(c, new Chopping(c.id(), alt, c.stage(), c.mode(), c.results(), c.extras()), c);
        registry.menuChopping = List.of(new Chopping(c.id(), k("test:menu"), c.stage(), c.mode(), c.results(), c.extras()));

        var entries = source(registry, null, null, null, null, List.of(),
                new KaleidoscopeRecipeSource.Options(true, true, true, true)).capture();

        assertEquals(2, entries.size());
        for (var entry : entries) {
            var inputs = entry.ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.INGREDIENT).toList();
            assertEquals(1, inputs.size());
            assertEquals(List.of("minecraft:beef", "test:alternative"),
                    inputs.getFirst().choices().stream().map(RecipeItem::id).toList());
        }
    }

    @Test
    void readsProportionalSlotOptionsAndOneLiquidChoiceWithBaseYield() {
        Registry registry = new Registry();
        K bean = k("test:bean");
        K rice = k("test:rice");
        var recipe = new Exact(k("test:flex_stockpot/porridge"), k("test:porridge"), Appliance.STOCKPOT,
                List.of(bean, rice), List.of(k("minecraft:water"), k("minecraft:milk_bucket")),
                k("minecraft:bowl"), 3, 300, 0, List.of(
                        Set.of(bean, k("test:adzuki"), k("minecraft:cocoa_beans")), Set.of(rice)));
        registry.dishes.put(Appliance.STOCKPOT, Map.of(recipe.result(), List.of(new Variant(recipe, true))));
        var options = new KaleidoscopeRecipeSource.Options(false, false, false, false, false);

        var entry = source(registry, null, null, null, null, List.of(), options).capture().getFirst();

        assertEquals("kc:flex/proportional/stockpot/test/flex_stockpot/porridge", entry.id());
        assertEquals("kc:stockpot", entry.workstation().id());
        assertNull(entry.permission());
        var inputs = entry.ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.INGREDIENT).toList();
        assertEquals(2, inputs.size());
        assertTrue(inputs.stream().allMatch(i -> i.amount() == 1));
        assertEquals(List.of("test:bean", "minecraft:cocoa_beans", "test:adzuki"),
                inputs.getFirst().choices().stream().map(RecipeItem::id).toList());
        assertEquals(List.of(RecipeItem.of(rice.value())), inputs.getLast().choices());
        assertTrue(entry.ingredients().stream().anyMatch(i -> i.role() == RecipeIngredient.Role.CONTAINER
                && i.choices().equals(List.of(RecipeItem.of("minecraft:bowl")))));
        var liquids = entry.ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.INFO
                && !KaleidoscopeRecipeSource.isInformationIngredient(entry.id(), i)).toList();
        assertEquals(1, liquids.size());
        assertEquals(List.of("minecraft:water_bucket", "minecraft:milk_bucket"),
                liquids.getFirst().choices().stream().map(RecipeItem::id).toList());
        assertEquals(3, entry.results().getFirst().amount());
        assertTrue(entry.results().getFirst().note().contains("基础份数"));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("300 tick")));
    }

    @Test
    void cookbookFiltersCoveredFlexRecipesEvenWhenTheMenuAlsoContainsThem() {
        Registry registry = new Registry();
        var covered = flex();
        var exact = new Exact(k("test:pot/stew"), covered.result(), Appliance.POT,
                List.of(k("minecraft:beef"), k("minecraft:beef"), k("test:vegetable")),
                covered.liquids(), covered.carrier(), 1, 200, 3, List.of());
        registry.dishes.put(Appliance.POT, Map.of(exact.result(), List.of(new Variant(exact, false))));
        var extra = new Flex(k("test:extra"), k("test:soup"), Map.of(k("minecraft:potato"), 1),
                List.of(), null, true, true, 0, 4);
        var menuOnly = new Flex(k("test:menu"), k("test:dish"), Map.of(k("minecraft:beetroot"), 1),
                List.of(), null, true, true, 0, 4);
        var menuCopy = new Flex(exact.id(), covered.result(), covered.perfect(), covered.liquids(),
                covered.carrier(), true, true, 0, 3);
        registry.flex.put(Appliance.POT, List.of(covered, extra));
        registry.additional.put(Appliance.POT, List.of(extra));
        registry.menuFlex.put(Appliance.POT, List.of(covered, extra, menuCopy, menuOnly));

        var normal = source(registry).capture();
        assertEquals(2, normal.size());
        assertTrue(normal.stream().anyMatch(entry -> entry.id().equals("kc:flex/exact/pot/test/pot/stew")));
        assertTrue(normal.stream().anyMatch(entry -> entry.id().equals("kc:flex/pot/test/extra")));
        assertFalse(registry.menuRead);

        var withMenu = source(registry, null, null, null, null, List.of(),
                new KaleidoscopeRecipeSource.Options(true, true, true, true)).capture();
        assertTrue(registry.menuRead);
        assertEquals(3, withMenu.size());
        assertEquals(Set.of("kc:flex/exact/pot/test/pot/stew", "kc:flex/pot/test/extra", "kc:flex/pot/test/menu"),
                Set.copyOf(withMenu.stream().map(DisplayRecipe::id).toList()));
    }

    @Test
    void disablingBrowsePermissionExportsPublicRecipesForEveryRuntimeFamily() {
        Registry registry = new Registry();
        registry.accurate.put(Appliance.STEAMER, List.of(accurate()));
        registry.flex.put(Appliance.POT, List.of(flex()));
        registry.chopping = List.of(chopping("SINGLE_EXTRA"));
        registry.teapot = List.of(teapot());
        var options = new KaleidoscopeRecipeSource.Options(false, true, true, true, false);
        var recipes = source(registry, null, null, null, null, List.of(), options).capture();
        assertEquals(4, recipes.size());
        assertTrue(recipes.stream().allMatch(recipe -> recipe.permission() == null && recipe.visibility() == null));
    }

    @Test
    void importsMenuInjectionsOnlyWhenExplicitlyEnabledAndDeduplicatesByRecipeId() {
        Registry registry = new Registry();
        registry.flex.put(Appliance.POT, List.of(flex()));
        registry.menuFlex.put(Appliance.POT, List.of(flex(), new Flex(
                k("test:menu_only"), k("test:menu_stew"), Map.of(k("minecraft:beef"), 1),
                List.of(), k("minecraft:bowl"), true, true, 0, 4)));

        KaleidoscopeRecipeSource disabled = source(registry);
        assertEquals(1, disabled.capture().size());
        assertFalse(registry.menuRead);

        registry.menuRead = false;
        KaleidoscopeRecipeSource enabled = source(registry, null, null, null, null, List.of(),
                new KaleidoscopeRecipeSource.Options(true, true, true, true));
        List<DisplayRecipe> entries = enabled.capture();

        assertTrue(registry.menuRead);
        assertEquals(2, entries.size());
        assertEquals(2, entries.stream().map(DisplayRecipe::id).distinct().count());
        assertTrue(entries.stream().anyMatch(entry -> entry.id().contains("test/menu_only")));
    }

    @Test
    void expandsEquivalentTagsAndStationAllowedItemsWithoutPluginSpecificLogic() {
        Registry registry = new Registry();
        registry.flex.put(Appliance.POT, List.of(flex()));
        Tags tags = new Tags();
        tags.members.put(k("test:meat"), Set.of("minecraft:porkchop", "craftengine:test:alternative_meat"));
        Groups groups = new Groups();
        groups.canonical.put(k("minecraft:beef"), k("test:meat"));
        groups.canonical.put(k("minecraft:porkchop"), k("test:meat"));
        groups.canonical.put(k("test:alternative_meat"), k("test:meat"));
        groups.canonical.put(k("test:allowed_meat"), k("test:meat"));
        Allowed allowed = new Allowed(Set.of("test:allowed_meat"));

        KaleidoscopeRecipeSource source = source(registry, tags, groups, allowed, null,
                List.of(k("minecraft:beef"), k("test:alternative_meat"), k("test:allowed_meat")));
        DisplayRecipe entry = source.capture().getFirst();

        List<String> choices = entry.ingredients().stream()
                .filter(ingredient -> ingredient.role() == RecipeIngredient.Role.INGREDIENT)
                .findFirst().orElseThrow().choices().stream().map(RecipeItem::id).toList();
        assertEquals(Set.of("minecraft:beef", "minecraft:porkchop", "test:alternative_meat", "test:allowed_meat"),
                Set.copyOf(choices));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("另注册了 1")));
    }

    @Test
    void exposesRegisteredSoupBasesOnlyForFlexibleStockpotLiquidConditions() {
        Registry registry = new Registry();
        Map<K, Integer> perfect = new LinkedHashMap<>();
        perfect.put(k("minecraft:beef"), 1);
        registry.flex.put(Appliance.STOCKPOT, List.of(new Flex(
                k("test:stockpot"), k("test:soup"), perfect, List.of(), k("minecraft:bowl"),
                true, true, 0, 0)));
        Groups groups = new Groups();
        Soups soups = new Soups(List.of(k("test:broth"), k("minecraft:water")));

        KaleidoscopeRecipeSource source = source(registry, null, groups, null, soups, List.of());
        DisplayRecipe entry = source.capture().getFirst();

        List<String> liquids = entry.ingredients().stream()
                .filter(ingredient -> ingredient.role() == RecipeIngredient.Role.INFO)
                .flatMap(ingredient -> ingredient.choices().stream())
                .map(RecipeItem::id)
                .toList();
        assertTrue(liquids.contains("test:broth"));
        assertTrue(liquids.contains("minecraft:water_bucket"));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("2 种")));
    }

    @Test
    void mapsTheSevenWorkstationBackgrounds() {
        assertEquals("cer_kc_gui:standard_chopping_board_gui", KaleidoscopeRecipeSource.backgroundImage("kc:chopping_board"));
        assertEquals("cer_kc_gui:standard_millstone_gui", KaleidoscopeRecipeSource.backgroundImage("kc:millstone"));
        assertEquals("cer_kc_gui:standard_pot_gui", KaleidoscopeRecipeSource.backgroundImage("kc:pot"));
        assertEquals("cer_kc_gui:standard_shawarma_spit_gui", KaleidoscopeRecipeSource.backgroundImage("kc:shawarma"));
        assertEquals("cer_kc_gui:standard_stockpot_gui", KaleidoscopeRecipeSource.backgroundImage("kc:stockpot"));
        assertEquals("cer_kc_gui:standard_steamer_full_lid", KaleidoscopeRecipeSource.backgroundImage("kc:steamer"));
        assertEquals("cer_kc_gui:standard_teapot_gui", KaleidoscopeRecipeSource.backgroundImage("kc:teapot"));
        assertNull(KaleidoscopeRecipeSource.backgroundImage("kc:unknown"));
    }

    @Test
    void classifiesOnlyItemSpecificNotesForItemLore() {
        assertEquals("flex.container",
                KaleidoscopeRecipeSource.itemNoteKey("kc:flex/pot/test/recipe", RecipeIngredient.Role.CONTAINER));
        assertEquals("flex.liquid_item",
                KaleidoscopeRecipeSource.itemNoteKey("kc:flex/stockpot/test/recipe", RecipeIngredient.Role.INFO));
        assertEquals("chopping.knife_note",
                KaleidoscopeRecipeSource.itemNoteKey("kc:chopping/test/recipe", RecipeIngredient.Role.TOOL));
        assertEquals("teapot.liquid",
                KaleidoscopeRecipeSource.itemNoteKey("kc:teapot/test/recipe", RecipeIngredient.Role.INFO));
        assertNull(KaleidoscopeRecipeSource.itemNoteKey(
                "kc:accurate/pot/test/recipe", RecipeIngredient.Role.INGREDIENT));
    }

    @Test
    void keepsAllWeightedAccurateResultsCountsLoreAndInheritedProcessing() {
        Registry registry = new Registry();
        registry.accurate.put(Appliance.STEAMER, List.of(accurate()));

        DisplayRecipe entry = source(registry).capture().getFirst();

        assertEquals(2, entry.results().size());
        assertEquals(3, entry.results().getFirst().amount());
        assertEquals("craftengine", entry.results().getFirst().item().provider());
        assertEquals("kaleidoscopecookery:dish", entry.results().getFirst().item().id());
        assertEquals(List.of("<gold>熟食"), entry.results().getFirst().item().lore());
        assertTrue(entry.results().getFirst().note().contains("80"));
        assertTrue(entry.results().getLast().note().contains("20"));
        List<RecipeIngredient> infoPanels = entry.ingredients().stream()
                .filter(ingredient -> KaleidoscopeRecipeSource.isInformationIngredient(entry.id(), ingredient))
                .toList();
        assertEquals(List.of(33, 34), infoPanels.stream().map(RecipeIngredient::slot).toList());
        assertEquals(List.of("cer", "cer"),
                infoPanels.stream().map(panel -> panel.choices().getFirst().provider()).toList());
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("不是百分比")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("继承厨具默认值")));
        assertEquals("minecraft", entry.ingredients().getFirst().choices().getFirst().provider());
        assertEquals(5, entry.ingredients().getFirst().slot());
        assertEquals(List.of(41, 42), entry.results().stream().map(result -> result.slot()).toList());
    }

    @Test
    void showsSeedDependentFlexYieldContainersAndLiquidConditions() {
        Registry registry = new Registry();
        registry.flex.put(Appliance.POT, List.of(flex()));

        DisplayRecipe entry = source(registry).capture().getFirst();

        assertEquals(2, entry.ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.INGREDIENT).count());
        assertEquals(2, entry.ingredients().getFirst().amount());
        assertTrue(entry.ingredients().stream().anyMatch(i -> i.role() == RecipeIngredient.Role.CONTAINER
                && i.choices().getFirst().id().equals("minecraft:bowl")));
        assertTrue(entry.ingredients().stream().anyMatch(i -> i.role() == RecipeIngredient.Role.INFO
                && i.choices().getFirst().id().equals("minecraft:water_bucket")));
        assertEquals(1, entry.results().getFirst().amount());
        assertTrue(entry.results().getFirst().note().contains("实际份数"));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("最佳用量随世界种子变化")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("等效食材")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("动态修改")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("翻炒次数")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("200 tick")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("品质")));
        assertFalse(entry.description().stream().anyMatch(text -> text.contains("越接近理想配比")));
        assertFalse(entry.description().stream().anyMatch(text -> text.contains("右键锅盛出")));
        assertEquals(List.of(5, 6, 7, 8, 33, 34),
                entry.ingredients().stream().map(RecipeIngredient::slot).toList());
        assertEquals(41, entry.results().getFirst().slot());
    }

    @Test
    void preservesChoppingExtrasAndResolvesCyclicKnifeTagsAndRuntimeKnives() {
        Registry registry = new Registry();
        registry.chopping = List.of(chopping("SINGLE_EXTRA"));
        Tags tags = new Tags();
        tags.members.put(k("kaleidoscopecookery:kitchen_knife"), Set.of("#test:nested", "craftengine:test:knife", "craftengine:minecraft:custom_knife"));
        tags.members.put(k("test:nested"), Set.of("#kaleidoscopecookery:kitchen_knife", "minecraft:iron_sword"));
        KaleidoscopeRecipeSource source = new KaleidoscopeRecipeSource(registry, List.of(Appliance.values()),
                null, tags, new Knives(), () -> true);

        DisplayRecipe entry = source.capture().getFirst();

        assertEquals(3, entry.results().size());
        assertEquals(2, entry.results().getFirst().amount());
        assertTrue(entry.results().getLast().note().contains("副产物"));
        assertTrue(entry.results().getLast().note().contains("25%"));
        List<RecipeItem> choices = entry.ingredients().stream().filter(i -> i.role() == RecipeIngredient.Role.TOOL)
                .findFirst().orElseThrow().choices();
        assertEquals(Set.of("test:knife", "test:runtime_knife", "minecraft:iron_sword", "minecraft:custom_knife"),
                choices.stream().map(RecipeItem::id).collect(java.util.stream.Collectors.toSet()));
        assertTrue(choices.stream().filter(i -> i.id().equals("test:knife")).allMatch(i -> i.provider().equals("craftengine")));
        assertTrue(choices.stream().filter(i -> i.id().equals("minecraft:custom_knife")).allMatch(i -> i.provider().equals("craftengine")));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("切配刀数：4")));
        assertFalse(entry.description().stream().anyMatch(text -> text.contains("需要菜刀")));
    }

    @Test
    void describesIndependentRollsAndFallbackInsteadOfInventingFinalDropRates() {
        Registry registry = new Registry();
        registry.chopping = List.of(chopping("MULTI_RANDOM"));

        DisplayRecipe entry = source(registry).capture().getFirst();

        assertEquals(2, entry.results().size(), "extras only apply to SINGLE_EXTRA");
        assertTrue(entry.results().getFirst().note().contains("独立判定"));
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("保底") && text.contains("不是") && text.contains("最终掉率")));
    }

    @Test
    void retainsTeapotLiquidAmountsTimeAndSourceStyle() {
        Registry registry = new Registry();
        registry.teapot = List.of(teapot());
        KaleidoscopeRecipeSource source = new KaleidoscopeRecipeSource(registry, List.of(Appliance.values()),
                new Style(), null, null, () -> true);

        DisplayRecipe entry = source.capture().getFirst();

        assertEquals("森罗物语·定制茶壶", entry.workstation().name());
        assertEquals("test:teapot_icon", entry.workstation().icon().id());
        assertEquals(2, entry.ingredients().getFirst().amount());
        assertEquals(4, entry.results().getFirst().amount());
        assertTrue(entry.ingredients().stream().anyMatch(ingredient ->
                ingredient.role() == RecipeIngredient.Role.INFO
                        && ingredient.choices().getFirst().id().equals("minecraft:water_bucket")));
        assertEquals(2, entry.ingredients().stream()
                .filter(ingredient -> KaleidoscopeRecipeSource.isInformationIngredient(entry.id(), ingredient))
                .count());
        assertTrue(entry.description().stream().anyMatch(text -> text.contains("200 tick")));
        assertFalse(entry.description().stream().anyMatch(text -> text.contains("所需液体")));
    }

    @Test
    void exposesGenerationAndRejectsCapturingAnUnreadyRegistry() {
        Registry registry = new Registry();
        KaleidoscopeRecipeSource source = source(registry);
        assertTrue(source.ready());
        assertEquals(7L, source.revision());
        registry.generation = 8;
        assertEquals(8L, source.revision());
        registry.loading = true;
        assertFalse(source.ready());
        assertThrows(IllegalStateException.class, source::capture);
        assertEquals(0, registry.snapshots);
        registry.loading = false;
        assertFalse(new KaleidoscopeRecipeSource(registry, List.of(Appliance.values()), null, null, null, () -> false).ready());
    }

    @Test
    void propagatesSourceFailureInsteadOfPublishingAnIncompleteRecipeSet() {
        Registry registry = new Registry();
        registry.failure = new IllegalArgumentException("registry failure");

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, () -> source(registry).capture());

        assertSame(registry.failure, thrown);
        assertFalse(registry.reading);
    }

    private static KaleidoscopeRecipeSource source(Registry registry) {
        return new KaleidoscopeRecipeSource(registry, List.of(Appliance.values()), null, null, null, () -> true);
    }

    private static KaleidoscopeRecipeSource source(Registry registry, Tags tags, Groups groups, Allowed allowed,
                                                   Soups soups, List<K> knownItems) {
        return source(registry, tags, groups, allowed, soups, knownItems,
                new KaleidoscopeRecipeSource.Options(false, true, true, true));
    }

    private static KaleidoscopeRecipeSource source(Registry registry, Tags tags, Groups groups, Allowed allowed,
                                                   Soups soups, List<K> knownItems,
                                                   KaleidoscopeRecipeSource.Options options) {
        return new KaleidoscopeRecipeSource(registry, List.of(Appliance.values()), null, tags, null,
                groups, allowed, soups, () -> knownItems, () -> true,
                dev.che1s.craftenginerecipe.api.RecipeLayout.patterned(
                        List.of("     AAAA", "     AAAA", "     AAAA", "         ", "     BBBB", "     BBBB"),
                        null),
                null, options);
    }

    private static Accurate accurate() {
        return new Accurate(k("test:shared"), k("minecraft:beef"),
                List.of(new Weighted(k("kaleidoscopecookery:dish"), 80), new Weighted(k("minecraft:charcoal"), 20)),
                0, 3, List.of("<gold>熟食"), 0);
    }

    private static Flex flex() {
        Map<K, Integer> perfect = new LinkedHashMap<>();
        perfect.put(k("minecraft:beef"), 2);
        perfect.put(k("test:vegetable"), 1);
        return new Flex(k("test:shared"), k("test:stew"), perfect, List.of(k("minecraft:water")),
                k("minecraft:bowl"), true, true, 0, 8);
    }

    private static Chopping chopping(String mode) {
        return new Chopping(k("test:shared"), k("minecraft:beef"), 4, mode,
                List.of(new Chopped(k("test:slice"), 2, 70), new Chopped(k("test:slice"), 1, 30)),
                List.of(new Chopped(k("test:extra"), 1, 25)));
    }

    private static Teapot teapot() {
        return new Teapot(k("test:shared"), k("minecraft:water"), k("test:tea_leaf"), 2, k("test:tea"), 4, 200);
    }

    private static K k(String id) { return new K(id); }

    public enum Appliance { POT, STOCKPOT, STEAMER, SHAWARMA, MILLSTONE, CHOPPING_BOARD, TEAPOT }
    public record K(String value) { public String asString() { return value; } }
    public record Weighted(K key, int weight) {}
    public record Chopped(K key, int count, int weight) {}
    public record Accurate(K id, K input, List<Weighted> results, int rotations, int resultCount, List<String> lore, int cookingTime) {}
    public record Flex(K id, K result, Map<K, Integer> perfect, List<K> liquids, K carrier,
                       boolean useEquivalentFoods, boolean useSeasonings, int cookingTime, int stirFryCount) {}
    public record Exact(K id, K result, Appliance cook, List<K> ingredients, List<K> liquids, K carrier,
                        int count, int cookingTime, int stirFryCount, List<Set<K>> choices) {}
    public record Variant(Exact recipe, boolean proportional) {
        public List<K> options(int slot) {
            K primary = recipe.ingredients().get(slot);
            if (recipe.choices().isEmpty()) return List.of(primary);
            return recipe.choices().get(slot).stream()
                    .sorted(Comparator.comparing((K key) -> !key.equals(primary)).thenComparing(K::asString))
                    .toList();
        }
    }
    public record Chopping(K id, K input, int stage, String mode, List<Chopped> results, List<Chopped> extras) {}
    public record Teapot(K id, K fluid, K input, int ingredientCount, K result, int resultCount, int time) {}

    public static class Registry {
        final Map<Appliance, List<?>> accurate = new EnumMap<>(Appliance.class);
        final Map<Appliance, List<?>> flex = new EnumMap<>(Appliance.class);
        final Map<Appliance, Map<K, List<Variant>>> dishes = new EnumMap<>(Appliance.class);
        final Map<Appliance, List<?>> additional = new EnumMap<>(Appliance.class);
        final Map<Appliance, List<?>> menuAccurate = new EnumMap<>(Appliance.class);
        final Map<Appliance, List<?>> menuFlex = new EnumMap<>(Appliance.class);
        List<?> chopping = List.of();
        List<?> teapot = List.of();
        List<?> menuChopping = List.of();
        List<?> menuTeapot = List.of();
        boolean reading;
        boolean loading;
        boolean menuRead;
        int snapshots;
        long generation = 7;
        RuntimeException failure;

        public long generation() { return generation; }
        public boolean isConfigurationLoading() { return loading; }
        public <T> T readSnapshot(Supplier<T> action) {
            assertFalse(reading);
            reading = true;
            snapshots++;
            try { return action.get(); }
            finally { reading = false; }
        }
        public List<?> accurateRecipes(Appliance appliance) {
            assertTrue(reading, "all registry tables must be read within readSnapshot");
            if (failure != null) throw failure;
            return accurate.getOrDefault(appliance, List.of());
        }
        public List<?> flexRecipes(Appliance appliance) {
            assertTrue(reading);
            return flex.getOrDefault(appliance, List.of());
        }
        public Cookbook cookbook() {
            assertTrue(reading, "the cookbook must come from the same snapshot as the other tables");
            return new Cookbook();
        }
        public class Cookbook {
            public Map<K, List<Variant>> dishes(Appliance appliance) {
                assertTrue(reading);
                return dishes.getOrDefault(appliance, Map.of());
            }
            public List<?> additional(Appliance appliance) {
                assertTrue(reading);
                return additional.getOrDefault(appliance, flexRecipes(appliance));
            }
        }
        public List<?> choppingRecipes() { assertTrue(reading); return chopping; }
        public List<?> teapotRecipes() { assertTrue(reading); return teapot; }
        public List<?> menuAccurateRecipes(Appliance appliance) {
            menuRead = true;
            return menuAccurate.getOrDefault(appliance, List.of());
        }
        public List<?> menuFlexRecipes(Appliance appliance) {
            menuRead = true;
            return menuFlex.getOrDefault(appliance, List.of());
        }
        public List<?> menuChoppingRecipes() {
            menuRead = true;
            return menuChopping;
        }
        public List<?> menuTeapotRecipes() {
            menuRead = true;
            return menuTeapot;
        }
    }

    public static class Tags {
        final Map<K, Set<String>> members = new LinkedHashMap<>();
        public Set<K> keys() { return members.keySet(); }
        public Set<String> members(K tag) { return members.getOrDefault(tag, Set.of()); }
    }

    public static class Knives {
        public Set<String> registeredIds() { return Set.of("craftengine:test:runtime_knife"); }
    }

    public static class Groups {
        final Map<K, K> canonical = new LinkedHashMap<>();
        public K canonical(K key) { return canonical.getOrDefault(key, key); }
    }

    public static class Allowed {
        final Set<String> ids;
        public Allowed(Set<String> ids) { this.ids = Set.copyOf(ids); }
        public boolean isAllowed(Appliance appliance, K key) { return ids.contains(key.value()); }
    }

    public static class Soups {
        final List<K> keys;
        public Soups(List<K> keys) { this.keys = List.copyOf(keys); }
        public List<K> keys() { return keys; }
    }

    public static class Style {
        public K applianceIcon(Appliance appliance) { return k("test:teapot_icon"); }
        public String applianceName(Appliance appliance) { return "定制茶壶"; }
        public K liquidIcon(K liquid) { return k("minecraft:water_bucket"); }
    }
}
