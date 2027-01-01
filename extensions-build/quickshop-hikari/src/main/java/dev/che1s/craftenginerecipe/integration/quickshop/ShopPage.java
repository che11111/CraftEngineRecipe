package dev.che1s.craftenginerecipe.integration.quickshop;

import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.inventory.ItemStack;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

final class ShopPage {
    private static final String PREFIX = QuickShopProvider.ID + ":";
    private static final int PRICE = 38, LOCATION = 40, GOODS = 42;

    private ShopPage() {}

    static RecipeItem goods(ItemStack stack) {
        var custom = CraftEngineItems.getCustomItemId(stack);
        if (custom != null) return RecipeItem.stack("craftengine", custom.toString(), stack);
        var id = stack.getType().getKey().toString();
        if (!stack.hasItemMeta()) return RecipeItem.of(id);
        // CER persists full item data for external identities. Distinguish enchanted,
        // named and component-bearing stacks even when their base material matches.
        ItemStack one = stack.asOne();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(one.serializeAsBytes());
            String variant = PREFIX + stack.getType().getKey().getKey() + "/" + HexFormat.of().formatHex(digest);
            return RecipeItem.stack(QuickShopProvider.ID, variant, one);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static DisplayRecipe create(long shopId, RecipeWorkstation station, boolean official, boolean buying, RecipeItem goods, int amount,
                                String formattedPrice, String coordinates, SourceText text, ShopIcons icons) {
        String en = (official ? "Official" : "Player") + (buying ? " Shops · Buying" : " Shops · Selling");
        String zh = (official ? "官方商店" : "玩家商店") + (buying ? "·收购" : "·出售");
        var title = official && !buying ? station.localizedText() : LocalizedText.of(Map.of("en_US", en, "zh_CN", zh));
        var layout = new RecipeLayout(6, title.resolve("en_US"), -1, -1, -1, -1, -1,
                List.of("         ", "         ", "         ", "         ",
                        buying ? "  ▶   ◀  " : "  ◀   ▶  ", "         "), false, null, title);
        String priceLabel = text.deferred("price", "{amount} per trade · {price}", "amount", amount,
                "price", MiniMessage.miniMessage().escapeTags(formattedPrice));
        var money = icons.currency().withName(priceLabel);
        var map = icons.location().withName(text.deferred("location", "Shop location"))
                .withLore(List.of(MiniMessage.miniMessage().escapeTags(coordinates)));
        var location = new RecipeIngredient(List.of(map), 1, LOCATION, RecipeIngredient.Role.INFO);
        var input = buying ? new RecipeIngredient(List.of(goods), amount, GOODS, RecipeIngredient.Role.INGREDIENT)
                : new RecipeIngredient(List.of(money), 1, PRICE, RecipeIngredient.Role.INFO);
        var result = buying ? new RecipeResult(money, 1, PRICE, null, null, QueryPolicy.NONE)
                : new RecipeResult(goods, amount, GOODS, null);
        return new DisplayRecipe(PREFIX + "shop/" + shopId, station, layout, List.of(input, location),
                List.of(result), List.of(priceLabel, coordinates), null, null);
    }
}
