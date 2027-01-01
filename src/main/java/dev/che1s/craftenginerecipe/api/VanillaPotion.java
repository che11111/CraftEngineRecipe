package dev.che1s.craftenginerecipe.api;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.Objects;

/** 用瓶型和注册表中的基础药水键标识药水，保留时长和等级变种。 */
public record VanillaPotion(Material bottle, NamespacedKey type) {
    private static final String SEPARATOR = "/potion/";

    public VanillaPotion {
        if (bottle != Material.POTION && bottle != Material.SPLASH_POTION && bottle != Material.LINGERING_POTION) {
            throw new IllegalArgumentException("Expected a potion bottle");
        }
        Objects.requireNonNull(type, "type");
    }

    private static Material bottle(String id) {
        return switch (id) {
            case "minecraft:potion" -> Material.POTION;
            case "minecraft:splash_potion" -> Material.SPLASH_POTION;
            case "minecraft:lingering_potion" -> Material.LINGERING_POTION;
            default -> null;
        };
    }

    public static boolean isBottle(String id) {
        return id != null && bottle(id) != null;
    }

    public static VanillaPotion parse(String id) {
        int marker = id == null ? -1 : id.indexOf(SEPARATOR);
        if (marker < 0) return null;
        Material bottle = bottle(id.substring(0, marker));
        if (bottle == null) return null;
        int namespace = marker + SEPARATOR.length();
        int slash = id.indexOf('/', namespace);
        if (slash <= namespace || slash + 1 >= id.length()) return null;
        NamespacedKey type = NamespacedKey.fromString(id.substring(namespace, slash) + ":" + id.substring(slash + 1));
        return type == null ? null : new VanillaPotion(bottle, type);
    }

    public String id() {
        return bottle.getKey() + SEPARATOR + type.getNamespace() + "/" + type.getKey();
    }

    public static String itemId(ItemStack stack) {
        if (stack == null) return null;
        Material bottle = stack.getType();
        if (bottle != Material.POTION && bottle != Material.SPLASH_POTION && bottle != Material.LINGERING_POTION) return null;
        if (!(stack.getItemMeta() instanceof PotionMeta meta)) return null;
        PotionType type = meta.getBasePotionType();
        return type == null ? null : new VanillaPotion(bottle, type.getKey()).id();
    }

    public ItemStack stack() {
        PotionType potion = Registry.POTION.get(type);
        if (potion == null) return null;
        ItemStack stack = new ItemStack(bottle);
        PotionMeta meta = (PotionMeta) stack.getItemMeta();
        meta.setBasePotionType(potion);
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack fromId(String id) {
        VanillaPotion potion = parse(id);
        return potion == null ? null : potion.stack();
    }

    /** 原版名称按效果和瓶型翻译，时长及等级由物品的效果提示展示。 */
    public String translationKey() {
        String effect = type.getKey();
        if (type.getNamespace().equals("minecraft")) {
            if (effect.startsWith("long_")) effect = effect.substring(5);
            else if (effect.startsWith("strong_")) effect = effect.substring(7);
        }
        return "item.minecraft." + bottle.getKey().getKey() + ".effect." + effect;
    }
}
