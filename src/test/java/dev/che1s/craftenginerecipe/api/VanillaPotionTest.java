package dev.che1s.craftenginerecipe.api;

import dev.che1s.craftenginerecipe.api.extension.VanillaTranslations;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VanillaPotionTest {
    @Test
    void heldStackAndRecipeStackProduceTheSameVariantAndKeepCustomProviderIds() {
        ItemStack bottle = new ItemStack() {
            @Override public Material getType() { return Material.SPLASH_POTION; }
            @Override public PotionMeta getItemMeta() {
                return (PotionMeta) Proxy.newProxyInstance(PotionMeta.class.getClassLoader(),
                        new Class<?>[]{PotionMeta.class}, (p, m, a) -> {
                            if (m.getName().equals("getBasePotionType")) return PotionType.LONG_SWIFTNESS;
                            throw new UnsupportedOperationException(m.getName());
                        });
            }
            @Override public ItemStack clone() { return this; }
        };
        String expected = "minecraft:splash_potion/potion/minecraft/long_swiftness";
        assertEquals(expected, VanillaPotion.itemId(bottle));
        assertEquals(expected, RecipeItem.stack("minecraft", "minecraft:splash_potion", bottle).id());
        assertEquals(expected, RecipeItem.stack("craftengine", "minecraft:splash_potion", bottle).id());
        assertEquals("garden:draught", RecipeItem.stack("craftengine", "garden:draught", bottle).id());
        assertEquals("elixir", RecipeItem.stack("slimefun", "elixir", bottle).id());
        assertEquals("minecraft:potion", RecipeItem.stack("minecraft", "minecraft:potion", bottle).id());
    }

    @Test
    void bottleEffectDurationAndStrengthSurviveEveryIdentityRoundTrip() {
        Set<String> addresses = new HashSet<>();
        for (Material bottle : List.of(Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION)) {
            for (String effect : List.of("swiftness", "long_swiftness", "strong_swiftness", "water")) {
                var variant = new VanillaPotion(bottle, NamespacedKey.minecraft(effect));
                var item = RecipeItem.of(variant.id());
                assertEquals(variant, VanillaPotion.parse(item.id()));
                String address = CerItemId.format(item);
                assertTrue(addresses.add(address));
                assertEquals(item, CerItemId.parse(address));
                assertEquals(item, ExternalRecipeSnapshot.identity(ExternalRecipeSnapshot.key(item)));
            }
        }
        var translations = Map.of("item.minecraft.lingering_potion.effect.swiftness", "滞留型迅捷药水");
        assertEquals("滞留型迅捷药水", VanillaTranslations.itemName(translations,
                "minecraft:lingering_potion/potion/minecraft/long_swiftness"));
    }

    @Test
    void bareMaterialsAndOtherProvidersDoNotBecomeSpecificPotions() {
        assertTrue(VanillaPotion.isBottle("minecraft:splash_potion"));
        for (String id : List.of("minecraft:splash_potion", "minecraft:paper/potion/minecraft/water",
                "pack:potion/potion/minecraft/water", "minecraft:potion/potion/minecraft",
                "minecraft:potion/potion//water", "minecraft:potion/potion/minecraft/")) {
            assertNull(VanillaPotion.parse(id));
        }
        var custom = new VanillaPotion(Material.POTION, NamespacedKey.fromString("pack:nested/water"));
        assertEquals(custom, VanillaPotion.parse(custom.id()));
    }
}
