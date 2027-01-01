package dev.che1s.craftenginerecipe.integration.craftorithm;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmithingRecipe;
import org.bukkit.inventory.SmithingTransformRecipe;
import org.bukkit.inventory.SmithingTrimRecipe;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.inventory.StonecuttingRecipe;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.che1s.craftenginerecipe.api.RecipeIngredient.Role.CONTAINER;
import static dev.che1s.craftenginerecipe.api.RecipeIngredient.Role.INGREDIENT;

final class CraftorithmRecipeMapper {
    private static final int RESULT_SLOT = 24;
    private final CraftorithmItems items;
    private final SourceText text;
    private final Class<?> anvilType;
    private final Class<?> brewingType;
    private final Method trimPattern;
    private final Class<?> predicateChoiceType;
    private final Object recipeManager;
    private final Method recipeConfig;
    private final Object bukkitChoiceParser;
    private final Method parseBukkitChoice;

    CraftorithmRecipeMapper(SourceContext context, CraftorithmItems items) throws ReflectiveOperationException {
        this.items = items;
        this.text = context.text(CraftorithmProvider.ID);
        ClassLoader loader = context.sourcePlugin().getClass().getClassLoader();
        this.anvilType = loader.loadClass("pers.yufiria.craftorithm.recipe.anvil.AnvilRecipe");
        this.brewingType = loader.loadClass("pers.yufiria.craftorithm.recipe.BrewingRecipe");
        this.trimPattern = findTrimPattern();
        this.predicateChoiceType = findPredicateChoice();
        Class<?> manager = loader.loadClass("pers.yufiria.craftorithm.recipe.RecipeManager");
        this.recipeManager = manager.getField("INSTANCE").get(null);
        this.recipeConfig = manager.getMethod("getRecipeConfig", NamespacedKey.class);
        Class<?> parser = loader.loadClass("pers.yufiria.craftorithm.recipe.ingredient.BukkitRecipeChoiceParser");
        this.bukkitChoiceParser = parser.getField("INSTANCE").get(null);
        this.parseBukkitChoice = parser.getMethod("parse", String.class);
    }

    DisplayRecipe map(NamespacedKey key, Recipe recipe) throws ReflectiveOperationException {
        Station station;
        List<RecipeIngredient> inputs = new ArrayList<>();
        List<String> description = new ArrayList<>();
        RecipeResult result = null;
        if (recipe instanceof ShapedRecipe shaped) {
            station = Station.CRAFTING;
            String[] shape = shaped.getShape();
            var choices = shaped.getChoiceMap();
            int offsetY = (3 - shape.length) / 2;
            for (int row = 0; row < shape.length; row++) {
                String line = shape[row];
                int offsetX = (3 - line.length()) / 2;
                for (int column = 0; column < line.length(); column++) {
                    char symbol = line.charAt(column);
                    if (symbol == ' ') continue;
                    int slot = craftingSlot(row + offsetY, column + offsetX);
                    inputs.add(items.ingredient(choices.get(symbol), slot, INGREDIENT));
                }
            }
        } else if (recipe instanceof ShapelessRecipe shapeless) {
            station = Station.CRAFTING;
            var choices = shapeless.getChoiceList();
            for (int i = 0; i < choices.size(); i++) {
                inputs.add(items.ingredient(choices.get(i), craftingSlot(i / 3, i % 3), INGREDIENT));
            }
            description.add(text.deferred("lore.shapeless", "Ingredient order does not matter."));
        } else if (recipe instanceof CookingRecipe<?> cooking) {
            station = switch (cooking) {
                case FurnaceRecipe ignored -> Station.SMELTING;
                case BlastingRecipe ignored -> Station.BLASTING;
                case SmokingRecipe ignored -> Station.SMOKING;
                case CampfireRecipe ignored -> Station.CAMPFIRE_COOKING;
                default -> null;
            };
            if (station == null) return null;
            inputs.add(items.ingredient(cooking.getInputChoice(), 19, INGREDIENT));
            description.add(text.deferred("lore.cooking_time", "Cooking time: {ticks} ticks",
                    "ticks", cooking.getCookingTime()));
            description.add(text.deferred("lore.experience", "Experience: {experience}",
                    "experience", cooking.getExperience()));
        } else if (recipe instanceof StonecuttingRecipe stonecutting) {
            station = Station.STONECUTTING;
            inputs.add(items.ingredient(stonecuttingInput(key, stonecutting), 19, INGREDIENT));
        } else if (recipe instanceof SmithingTransformRecipe transform) {
            station = Station.SMITHING;
            smithingInputs(inputs, transform, transform.getTemplate());
        } else if (recipe instanceof SmithingTrimRecipe trim) {
            station = Station.SMITHING;
            smithingInputs(inputs, trim, trim.getTemplate());
            description.add(text.deferred("lore.trim", "The result is the supplied armor with the selected trim material."));
            if (trimPattern != null && trimPattern.invoke(trim) instanceof Keyed pattern) {
                description.add(text.deferred("lore.trim_pattern", "Trim pattern: {pattern}",
                        "pattern", pattern.getKey()));
            }
            // CER's file format requires a result. Give the dynamic display its own identity so
            // the browser never advertises a recipe for an untrimmed chestplate or the base item.
            RecipeItem display = RecipeItem.stack("craftorithm", "display:trim/" + key.getNamespace() + "/" + key.getKey(),
                    new ItemStack(Material.IRON_CHESTPLATE))
                    .withName(text.deferred("item.trim_result", "Trimmed armor"))
                    .withLore(description);
            result = new RecipeResult(display, 1, RESULT_SLOT, null, null, QueryPolicy.NONE);
        } else if (brewingType.isInstance(recipe)) {
            station = Station.BREWING;
            inputs.add(items.ingredient(choice(brewingType, recipe, "input"), 19, CONTAINER));
            inputs.add(items.ingredient(choice(brewingType, recipe, "ingredient"), 20, INGREDIENT));
        } else if (anvilType.isInstance(recipe)) {
            station = Station.ANVIL;
            inputs.add(items.ingredient(choice(anvilType, recipe, "base"), 20, INGREDIENT));
            inputs.add(items.ingredient(choice(anvilType, recipe, "addition"), 22, INGREDIENT));
            description.add(text.deferred("lore.anvil_cost", "Level cost: {levels}",
                    "levels", anvilType.getMethod("costLevel").invoke(recipe)));
        } else {
            return null;
        }
        if (result == null) result = items.result(recipe.getResult(), RESULT_SLOT);
        String stationId = station.name().toLowerCase(Locale.ROOT);
        String name = text.deferred("station." + stationId, station.title);
        var workstation = new RecipeWorkstation("minecraft:" + stationId,
                RecipeItem.of("minecraft:" + station.icon), name);
        var layout = RecipeLayout.page(name, station == Station.CAMPFIRE_COOKING ? "campfire" : stationId);
        return new DisplayRecipe(key.toString(), workstation, layout, inputs, List.of(result), description, null, null);
    }

