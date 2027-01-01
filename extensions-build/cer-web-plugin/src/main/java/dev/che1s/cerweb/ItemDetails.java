package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.api.RecipeItem;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;

import java.util.Map;
import java.util.TreeMap;
import java.util.Base64;

/** 网页物品详情只采集公开配方中的当前变体，并保留解码后的物品序列化数据。 */
record ItemDetails(String provider, String material, String model, Integer customModelData,
                   Integer damage, Integer maxDamage, Map<String, Integer> enchantments,
                   Map<String, Integer> storedEnchantments, String potion) {

    static ItemDetails from(RecipeItem definition, ItemStack displayed, ItemMeta meta, String model) {
        Integer damage = null, maxDamage = null;
        if (meta instanceof Damageable wear) {
            int maximum = wear.hasMaxDamage() ? wear.getMaxDamage() : displayed.getType().getMaxDurability();
            if (maximum > 0) {
                maxDamage = maximum;
                damage = wear.getDamage();
            }
        }
        String potion = meta instanceof PotionMeta bottle && bottle.hasBasePotionType()
                ? bottle.getBasePotionType().getKey().toString() : null;
        return new ItemDetails(definition.provider(), displayed.getType().getKey().toString(), model,
                meta != null && meta.hasCustomModelData() ? meta.getCustomModelData() : null,
                damage, maxDamage, meta == null ? null : enchantments(meta.getEnchants()),
                meta instanceof EnchantmentStorageMeta book ? enchantments(book.getStoredEnchants()) : null,
                potion);
    }

    static Map<String, Object> decodedData(RecipeItem definition, ItemStack displayed, String storedData) {
        try {
            byte[] bytes;
            if (storedData != null && !storedData.isBlank()) {
                bytes = Base64.getDecoder().decode(storedData);
            } else {
                ItemStack stack = definition.icon();
                if (stack == null && displayed != null) stack = displayed.clone();
                if (stack == null) return null;
                stack.setAmount(1);
                bytes = stack.serializeAsBytes();
            }
            return ItemStack.deserializeBytes(bytes).serialize();
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static Map<String, Integer> enchantments(Map<org.bukkit.enchantments.Enchantment, Integer> values) {
        if (values.isEmpty()) return null;
        var result = new TreeMap<String, Integer>();
        values.forEach((type, level) -> result.put(type.getKey().toString(), level));
        return result;
    }

}
