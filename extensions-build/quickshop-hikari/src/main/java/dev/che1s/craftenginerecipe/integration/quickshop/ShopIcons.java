package dev.che1s.craftenginerecipe.integration.quickshop;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import net.momirealms.craftengine.bukkit.api.CraftEngineItems;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

record ShopIcons(RecipeItem currency, RecipeItem location) {
    static ShopIcons load(SourceContext context) {
        return new ShopIcons(read(context, "currency", "minecraft:sunflower"),
                read(context, "location", "minecraft:map"));
    }

    private static RecipeItem read(SourceContext context, String role, String defaultId) {
        String setting = "icons." + role;
        String value = context.sourceOption(QuickShopProvider.ID, setting, defaultId).strip();
        NamespacedKey key = NamespacedKey.fromString(value);
        ItemStack stack = null;
        if (key != null) {
            if (key.getNamespace().equals("minecraft")) {
                Material material = Material.matchMaterial(key.toString());
                if (material != null && material.isItem() && !material.isAir()) stack = new ItemStack(material);
            } else {
                var definition = CraftEngineItems.byId(key.toString());
                if (definition != null) stack = definition.buildBukkitItem();
            }
        }
        if (stack == null || stack.getType().isAir()) {
            throw new IllegalArgumentException("Invalid shop icon at " + setting + ": " + value);
        }
        // The price and coordinates are display items, even when the same material is sold.
        return RecipeItem.stack(QuickShopProvider.ID, QuickShopProvider.ID + ":" + role, stack);
    }
}
