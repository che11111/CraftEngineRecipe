package dev.che1s.craftenginerecipe.integration.trades;

import com.google.gson.JsonParser;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TradePageTest {
    @Test
    void renamedProviderKeepsItsExistingRecipeStorage() {
        var provider = new VillagerTradeProvider();
        assertEquals("minecraft_villager", provider.id());
        assertEquals("villager_trades", provider.outputDirectory());
    }

    @Test
    void enchantedBookUsesTwoPaymentSlotsAndNonIngredientJobSite() {
        var pages = new TradePage(SourceText.fallbacks());
        var books = new BookOffers(option -> {
            assertEquals("#minecraft:tradeable", option);
            return java.util.List.of(new BookOffers.Levels(org.bukkit.NamespacedKey.minecraft("sharpness"), 1, 5));
        });
        new RegistryTrades(pages, books).readTrade(new TradePage.Pool("librarian", 1), "book",
                JsonParser.parseString("""
                    {"wants":{"id":"minecraft:emerald","count":0},
                     "additional_wants":{"id":"minecraft:book"}, "gives":{"id":"minecraft:enchanted_book"},
                     "given_item_modifier":[{"type":"minecraft:enchant_randomly",
                        "only_compatible":false,"options":"#minecraft:tradeable","include_additional_cost_component":true}]}
                    """).getAsJsonObject());
        var recipe = pages.recipes.getFirst();
        assertEquals("原版·村民交易", recipe.layout().localizedTitle("zh_CN"));
        assertEquals(36, recipe.ingredients().get(0).slot());
        assertEquals(37, recipe.ingredients().get(1).slot());
        var job = recipe.ingredients().get(2);
        assertEquals(RecipeIngredient.Role.INFO, job.role());
        assertEquals(40, job.slot());
        assertEquals("minecraft:lectern", job.choices().getFirst().id());
        assertEquals(42, recipe.results().getFirst().slot());
        assertTrue(recipe.description().stream().anyMatch(line -> line.contains("quantity varies")));
        assertEquals(5, pages.recipes.size());
        assertEquals("minecraft:enchanted_book/minecraft/sharpness/4",
                pages.recipes.get(3).results().getFirst().item().id());
        assertEquals("minecraft:enchanted_book/minecraft/sharpness/5",
                pages.recipes.get(4).results().getFirst().item().id());
    }

    @Test
    void preservesDatapackCountsAndVillagerVariant() {
        var pages = new TradePage(SourceText.fallbacks());
        new RegistryTrades(pages).readTrade(new TradePage.Pool("farmer", 1), "wheat",
                JsonParser.parseString("""
                    {"wants":{"id":"minecraft:wheat","count":7}, "gives":{"id":"minecraft:emerald","count":2},
                     "merchant_predicate":{"predicate":{"predicates":{"minecraft:villager/variant":"minecraft:plains"}}}}
                    """).getAsJsonObject());
        var recipe = pages.recipes.getFirst();
        assertEquals(7, recipe.ingredients().getFirst().amount());
        assertEquals(2, recipe.results().getFirst().amount());
        assertEquals(java.util.List.of(
                "<lang:entity.minecraft.villager.farmer> · <lang:merchant.level.1>",
                "Base offer; demand and discounts may change the price.",
                "Villager variant: minecraft:plains"), recipe.description());
    }
}
