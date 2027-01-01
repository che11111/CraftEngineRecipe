package dev.che1s.craftenginerecipe.integration.trades;

import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.api.extension.SourceText;

import java.util.*;

final class TradePage {
    private static final LocalizedText TITLE =
            LocalizedText.of(
                    Map.of(
                            "en_US",
                            "Vanilla · Villager Trades",
                            "zh_CN",
                            "原版·村民交易",
                            "zh_TW",
                            "原版·村民交易"));
    static final RecipeWorkstation STATION =
            new RecipeWorkstation(
                            "villager_trades:trading",
                            RecipeItem.of("minecraft:emerald"),
                            "Vanilla · Villager Trades",
                            TITLE)
                    .withQuery(QueryPolicy.NONE);
    // Fifth row of the artwork. Three payment slots, job site, three delivery slots.
    private static final RecipeLayout LAYOUT =
            new RecipeLayout(
                    6,
                    "原版·村民交易",
                    -1,
                    -1,
                    -1,
                    -1,
                    -1,
                    List.of(
                            "         ",
                            "         ",
                            "         ",
                            "         ",
                            "◀◀◀   ▶▶▶",
                            "         "),
                    false,
                    null,
                    TITLE);
    static final Map<String, String> JOBS =
            Map.ofEntries(
                    Map.entry("armorer", "blast_furnace"),
                    Map.entry("butcher", "smoker"),
                    Map.entry("cartographer", "cartography_table"),
                    Map.entry("cleric", "brewing_stand"),
                    Map.entry("farmer", "composter"),
                    Map.entry("fisherman", "barrel"),
                    Map.entry("fletcher", "fletching_table"),
                    Map.entry("leatherworker", "cauldron"),
                    Map.entry("librarian", "lectern"),
                    Map.entry("mason", "stonecutter"),
                    Map.entry("shepherd", "loom"),
                    Map.entry("toolsmith", "smithing_table"),
                    Map.entry("weaponsmith", "grindstone"));

    record Stack(String item, int amount) {}

    record Pool(String job, int level) {}

    final List<DisplayRecipe> recipes = new ArrayList<>();
    private final SourceText text;

    TradePage(SourceText text) {
        this.text = text;
    }

    String label(String key, String fallback, Object... args) {
        return text.deferred(key, fallback, args);
    }

    void addBooks(Pool pool, String key, List<Stack> inputs, List<VanillaEnchantedBook> books,
                  int amount, List<String> details) {
        for (var book : books) {
            String suffix = book.enchantment().getNamespace() + "/" + book.enchantment().getKey() + "/" + book.level();
            add(pool, key + "/book/" + suffix, inputs, new Stack(book.id(), amount), details);
        }
    }

    void add(Pool pool, String key, List<Stack> payments, Stack output, List<String> details) {
        var inputs = new ArrayList<RecipeIngredient>();
        for (Stack price : payments) {
            inputs.add(
                    new RecipeIngredient(
                            List.of(RecipeItem.of(price.item())),
                            Math.max(1, price.amount()),
                            36 + inputs.size(),
                            RecipeIngredient.Role.INGREDIENT));
        }
        String profession = "<lang:entity.minecraft.villager." + pool.job() + ">";
        String level = "<lang:merchant.level." + pool.level() + ">";
        var job = RecipeItem.of("minecraft:" + JOBS.get(pool.job())).withName(profession);
        inputs.add(
                new RecipeIngredient(
                        List.of(job), 1, 40, RecipeIngredient.Role.INFO, QueryPolicy.NONE));
        List<String> lore = new ArrayList<>();
        lore.add(profession + " · " + level);
        lore.add(label("price", "Base offer; demand and discounts may change the price."));
        lore.addAll(details);
        var result =
                new RecipeResult(
                        RecipeItem.of(output.item()), Math.max(1, output.amount()), 42, null);
        recipes.add(
                new DisplayRecipe(
                        "villager_trades:" + pool.job() + "/" + pool.level() + "/" + key,
                        STATION,
                        LAYOUT,
                        inputs,
                        List.of(result),
                        lore,
                        null,
                        null));
    }
}
