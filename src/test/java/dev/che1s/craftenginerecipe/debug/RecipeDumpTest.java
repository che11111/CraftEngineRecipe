package dev.che1s.craftenginerecipe.debug;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.recipe.RecipeEntry;
import net.momirealms.craftengine.core.item.BuildableItem;
import net.momirealms.craftengine.core.item.Item;
import net.momirealms.craftengine.core.item.ItemBuildContext;
import net.momirealms.craftengine.core.item.recipe.FixedResultRecipe;
import net.momirealms.craftengine.core.item.recipe.FunctionalRecipe;
import net.momirealms.craftengine.core.item.recipe.Ingredient;
import net.momirealms.craftengine.core.item.recipe.RecipeType;
import net.momirealms.craftengine.core.item.recipe.input.RecipeInput;
import net.momirealms.craftengine.core.item.recipe.result.CustomRecipeResult;
import net.momirealms.craftengine.core.item.recipe.result.PostProcessor;
import net.momirealms.craftengine.core.plugin.context.Context;
import net.momirealms.craftengine.core.plugin.context.function.Function;
import net.momirealms.craftengine.core.util.Key;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RecipeDumpTest {
    @TempDir Path directory;

    @Test void externalSnapshotRetainsChoicesRolesCountsAndPermissionsWithoutInvokingPredicates() {
        var recipe = new DisplayRecipe("test:soup", new RecipeWorkstation("test:pot", RecipeItem.of("minecraft:cauldron"), "锅"),
                RecipeLayout.defaults(), List.of(new RecipeIngredient(List.of(RecipeItem.of("test:onion"), RecipeItem.of("minecraft:carrot")),
                2, 20, RecipeIngredient.Role.INGREDIENT), new RecipeIngredient(List.of(RecipeItem.of("test:knife")), 1, 21, RecipeIngredient.Role.TOOL)),
                List.of(new RecipeResult(RecipeItem.of("test:soup"), 3, 24, "Extra output")), List.of("hot"), "recipes.soup",
                player -> { throw new AssertionError("Export must not evaluate player visibility"); });
        JsonObject result = RecipeDump.external(new RecipeEntry("custom", null, recipe,
                () -> { throw new AssertionError("Export must not evaluate runtime predicates"); }));
        assertEquals("custom", result.get("source").getAsString());
        assertEquals("recipes.soup", result.get("permission").getAsString());
        assertEquals("锅", result.getAsJsonObject("workstation").get("name").getAsString());
        var ingredients = result.getAsJsonArray("ingredients");
        assertEquals(2, ingredients.size());
        assertEquals(2, ingredients.get(0).getAsJsonObject().getAsJsonArray("choices").size());
        assertEquals(2, ingredients.get(0).getAsJsonObject().get("amount").getAsInt());
        assertEquals("TOOL", ingredients.get(1).getAsJsonObject().get("role").getAsString());
        assertEquals(3, result.getAsJsonArray("results").get(0).getAsJsonObject().get("amount").getAsInt());
    }

    @Test void craftEngineSnapshotIncludesIngredientRulesAndResultWithoutBuildingOrCraftingItems() {
        var ingredient = ingredient(4, true);
        var result = RecipeDump.nativeRecipe(new NativeRecipe(ingredient));
        assertEquals("test:recipe", result.get("id").getAsString());
        assertEquals("CRAFTING", result.get("type").getAsString());
        assertEquals("test:output", result.getAsJsonObject("result").get("item").getAsString());
        assertEquals(7, result.getAsJsonObject("result").get("amount").getAsInt());
        var input = result.getAsJsonArray("ingredients").get(0).getAsJsonObject();
        assertEquals(4, input.get("amount").getAsInt());
        assertEquals("#test:tag", input.getAsJsonArray("elements").get(1).getAsString());
    }

    @Test void jsonFilesAreCompleteUtf8UniqueAndLeaveNoTemporaryFiles() throws Exception {
        JsonObject document = new JsonObject();
        document.addProperty("text", "配方 <test> \"quoted\"\n");
        Path first = DebugService.write(this.directory.resolve("debug"), document);
        Path second = DebugService.write(this.directory.resolve("debug"), document);
        assertNotEquals(first, second);
        assertEquals(document, JsonParser.parseString(Files.readString(first)));
        assertEquals(document, JsonParser.parseString(Files.readString(second)));
        try (var paths = Files.list(first.getParent())) {
            assertEquals(2, paths.count());
        }
        assertTrue(first.getFileName().toString().matches("recipes-\\d{8}-\\d{6}-\\d{3}-[a-f0-9]{8}\\.json"));
    }

    @Test void craftEngineRecipesWithAbsentOptionalFunctionsAndPostProcessorsStillExport() {
        var ingredient = ingredient(1, false);
        var result = RecipeDump.nativeRecipe(new NativeRecipe(ingredient, null));
        assertEquals("test:output", result.getAsJsonObject("result").get("item").getAsString());
        assertEquals(7, result.getAsJsonObject("result").get("amount").getAsInt());
        assertTrue(result.getAsJsonObject("result").getAsJsonArray("postProcessorClasses").isEmpty());
        assertTrue(result.getAsJsonArray("functionClasses").isEmpty());
    }

    @Test void legacyTrimRecipesWithoutAnExplicitPatternRetainTheirOtherFields() {
        var ingredient = ingredient(1, false);
        JsonObject result = new JsonObject();
        RecipeDump.smithingTrimFields(result, ingredient, ingredient, ingredient, null);

        assertTrue(result.get("pattern").isJsonNull());
        assertEquals(ingredient.count(), result.getAsJsonObject("template").get("amount").getAsInt());
        assertEquals(ingredient.count(), result.getAsJsonObject("base").get("amount").getAsInt());
        assertEquals(ingredient.count(), result.getAsJsonObject("addition").get("amount").getAsInt());
    }

    private static Ingredient ingredient(int count, boolean includeTag) {
        try {
            ClassLoader loader = Ingredient.class.getClassLoader();
            Class<?> selectorType = selectorType(loader);
            List<Object> elements = new ArrayList<>();
            elements.add(selectorType.getMethod("item", Key.class).invoke(null, Key.of("test:input")));
            if (includeTag) {
                elements.add(selectorType.getMethod("tag", Key.class).invoke(null, Key.of("test:tag")));
            }
            Class<?> predicateType = Class.forName(
                    "net.momirealms.craftengine.core.item.recipe.predicate.DataComponentPredicate", false, loader);
            return (Ingredient) Ingredient.class.getMethod(
                    "of", List.class, Set.class, Set.class, boolean.class, int.class, predicateType)
                    .invoke(null, elements, Set.of(), Set.of(), true, count, null);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot create a version-neutral CraftEngine ingredient", error);
        }
    }

    private static Class<?> selectorType(ClassLoader loader) throws ClassNotFoundException {
        try {
            return Class.forName("net.momirealms.craftengine.core.item.ItemSelector", false, loader);
        } catch (ClassNotFoundException legacy) {
            return Class.forName(
                    "net.momirealms.craftengine.core.item.recipe.IngredientElement", false, loader);
        }
    }

    private record NativeRecipe(Ingredient ingredient, PostProcessor[] postProcessors) implements FixedResultRecipe, FunctionalRecipe {
        NativeRecipe(Ingredient ingredient) { this(ingredient, new PostProcessor[0]); }
        @Override public RecipeType type() { return RecipeType.CRAFTING; }
        @Override public Key id() { return Key.of("test:recipe"); }
        @Override public Key serializerType() { return Key.of("test:serializer"); }
        @Override public List<Ingredient> ingredientsInUse() { return List.of(this.ingredient); }
        @Override public CustomRecipeResult result() {
            return new CustomRecipeResult(new BuildableItem() {
                @Override public Key id() { return Key.of("test:output"); }
                @Override public Item buildItem(ItemBuildContext context, int count) { throw new AssertionError("Never build items"); }
            }, 7, this.postProcessors);
        }
        @Override public Function<Context>[] functions() { return null; }
        @Override public boolean matches(RecipeInput input) { throw new AssertionError("Never match recipes"); }
        @Override public void takeInput(RecipeInput input, int amount) { throw new AssertionError("Never consume items"); }
        @Override public Item assemble(RecipeInput input, ItemBuildContext context) { throw new AssertionError("Never assemble items"); }
    }
}