    private static int craftingSlot(int row, int column) {
        // VanillaStationPage reads layout coordinates from the 3x3 grid starting at slot 10.
        return 10 + row * 9 + column;
    }

    private void smithingInputs(List<RecipeIngredient> inputs, SmithingRecipe smithing, RecipeChoice template) {
        if (template != null) inputs.add(items.ingredient(template, 19, INGREDIENT));
        inputs.add(items.ingredient(smithing.getBase(), 20, INGREDIENT));
        if (smithing.getAddition() != null) inputs.add(items.ingredient(smithing.getAddition(), 21, INGREDIENT));
    }

    private static RecipeChoice choice(Class<?> type, Recipe recipe, String method) throws ReflectiveOperationException {
        return (RecipeChoice) type.getMethod(method).invoke(recipe);
    }

    private RecipeChoice stonecuttingInput(NamespacedKey key, StonecuttingRecipe recipe) throws ReflectiveOperationException {
        RecipeChoice input = recipe.getInputChoice();
        if (predicateChoiceType == null || !predicateChoiceType.isInstance(input)) return input;
        // On newer Paper, Craftorithm wraps this choice in an opaque predicate with a single
        // display stack. Recover the underlying MaterialChoice/ExactChoice from the loaded config.
        var config = (ConfigurationSection) recipeConfig.invoke(recipeManager, key);
        String ingredient = config == null ? null : config.getString("ingredient");
        if (ingredient == null) throw new IllegalArgumentException("Missing registered stonecutting ingredient");
        return (RecipeChoice) parseBukkitChoice.invoke(bukkitChoiceParser, ingredient);
    }

    private static Class<?> findPredicateChoice() {
        try {
            return RecipeChoice.class.getClassLoader().loadClass("org.bukkit.inventory.RecipeChoice$PredicateChoice");
        } catch (ClassNotFoundException olderBukkit) {
            return null;
        }
    }

    private static Method findTrimPattern() {
        try {
            return SmithingTrimRecipe.class.getMethod("getTrimPattern");
        } catch (NoSuchMethodException olderBukkit) {
            return null;
        }
    }

    private enum Station {
        CRAFTING("crafting_table", "Crafting Table"),
        SMELTING("furnace", "Furnace"),
        BLASTING("blast_furnace", "Blast Furnace"),
        SMOKING("smoker", "Smoker"),
        CAMPFIRE_COOKING("campfire", "Campfire"),
        STONECUTTING("stonecutter", "Stonecutter"),
        SMITHING("smithing_table", "Smithing Table"),
        BREWING("brewing_stand", "Brewing Stand"),
        ANVIL("anvil", "Anvil");

        final String icon;
        final String title;

        Station(String icon, String title) {
            this.icon = icon;
            this.title = title;
        }
    }
}
