package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.internal.ApiRecipeCompiler;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ExternalRecipeSnapshotTest {
    private static final RecipeItem TOMATO = RecipeItem.of("garden:tomato");
    private static final RecipeItem STEW = RecipeItem.of("garden:stew");
    private static final RecipeItem CARROT = RecipeItem.of("minecraft:carrot");

    @Test
    void preservesAllRecipesForOneOutputAndTheirSourceOrder() {
        RecipeEntry first = entry("custom", "garden:first", List.of(), List.of(result(STEW)));
        RecipeEntry second = entry("addon", "garden:second", List.of(), List.of(result(STEW)));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(second, first));
        assertEquals(List.of(second, first), snapshot.results().get(ExternalRecipeSnapshot.key(STEW)));
        assertEquals(List.of(first), snapshot.stations().get("cer-station:custom/garden:pot"));
        assertEquals(List.of(second), snapshot.stations().get("cer-station:addon/garden:pot"));
        assertEquals(List.of(second, first), snapshot.entries());
    }

    @Test
    void extensionsCanContributeToAnExistingStationWithTheSameLocalRecipeId() {
        var a = entry("garden", "garden:soup", List.of(), List.of(result(STEW)));
        var b = new RecipeEntry("addon", null, a.display(), () -> true, "garden");
        var snapshot = ExternalRecipeSnapshot.compile(List.of(a, b));
        assertEquals(List.of(a, b), snapshot.stations().get(snapshot.stationKey(a.stationAddress())));
        assertEquals("cer-recipe:garden/garden:soup", a.recipeAddress());
        assertEquals("cer-recipe:addon/garden:soup", b.recipeAddress());
        assertEquals("cer-station:garden/garden:pot", b.stationAddress());
        assertThrows(IllegalArgumentException.class, () -> ExternalRecipeSnapshot.compile(List.of(a, a)));
    }

    @Test
    void indexesEveryAlternativeAndNonDecorativeRole() {
        RecipeItem knife = RecipeItem.of("garden:knife");
        RecipeItem bowl = RecipeItem.of("minecraft:bowl");
        RecipeItem coal = RecipeItem.of("minecraft:coal");
        RecipeItem clock = RecipeItem.of("minecraft:clock");
        RecipeEntry recipe = entry("custom", "garden:first", List.of(
                ingredient(RecipeIngredient.Role.INGREDIENT, TOMATO, CARROT),
                ingredient(RecipeIngredient.Role.TOOL, knife),
                ingredient(RecipeIngredient.Role.CONTAINER, bowl),
                ingredient(RecipeIngredient.Role.FUEL, coal),
                ingredient(RecipeIngredient.Role.INFO, clock)), List.of(result(STEW)));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(recipe));
        for (RecipeItem input : List.of(TOMATO, CARROT, knife, bowl, coal)) {
            assertEquals(List.of(recipe), snapshot.usages().get(ExternalRecipeSnapshot.key(input)));
            assertTrue(snapshot.items().containsKey(ExternalRecipeSnapshot.key(input)));
        }
        assertFalse(snapshot.usages().containsKey(ExternalRecipeSnapshot.key(clock)));
        assertTrue(snapshot.items().containsKey(ExternalRecipeSnapshot.key(clock)));
        assertEquals(List.of(ExternalRecipeSnapshot.key(clock)), snapshot.search().search("cer-item:minecraft/minecraft:clock", 5));
        assertEquals(List.of(recipe), snapshot.usages().get(Key.of("minecraft:cauldron")));
    }

    @Test
    void deduplicatesMatchingKeysWithinARecipeWithoutReorderingRecipesOrOutputs() {
        RecipeEntry first = entry("custom", "garden:first", List.of(
                ingredient(RecipeIngredient.Role.INGREDIENT, TOMATO, TOMATO),
                ingredient(RecipeIngredient.Role.CONTAINER, TOMATO)),
                List.of(result(STEW), result(CARROT), result(STEW)));
        RecipeEntry second = entry("custom", "garden:second", List.of(ingredient(RecipeIngredient.Role.INGREDIENT, TOMATO)),
                List.of(result(STEW)));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(first, second));
        assertEquals(List.of(first, second), snapshot.results().get(ExternalRecipeSnapshot.key(STEW)));
        assertEquals(List.of(first, second), snapshot.usages().get(ExternalRecipeSnapshot.key(TOMATO)));
        assertEquals(List.of(first), snapshot.results().get(ExternalRecipeSnapshot.key(CARROT)));
        assertEquals(List.of(ExternalRecipeSnapshot.key(STEW), ExternalRecipeSnapshot.key(CARROT)),
                List.copyOf(snapshot.results().keySet()));
    }

    @Test
    void separatesOpaqueProviderIdentitiesAndUnifiesSharedCraftEngineItems() {
        RecipeItem firstProvider = RecipeItem.of("first", "garden:tomato");
        RecipeItem secondProvider = RecipeItem.of("second", "garden:tomato");
        assertNotEquals(ExternalRecipeSnapshot.key(firstProvider), ExternalRecipeSnapshot.key(secondProvider));
        assertNotEquals(ExternalRecipeSnapshot.key(firstProvider), ExternalRecipeSnapshot.key(TOMATO));
        assertNotEquals(ExternalRecipeSnapshot.key(RecipeItem.of("first", "a:b")),
                ExternalRecipeSnapshot.key(RecipeItem.of("first", "a/b")));
        assertEquals(Key.of("garden:tomato"), ExternalRecipeSnapshot.key(TOMATO));
        assertEquals(Key.of("minecraft:carrot"), ExternalRecipeSnapshot.key(CARROT));

        RecipeItem sameCeIdentity = new RecipeItem("craftengine", "garden:tomato", null, "另一来源的图标", List.of());
        RecipeEntry producer = entry("private-kitchen", "garden:produce", List.of(), List.of(result(sameCeIdentity)));
        RecipeEntry consumer = entry("custom", "garden:consume", List.of(ingredient(RecipeIngredient.Role.INGREDIENT, TOMATO)), List.of(result(STEW)));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(producer, consumer));
        assertEquals(List.of(producer), snapshot.results().get(Key.of("garden:tomato")));
        assertEquals(List.of(consumer), snapshot.usages().get(Key.of("garden:tomato")));
    }

    @Test
    void mergesDifferentIdsWithIdenticalItemDataAndIgnoresStackAmount() {
        ItemStack firstStack = new TestStack(1, "diamond");
        ItemStack secondStack = new TestStack(16, "diamond");
        RecipeItem firstItem = RecipeItem.stack("first", "first:gem", firstStack);
        RecipeItem secondItem = RecipeItem.stack("second", "second:gem", secondStack);
        RecipeEntry firstRecipe = entry("first", "first:recipe", List.of(), List.of(result(firstItem)));
        RecipeEntry secondRecipe = entry("second", "second:recipe", List.of(), List.of(result(secondItem)));

        var builder = new ExternalRecipeSnapshot.Builder();
        builder.add(firstRecipe);
        builder.add(secondRecipe);
        var prepared = builder.prepare();
        var snapshot = prepared.compile();
        Key firstKey = ExternalRecipeSnapshot.key(firstItem);
        Key secondKey = ExternalRecipeSnapshot.key(secondItem);
        Key canonical = snapshot.canonicalItemKey(firstKey);

        assertEquals(canonical, snapshot.canonicalItemKey(secondKey));
        assertFalse(snapshot.items().containsKey(secondKey));
        assertTrue(snapshot.items().containsKey(canonical));
        assertEquals(List.of(firstRecipe, secondRecipe), snapshot.results().get(firstKey));
        assertEquals(List.of(firstRecipe, secondRecipe), snapshot.results().get(secondKey));
        assertEquals(2, prepared.itemDataRecords().size());
        assertTrue(prepared.itemDataRecords().stream().allMatch(row -> row.fingerprint().length() == 64));
    }

    // 测试服归档中的精确物品快照，与两个已发布的 UUID 地址配对。
    private static Stream<Arguments> skilletItemAliases() {
        return Stream.of(
                Arguments.of("pylon:dough", "minecraft:clay_ball/fe3994a6-c8a9-3c15-a26f-2646f6bb0f50",
                        "H4sIAAAAAAAA/4WQQU7DMBBFP1SIxJVYELriDjlAlqgHYNVtNHGmxcrYrhxbVU7DVbEjpBZYsJnF6P83/48CNtjuKdKBw2y8"
                                + "A5rPCvdmRGONYx3oGDsttPQDiWzwoH1yEcCdgtLenr1jF+cKL1e5iWx760eW2+3CIv7SjwvXeLquxQdWhVehjoHcLBQZu/Mi"
                                + "3rWF1I4+nT7aoqtQHXOKgfSUHQqvNxHTHP331X7MfWo8zjEYd8rZMh3blditsGzd/bEWk8LzexrE6Lc0TSYeSBKXboEHCt06"
                                + "+7XdxMtPYkY2vz7gyPI/pYokp/sC9weG24YBAAA="),
                Arguments.of("pylon:monster_jerky", "minecraft:rotten_flesh/73ade645-b6d7-35eb-9c60-51f71e24c299",
                        "H4sIAAAAAAAA/42QPU7EMBCFB8KKxEgUZJcGcYUcIBVCHIBqW2viTMDEPyt7XOQ0XI2jYKfJIihoXDy99703FgAV3Lwg45FC"
                                + "1N4BtJ81XOoR7q12pAJO3AfPTE5OhuJ7BTvlk2MAuBAglLcn78hxFHC7JSbvxwoalzhoXrFwtQMRkVPAIjx9Zak5jxgfSBRq"
                                + "DQ0HdNEgEzyeFuNdp5lsZ72LTEF+UJiXrvhrqCc0ZkA156SA/YZT2ZwsDoay/nCmp8jeSutHMnLMhzdwHfNK9xbr0g7t2tj/"
                                + "KMuIwy9ECQu4e02D0eo5zbPmI5pEmbMPNGDo11eW7XKm5W9yRrcbevU6tPTPTyjWvPobUyXJjccBAAA="));
    }

    @ParameterizedTest
    @MethodSource("skilletItemAliases")
    void prefersPylonIdOverFarmersDelightSnapshotInEitherSourceOrder(String pylonId, String snapshotId, String encoded) {
        byte[] data = Base64.getDecoder().decode(encoded);
        var owner = RecipeItem.stack("pylon", pylonId, new TestStack(1, data));
        var alias = RecipeItem.stack("farmersdelight", snapshotId, new TestStack(1, data));
        var make = entry("pylon", "test:make", List.of(), List.of(result(owner)));
        var use = entry("farmersdelight", "test:use", List.of(ingredient(RecipeIngredient.Role.INGREDIENT, alias)), List.of());
        var ownerKey = ExternalRecipeSnapshot.key(owner);
        String ownerAddress = CerItemId.format(owner);

        for (var rows : List.of(List.of(make, use), List.of(use, make))) {
            var builder = new ExternalRecipeSnapshot.Builder();
            rows.forEach(builder::add);
            var prepared = builder.prepare();
            var snapshot = prepared.compile();
            for (String address : List.of(ownerAddress, CerItemId.format(alias))) {
                var key = ExternalRecipeSnapshot.key(CerItemId.parse(address));
                assertEquals(ownerKey, snapshot.canonicalItemKey(key));
                assertEquals(List.of(make), snapshot.results().get(key));
                assertEquals(List.of(use), snapshot.usages().get(key));
                assertEquals(List.of(ownerKey), snapshot.search().search(address, 10));
            }
            assertEquals(ownerAddress, CerItemId.format(snapshot.items().get(ownerKey)));
            assertEquals(2, prepared.itemDataRecords().size());
            assertTrue(prepared.itemDataRecords().stream().allMatch(row -> row.canonicalId().equals(ownerAddress)));
        }
    }

    @Test
    void keepsItemsWithDifferentItemDataSeparate() {
        var namedDiamond = new TestStack(1, "named diamond");
        RecipeItem plain = RecipeItem.stack("first", "first:gem", new TestStack(1, "diamond"));
        RecipeItem named = RecipeItem.stack("second", "second:gem", namedDiamond);
        var first = entry("first", "first:recipe", List.of(), List.of(result(plain)));
        var second = entry("second", "second:recipe", List.of(), List.of(result(named)));

        var snapshot = ExternalRecipeSnapshot.compile(List.of(first, second));

        assertNotEquals(snapshot.canonicalItemKey(ExternalRecipeSnapshot.key(plain)),
                snapshot.canonicalItemKey(ExternalRecipeSnapshot.key(named)));
        assertTrue(snapshot.items().containsKey(ExternalRecipeSnapshot.key(plain)));
        assertTrue(snapshot.items().containsKey(ExternalRecipeSnapshot.key(named)));
    }

    @Test
    void resolvesNativeDataAndMergesExternalAliasesInEitherSourceOrder() {
        RecipeItem diamond = RecipeItem.of("minecraft:diamond");
        RecipeItem alias = RecipeItem.stack("customfishing", "customfishing:diamond", new TestStack(16, "diamond"));
        RecipeEntry nativeRecipe = entry("craftengine", "test:native", List.of(), List.of(result(diamond)));
        RecipeEntry fishingRecipe = entry("customfishing", "test:fishing",
                List.of(ingredient(RecipeIngredient.Role.INGREDIENT, alias)), List.of(result(alias)));
        for (var rows : List.of(List.of(nativeRecipe, fishingRecipe), List.of(fishingRecipe, nativeRecipe))) {
            var calls = new java.util.HashMap<String, Integer>();
            var builder = new ExternalRecipeSnapshot.Builder(item -> {
                calls.merge(item.id(), 1, Integer::sum);
                return new TestStack(1, item.id().equals("minecraft:diamond") ? "diamond" : item.id());
            });
            rows.forEach(builder::add);
            var prepared = builder.prepare();
            var snapshot = prepared.compile();
            Key canonical = Key.of("minecraft:diamond");
            assertEquals(canonical, snapshot.canonicalItemKey(ExternalRecipeSnapshot.key(alias)));
            assertEquals("minecraft", snapshot.items().get(canonical).provider());
            assertEquals("minecraft:diamond", snapshot.items().get(canonical).id());
            assertEquals(rows, snapshot.results().get(ExternalRecipeSnapshot.key(alias)));
            assertEquals(List.of(fishingRecipe), snapshot.usages().get(canonical));
            assertEquals(List.of(canonical), snapshot.search().search("customfishing:diamond", 10));
            assertEquals(1, calls.get("minecraft:diamond"));
            assertEquals(16, alias.icon().getAmount());
            var records = prepared.itemDataRecords().stream().filter(row -> row.id().endsWith(":diamond")).toList();
            assertEquals(2, records.size());
            assertEquals(1, records.stream().map(ExternalRecipeSnapshot.ItemDataRecord::fingerprint).distinct().count());
            assertTrue(records.stream().allMatch(row -> row.canonicalId().equals("cer-item:minecraft/minecraft:diamond")));
        }
    }

    @Test
    void archivesNativeAndCraftEngineItemsOnceAndSkipsDecorationResolution() {
        RecipeItem ce = RecipeItem.of("garden:tomato");
        RecipeItem decorative = RecipeItem.of("minecraft:clock");
        RecipeItem decoratedPaper = RecipeItem.stack("gui", "gui:background", new TestStack(1, "decoration"));
        var calls = new java.util.HashMap<String, Integer>();
        var builder = new ExternalRecipeSnapshot.Builder(item -> {
            calls.merge(item.id(), 1, Integer::sum);
            return new TestStack(1, item.id());
        });
        builder.add(entry("api:garden", "test:recipe", List.of(
                ingredient(RecipeIngredient.Role.INGREDIENT, ce),
                ingredient(RecipeIngredient.Role.INFO, decorative, decoratedPaper)), List.of(result(ce))));
        builder.add(entry("api:garden", "test:another", List.of(), List.of(result(ce))));
        var prepared = builder.prepare();
        assertEquals(java.util.Set.of("minecraft:cauldron", "garden:tomato"), calls.keySet());
        assertTrue(calls.values().stream().allMatch(count -> count == 1));
        assertEquals(java.util.Set.of("minecraft", "craftengine"), prepared.itemDataRecords().stream()
                .map(ExternalRecipeSnapshot.ItemDataRecord::source).collect(java.util.stream.Collectors.toSet()));
        assertTrue(prepared.itemDataRecords().stream().noneMatch(row -> row.id().equals(decorative.id())
                || row.id().equals(decoratedPaper.id())));
        assertTrue(prepared.compile().items().containsKey(ExternalRecipeSnapshot.key(decorative)));
    }

    @Test
    void actualIngredientDataWinsOverAnEarlierDecorationWithTheSameId() {
        RecipeItem decoration = RecipeItem.stack("minecraft", "minecraft:paper", new TestStack(1, "decoration"));
        RecipeItem paper = RecipeItem.of("minecraft:paper");
        var builder = new ExternalRecipeSnapshot.Builder(item -> new TestStack(1, item.id()));
        builder.add(entry("custom", "test:decoration", List.of(ingredient(RecipeIngredient.Role.INFO, decoration)), List.of()));
        builder.add(entry("custom", "test:ingredient", List.of(ingredient(RecipeIngredient.Role.INGREDIENT, paper)), List.of()));
        var prepared = builder.prepare();
        var record = prepared.itemDataRecords().stream().filter(row -> row.id().equals("minecraft:paper")).findFirst().orElseThrow();
        assertEquals("minecraft:paper", new String(java.util.Base64.getDecoder().decode(record.data()),
                java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("minecraft:paper", new String(prepared.compile().items().get(Key.of("minecraft:paper")).icon().serializeAsBytes(),
                java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void snapshotsOwnTheirListsAndExposeImmutableMaps() {
        RecipeEntry recipe = entry("custom", "garden:first", List.of(), List.of(result(STEW)));
        List<RecipeEntry> source = new ArrayList<>(List.of(recipe));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(source);
        source.clear();
        assertEquals(List.of(recipe), snapshot.entries());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.results().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.results().get(ExternalRecipeSnapshot.key(STEW)).clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.workstations().clear());
    }

    @Test
    void indexesTranslatedPotionNamesAndLinksOnlyMatchingVariants() {
        var shortBottle = RecipeItem.of("minecraft:splash_potion/potion/minecraft/swiftness");
        var longBottle = RecipeItem.of("minecraft:splash_potion/potion/minecraft/long_swiftness");
        var shortMist = RecipeItem.of("minecraft:lingering_potion/potion/minecraft/swiftness");
        var longMist = RecipeItem.of("minecraft:lingering_potion/potion/minecraft/long_swiftness");
        var shortRecipe = entry("custom", "test:short", List.of(ingredient(RecipeIngredient.Role.CONTAINER, shortBottle)),
                List.of(result(shortMist)));
        var longRecipe = entry("custom", "test:long", List.of(ingredient(RecipeIngredient.Role.CONTAINER, longBottle)),
                List.of(result(longMist)));
        var builder = new ExternalRecipeSnapshot.Builder();
        builder.add(shortRecipe);
        builder.add(longRecipe);
        var index = builder.prepare(id -> java.util.Map.of("zh_CN", "迅捷药水")).compile();
        assertEquals(4, index.search().search("迅捷", 10).size());
        assertEquals(List.of(longRecipe), index.usages().get(ExternalRecipeSnapshot.key(longBottle)));
        assertEquals(List.of(shortRecipe), index.results().get(ExternalRecipeSnapshot.key(shortMist)));
    }

    @Test
    void catalogPrefersAnAvailableIconInEitherSourceOrderWithoutSharingRecipeOverrides() {
        RecipeItem reference = new RecipeItem("private", "stew", null, "<gold>Recipe A", List.of("A lore"));
        RecipeItem exact = new RecipeItem("private", "stew", new TestStack(3), "<green>Recipe B", List.of("B lore"));
        RecipeEntry first = entry("custom", "garden:first", List.of(), List.of(result(reference)));
        RecipeEntry second = entry("api", "garden:second", List.of(), List.of(result(exact)));
        for (List<RecipeEntry> sources : List.of(List.of(first, second), List.of(second, first))) {
            ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(sources);
            RecipeItem catalog = snapshot.items().get(ExternalRecipeSnapshot.key(reference));
            assertNotNull(catalog.icon());
            assertEquals(3, catalog.icon().getAmount());
            assertNull(catalog.name());
            assertNull(catalog.lore());
            catalog.icon().setAmount(8);
            assertEquals(3, catalog.icon().getAmount());
        }
        assertEquals("<gold>Recipe A", first.display().results().getFirst().item().name());
        assertEquals(List.of("B lore"), second.display().results().getFirst().item().lore());
    }

    @Test
    void rejectsDifferentIdentitiesThatWouldShareAnInternalKeyInEitherSourceOrder() {
        RecipeItem foreign = RecipeItem.of("private", "opaque");
        RecipeItem collidingCe = RecipeItem.of("craftengine", ExternalRecipeSnapshot.key(foreign).toString());
        RecipeEntry first = entry("custom", "garden:first", List.of(), List.of(result(foreign)));
        RecipeEntry second = entry("api", "garden:second", List.of(), List.of(result(collidingCe)));
        for (List<RecipeEntry> sources : List.of(List.of(first, second), List.of(second, first))) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> ExternalRecipeSnapshot.compile(sources));
            assertTrue(error.getMessage().contains("Item identity collision"));
            assertTrue(error.getMessage().contains("private/opaque"));
            assertTrue(error.getMessage().contains("craftengine/cer_external:"));
        }
    }

    @Test
    void treatsCraftEngineAndMinecraftProvidersAsAliasesForVanillaIdsInEitherSourceOrder() {
        RecipeItem vanilla = RecipeItem.of("minecraft", "minecraft:carrot");
        RecipeItem throughCe = new RecipeItem("craftengine", "minecraft:carrot", new TestStack(2), "CE recipe name", null);
        RecipeEntry first = entry("custom", "garden:first",
                List.of(ingredient(RecipeIngredient.Role.INGREDIENT, vanilla, throughCe)),
                List.of(result(vanilla), result(throughCe)));
        RecipeEntry second = entry("api", "garden:second",
                List.of(ingredient(RecipeIngredient.Role.CONTAINER, throughCe)), List.of(result(throughCe)));
        Key key = Key.of("minecraft:carrot");
        for (List<RecipeEntry> sources : List.of(List.of(first, second), List.of(second, first))) {
            ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(sources);
            assertEquals(sources, snapshot.results().get(key));
            assertEquals(sources, snapshot.usages().get(key));
            assertEquals("minecraft", snapshot.items().get(key).provider());
            assertEquals(2, snapshot.items().get(key).icon().getAmount());
        }
        assertEquals("craftengine", throughCe.provider());
        assertEquals("CE recipe name", throughCe.name());
    }

    @Test
    void searchesEveryApiNameLanguageAndChinesePinyinFromTheSameCompiledSnapshot() {
        ApiRecipe source = new ApiRecipe("board", new ApiItem("minecraft:crafting_table"), List.of(),
                List.of(new ApiItem("garden:board", LocalizedText.of(Map.of(
                        "zh_CN", "<green>杉木板</green>", "en_US", "Cedar Board", "ja_JP", "杉の板")))));
        DisplayRecipe display = ApiRecipeCompiler.compile("audit", source, "zh_CN").display();
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(
                new RecipeEntry("api:audit", null, display, () -> true)));
        Key board = Key.of("garden:board");
        for (String query : List.of("杉木板", "Cedar Board", "杉の板", "shanmuban", "smb", "shan mu ban")) {
            assertEquals(List.of(board), snapshot.search().search(query, 10), query);
        }
        assertEquals("cedar board", snapshot.search().namesById().get(board));
        assertEquals(List.of(board), snapshot.search().search("garden:board", 1));
    }

    @Test
    void accumulatesLanguageAliasesAcrossRecipesWithoutChangingPrimaryNamePriority() {
        RecipeItem board = new RecipeItem("craftengine", "garden:board", null, "Cedar Board", null,
                Map.of("en_US", "Cedar Board", "zh_CN", "杉木板"));
        RecipeItem sameBoard = new RecipeItem("craftengine", "garden:board", null, "Recipe-specific Board", null,
                Map.of("ja_JP", "杉の板"));
        RecipeItem fuzzy = new RecipeItem("craftengine", "garden:chunks", null, "Cedar Board Chunks", null);
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(
                entry("custom", "garden:fuzzy", List.of(), List.of(result(fuzzy))),
                entry("api:first", "garden:first", List.of(), List.of(result(board))),
                entry("api:second", "garden:second", List.of(), List.of(result(sameBoard)))));
        assertEquals(List.of(Key.of("garden:board")), snapshot.search().search("Cedar Board", 1));
        assertEquals(List.of(Key.of("garden:board")), snapshot.search().search("杉木板", 1));
        assertEquals(List.of(Key.of("garden:board")), snapshot.search().search("杉の板", 1));
        assertEquals(List.of(Key.of("garden:board")), snapshot.search().search("Recipe-specific Board", 1));
    }

    @Test
    void enchantmentAndRankSelectTheMatchingLibrarianOffer() throws java.io.IOException {
        var translations = dev.che1s.craftenginerecipe.util.VanillaNameResources.read(
                getClass().getClassLoader(), "26.3").get("zh_CN");
        var builder = new ExternalRecipeSnapshot.Builder();
        var examples = java.util.Map.of("sharpness/4", "锋利 IV", "sharpness/5", "锋利 V", "mending/1", "经验修补");
        for (String book : examples.keySet()) {
            var item = RecipeItem.of("minecraft:enchanted_book/minecraft/" + book);
            builder.add(entry("minecraft_villager", "villager_trades:librarian/" + book, List.of(), List.of(result(item))));
        }
        var index = builder.prepare(id -> java.util.Map.of("zh_CN",
                dev.che1s.craftenginerecipe.api.extension.VanillaTranslations.itemName(translations, id))).compile();
        for (var example : examples.entrySet()) {
            var key = Key.of("minecraft:enchanted_book/minecraft/" + example.getKey());
            assertEquals(List.of(key), index.search().search(example.getValue(), 10));
            assertEquals("villager_trades:librarian/" + example.getKey(),
                    index.results().get(key).getFirst().display().id());
        }
    }

    private static RecipeIngredient ingredient(RecipeIngredient.Role role, RecipeItem... items) {
        return new RecipeIngredient(List.of(items), 1, -1, role);
    }

    private static RecipeResult result(RecipeItem item) { return new RecipeResult(item, 1, -1, null); }

    private static RecipeEntry entry(String source, String id, List<RecipeIngredient> ingredients, List<RecipeResult> results) {
        DisplayRecipe recipe = new DisplayRecipe(id,
                new RecipeWorkstation("garden:pot", RecipeItem.of("minecraft:cauldron"), "烹饪锅"),
                new RecipeLayout(6, null, -1, -1, -1, -1, -1), ingredients, results, List.of(), null, null);
        return new RecipeEntry(source, null, recipe, () -> true);
    }

    private static final class TestStack extends ItemStack {
        private int amount;
        private final byte[] data;
        private TestStack(int amount) { this(amount, "paper"); }
        private TestStack(int amount, String data) { this(amount, data.getBytes(StandardCharsets.UTF_8)); }
        private TestStack(int amount, byte[] data) { this.amount = amount; this.data = data; }
        @Override public boolean hasItemMeta() { return false; }
        @Override public Material getType() { return Material.PAPER; }
        @Override public int getAmount() { return this.amount; }
        @Override public void setAmount(int amount) { this.amount = amount; }
        @Override public byte[] serializeAsBytes() { return this.data.clone(); }
        @Override public TestStack clone() { return new TestStack(this.amount, this.data); }
    }
}
