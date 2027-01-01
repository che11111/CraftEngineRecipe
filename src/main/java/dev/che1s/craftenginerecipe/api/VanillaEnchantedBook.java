package dev.che1s.craftenginerecipe.api;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.Map;
import java.util.Objects;

/** Stable identity of a book containing exactly one stored enchantment. */
public record VanillaEnchantedBook(NamespacedKey enchantment, int level) {
    public static final String MATERIAL = "minecraft:enchanted_book";
    private static final String PREFIX = MATERIAL + "/";

    public VanillaEnchantedBook {
        Objects.requireNonNull(enchantment);
        if (level < 1 || level > 255) throw new IllegalArgumentException("Invalid stored enchantment level");
    }

    public String id() {
        return PREFIX + enchantment.getNamespace() + "/" + enchantment.getKey() + "/" + level;
    }

    public static VanillaEnchantedBook parse(String id) {
        if (id == null || !id.startsWith(PREFIX)) return null;
        int namespaceEnd = id.indexOf('/', PREFIX.length());
        int pathEnd = id.lastIndexOf('/');
        if (namespaceEnd <= PREFIX.length() || pathEnd <= namespaceEnd + 1) return null;
        NamespacedKey key = NamespacedKey.fromString(id.substring(PREFIX.length(), namespaceEnd)
                + ":" + id.substring(namespaceEnd + 1, pathEnd));
        if (key == null) return null;
        try {
            var book = new VanillaEnchantedBook(key, Integer.parseInt(id.substring(pathEnd + 1)));
            return id.equals(book.id()) ? book : null;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    public static String itemId(ItemStack stack) {
        if (stack == null || stack.getType() != Material.ENCHANTED_BOOK
                || !(stack.getItemMeta() instanceof EnchantmentStorageMeta meta)) return null;
        var stored = meta.getStoredEnchants();
        if (stored.size() != 1) return null;
        var entry = stored.entrySet().iterator().next();
        int level = entry.getValue();
        return level < 1 || level > 255 ? null : new VanillaEnchantedBook(entry.getKey().getKey(), level).id();
    }

    public ItemStack stack() {
        var stored = Registry.ENCHANTMENT.get(enchantment);
        if (stored == null) return null;
        ItemStack stack = new ItemStack(Material.ENCHANTED_BOOK);
        var meta = (EnchantmentStorageMeta) stack.getItemMeta();
        meta.addStoredEnchant(stored, level, true);
        stack.setItemMeta(meta);
        return stack;
    }

    public String name(Map<String, String> translations) {
        String material = translations.get("item.minecraft.enchanted_book");
        if (material == null) return null;
        String key = "enchantment." + enchantment.getNamespace() + "." + enchantment.getKey().replace('/', '.');
        String name = translations.getOrDefault(key, enchantment.toString());
        String rank = translations.getOrDefault("enchantment.level." + level, Integer.toString(level));
        return material + " · " + name + " " + rank;
    }
}
