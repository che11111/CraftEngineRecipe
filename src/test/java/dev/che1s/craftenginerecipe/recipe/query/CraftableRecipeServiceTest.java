package dev.che1s.craftenginerecipe.recipe.query;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CraftableRecipeServiceTest {
    private static final RecipeItem PLANKS = RecipeItem.of("minecraft:oak_planks");
    private static final RecipeItem BIRCH = RecipeItem.of("minecraft:birch_planks");
    private static final RecipeItem STICK = RecipeItem.of("minecraft:stick");

    @Test
    void findsOutputsWhoseConsumedIngredientsFitTheInventory() {
        DisplayRecipe recipe = recipe("test:sticks", List.of(
                ingredient(10, 2, PLANKS)), List.of(result(STICK)));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(
                new RecipeEntry("custom", null, recipe, () -> true)));

        assertEquals(List.of(Key.of("minecraft:stick")),
                CraftableRecipeService.find(snapshot,
                        Map.of(Key.of("minecraft:oak_planks"), 2), entry -> true));
        assertEquals(List.of(), CraftableRecipeService.find(snapshot,
                Map.of(Key.of("minecraft:oak_planks"), 1), entry -> true));
    }

    @Test
    void backtrackingChoosesAnAlternativeThatLeavesRequiredItemsForLaterSlots() {
        DisplayRecipe recipe = recipe("test:backtracking", List.of(
                ingredient(10, 1, PLANKS, BIRCH),
                ingredient(11, 1, BIRCH)), List.of(result(STICK)));
        ExternalRecipeSnapshot snapshot = ExternalRecipeSnapshot.compile(List.of(
                new RecipeEntry("custom", null, recipe, () -> true)));

        assertTrue(CraftableRecipeService.find(snapshot, Map.of(
                        Key.of("minecraft:oak_planks"), 1,
                        Key.of("minecraft:birch_planks"), 1), entry -> true)
                .contains(Key.of("minecraft:stick")));
    }

    @Test
    void rejectsLargeOverlappingDemandsWithoutEnumeratingInventoryPermutations() {
        List<RecipeItem> choices = new ArrayList<>();
        Map<Key, Integer> counts = new HashMap<>();
        for (int index = 0; index < 19; index++) {
            RecipeItem choice = RecipeItem.of("test:material_" + index);
            choices.add(choice);
            counts.put(ExternalRecipeSnapshot.key(choice), 1);
        }
        // 无关库存使仅按总量判断的快捷检查无法提前拒绝；共享候选材料的数量仍然不足。
        counts.put(Key.of("test:spare"), 64);
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (int index = 0; index < 20; index++) {
            ingredients.add(new RecipeIngredient(choices, 1, -1, RecipeIngredient.Role.INGREDIENT));
        }
        ingredients.add(ingredient(-1, 1, RecipeItem.of("test:spare")));
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertFalse(craftable(ingredients, counts)));
    }

    @Test
    void doesNotSplitOneAmountAcrossDifferentAlternatives() {
        var ingredients = List.of(ingredient(-1, 2, PLANKS, BIRCH));
        assertFalse(craftable(ingredients, Map.of(
                Key.of("minecraft:oak_planks"), 1, Key.of("minecraft:birch_planks"), 1)));
        assertTrue(craftable(ingredients, Map.of(
                Key.of("minecraft:oak_planks"), 2, Key.of("minecraft:birch_planks"), 1)));
        assertFalse(craftable(java.util.Collections.nCopies(3, ingredient(-1, 2, PLANKS, BIRCH)),
                Map.of(Key.of("minecraft:oak_planks"), 3, Key.of("minecraft:birch_planks"), 3)));
    }

    @Test
    void matchesExhaustiveAllocationForSmallMixedAmountRecipesAndPreservesInventory() {
        Random random = new Random(20261124L);
        RecipeItem[] items = {PLANKS, BIRCH, STICK};
        for (int sample = 0; sample < 1000; sample++) {
            Map<Key, Integer> counts = new HashMap<>();
            for (RecipeItem item : items) counts.put(ExternalRecipeSnapshot.key(item), random.nextInt(7));
            List<RecipeIngredient> ingredients = new ArrayList<>();
            for (int index = 0, size = 1 + random.nextInt(6); index < size; index++) {
                List<RecipeItem> choices = new ArrayList<>();
                for (RecipeItem item : items) if (random.nextBoolean()) choices.add(item);
                ingredients.add(new RecipeIngredient(choices, 1 + random.nextInt(3), -1,
                        random.nextInt(8) == 0 ? RecipeIngredient.Role.INFO : RecipeIngredient.Role.INGREDIENT));
            }
            Map<Key, Integer> before = Map.copyOf(counts);
            List<RecipeIngredient> required = ingredients.stream()
                    .filter(ingredient -> ingredient.role() != RecipeIngredient.Role.INFO).toList();
            boolean expected = !required.isEmpty() && exhaustive(required, 0, counts);
            assertEquals(expected, craftable(ingredients, counts), "sample " + sample + ": " + ingredients + " " + counts);
            assertEquals(before, counts);
        }
    }

    @Test
    void cancellationStopsASingleRecipeAndIsDistinctFromAnUncraftableResult() {
        var ingredients = java.util.Collections.nCopies(20, ingredient(-1, 1, PLANKS, BIRCH));
        var entry = new RecipeEntry("custom", null, recipe("test:cancel", ingredients, List.of(result(STICK))), () -> true);
        AtomicInteger checks = new AtomicInteger();
        assertThrows(CancellationException.class, () -> CraftableRecipeService.find(List.of(entry),
                Map.of(Key.of("minecraft:oak_planks"), 20, Key.of("minecraft:birch_planks"), 20),
                () -> checks.incrementAndGet() > 3));
    }

    private static boolean exhaustive(List<RecipeIngredient> ingredients, int index, Map<Key, Integer> available) {
        if (index == ingredients.size()) return true;
        RecipeIngredient ingredient = ingredients.get(index);
        for (RecipeItem choice : ingredient.choices()) {
            Key key = ExternalRecipeSnapshot.key(choice);
            int count = available.getOrDefault(key, 0);
            if (count < ingredient.amount()) continue;
            Map<Key, Integer> remaining = new HashMap<>(available);
            remaining.put(key, count - ingredient.amount());
            if (exhaustive(ingredients, index + 1, remaining)) return true;
        }
        return false;
    }

    private static boolean craftable(List<RecipeIngredient> ingredients, Map<Key, Integer> available) {
        var entry = new RecipeEntry("custom", null, recipe("test:allocation", ingredients, List.of(result(STICK))), () -> true);
        return !CraftableRecipeService.find(List.of(entry), available).isEmpty();
    }

    private static DisplayRecipe recipe(String id, List<RecipeIngredient> ingredients, List<RecipeResult> results) {
        return new DisplayRecipe(id, new RecipeWorkstation("minecraft:crafting", PLANKS, "Workbench"),
                RecipeLayout.defaults(), ingredients, results, List.of(), null, player -> true);
    }

    private static RecipeIngredient ingredient(int slot, int amount, RecipeItem... choices) {
        return new RecipeIngredient(List.of(choices), amount, slot, RecipeIngredient.Role.INGREDIENT);
    }

    private static RecipeResult result(RecipeItem item) {
        return new RecipeResult(item, 1, 24, null);
    }

}
