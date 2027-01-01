package dev.che1s.craftenginerecipe.integration.trades;

import static dev.che1s.craftenginerecipe.integration.trades.TradePage.*;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads 1.21 offer factories without invoking getOffer, creating villagers or searching for
 * structures.
 */
final class LegacyTrades {
    private final TradePage pages;
    private final Object items;
    private final Method itemKey;
    private final Method resourceId;
    private final Method holderValue;

    LegacyTrades(TradePage pages) throws ReflectiveOperationException {
        this.pages = pages;
        items =
                Class.forName("net.minecraft.core.registries.BuiltInRegistries")
                        .getField("ITEM")
                        .get(null);
        itemKey = Class.forName("net.minecraft.core.Registry").getMethod("getKey", Object.class);
        holderValue = Class.forName("net.minecraft.core.Holder").getMethod("value");
        Class<?> key = Class.forName("net.minecraft.resources.ResourceKey");
        Method id;
        try {
            id = key.getMethod("identifier");
        } catch (NoSuchMethodException older) {
            id = key.getMethod("location");
        }
        resourceId = id;
    }

    void read() throws ReflectiveOperationException {
        Class<?> table;
        try {
            table = Class.forName("net.minecraft.world.entity.npc.villager.VillagerTrades");
        } catch (ClassNotFoundException older) {
            table = Class.forName("net.minecraft.world.entity.npc.VillagerTrades");
        }
        Map<?, ?> normal = (Map<?, ?>) table.getField("TRADES").get(null);
        Map<?, ?> experimental =
                rebalanced()
                        ? (Map<?, ?>) table.getField("EXPERIMENTAL_TRADES").get(null)
                        : Map.of();
        for (var entry : normal.entrySet()) {
            String profession = resourceId.invoke(entry.getKey()).toString();
            if (!profession.startsWith("minecraft:") || !JOBS.containsKey(profession.substring(10)))
                continue;
            var levels =
                    (Map<?, ?>)
                            (experimental.containsKey(entry.getKey())
                                    ? experimental.get(entry.getKey())
                                    : entry.getValue());
            for (var level : levels.entrySet()) {
                Object[] offers = (Object[]) level.getValue();
                var pool = new Pool(profession.substring(10), (Integer) level.getKey());
                for (int i = 0; i < offers.length; i++)
                    readOffer(pool, "offer/" + i, offers[i], List.of());
            }
        }
    }

    private static boolean rebalanced() throws ReflectiveOperationException {
        Class<?> server = Class.forName("net.minecraft.server.MinecraftServer");
        Object world =
                server.getMethod("getWorldData").invoke(server.getMethod("getServer").invoke(null));
        Object flags =
                Class.forName("net.minecraft.world.level.storage.WorldData")
                        .getMethod("enabledFeatures")
                        .invoke(world);
        Object flag =
                Class.forName("net.minecraft.world.flag.FeatureFlags")
                        .getField("TRADE_REBALANCE")
                        .get(null);
        return (boolean)
                flags.getClass().getMethod("contains", flag.getClass()).invoke(flags, flag);
    }

    private void readOffer(Pool pool, String key, Object offer, List<String> conditions)
            throws ReflectiveOperationException {
        if (offer == null) return;
        List<String> notes = new ArrayList<>(conditions);
        List<Stack> inputs = new ArrayList<>();
        Stack out;
        switch (offer.getClass().getSimpleName()) {
            case "TypeSpecificTrade", "EmeraldsForVillagerTypeItem" -> {
                for (var entry : ((Map<?, ?>) field(offer, "trades")).entrySet()) {
                    String variant = resourceId.invoke(entry.getKey()).toString();
                    String variantKey = key + "/" + variant.replace(':', '/');
                    var details =
                            List.of(
                                    pages.label(
                                            "variant",
                                            "Villager variant: {variant}",
                                            "variant",
                                            variant));
                    if (offer.getClass().getSimpleName().equals("TypeSpecificTrade")) {
                        readOffer(pool, variantKey, entry.getValue(), details);
                    } else {
                        var cost = new Stack(id(entry.getValue()), num(offer, "cost"));
                        pages.add(pool, variantKey, List.of(cost), emerald(1), details);
                    }
                }
                return;
            }
            case "EmeraldForItems" -> {
                inputs.add(cost(field(offer, "itemStack")));
                out = emerald(num(offer, "emeraldAmount"));
            }
            case "ItemsForEmeralds", "ItemsAndEmeraldsToItems" -> {
                inputs.add(emerald(num(offer, "emeraldCost")));
                if (offer.getClass().getSimpleName().equals("ItemsAndEmeraldsToItems")) {
                    inputs.add(cost(field(offer, "fromItem")));
                    out = stack(field(offer, "toItem"));
                } else out = stack(field(offer, "itemStack"));
                if (((Optional<?>) field(offer, "enchantmentProvider")).isPresent())
                    notes.add(modified());
            }
            case "EnchantBookForEmeralds" -> {
                inputs.add(emerald(1));
                inputs.add(new Stack("minecraft:book", 1));
                Object tag = field(offer, "tradeableEnchantments");
                String name = tag.getClass().getMethod(resourceId.getName()).invoke(tag).toString();
                var books = new BookOffers(BookOffers::lookup).range(List.of("#" + name),
                        num(offer, "minLevel"), num(offer, "maxLevel"));
                if (books.isEmpty()) {
                    pages.add(pool, key, inputs, new Stack("minecraft:book", 1), notes);
                    return;
                }
                notes.add(
                        pages.label(
                                "variablePrice",
                                "Emerald quantity varies with the generated enchantment."));
                pages.addBooks(pool, key, inputs, books, 1, notes);
                return;
            }
            case "EnchantedItemForEmeralds" -> {
                inputs.add(emerald(num(offer, "baseEmeraldCost")));
                out = stack(field(offer, "itemStack"));
                notes.add(
                        pages.label(
                                "variablePrice",
                                "Emerald quantity varies with the generated enchantment."));
                notes.add(modified());
            }
            case "TreasureMapForEmeralds" -> {
                inputs.add(emerald(num(offer, "emeraldCost")));
                inputs.add(new Stack("minecraft:compass", 1));
                out = new Stack("minecraft:filled_map", 1);
                notes.add("<lang:" + field(offer, "displayName") + ">");
            }
            case "TippedArrowForItemsAndEmeralds" -> {
                inputs.add(emerald(num(offer, "emeraldCost")));
                inputs.add(new Stack(id(field(offer, "fromItem")), num(offer, "fromCount")));
                out = new Stack(stack(field(offer, "toItem")).item(), num(offer, "toCount"));
                notes.add(modified());
            }
            case "SuspiciousStewForEmerald" -> {
                inputs.add(emerald(1));
                out = new Stack("minecraft:suspicious_stew", 1);
                notes.add(modified());
            }
            case "DyedArmorForEmeralds" -> {
                inputs.add(emerald(num(offer, "value")));
                out = new Stack(id(field(offer, "item")), 1);
                notes.add(modified());
            }
            default -> {
                return;
            } // FailureItemListing and third-party factories have no known static offer.
        }
        pages.add(pool, key, inputs, out, notes);
    }

    private String modified() {
        return pages.label("modified", "The result is modified when the offer is generated.");
    }

    private static Stack emerald(int amount) {
        return new Stack("minecraft:emerald", amount);
    }

    private String id(Object item) throws ReflectiveOperationException {
        return itemKey.invoke(items, item).toString();
    }

    private Stack stack(Object stack) throws ReflectiveOperationException {
        return new Stack(
                id(stack.getClass().getMethod("getItem").invoke(stack)),
                (int) stack.getClass().getMethod("getCount").invoke(stack));
    }

    private Stack cost(Object cost) throws ReflectiveOperationException {
        Object holder = cost.getClass().getMethod("item").invoke(cost);
        return new Stack(
                id(holderValue.invoke(holder)),
                (int) cost.getClass().getMethod("count").invoke(cost));
    }

    private static Object field(Object instance, String name) throws ReflectiveOperationException {
        Field field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }

    private static int num(Object instance, String name) throws ReflectiveOperationException {
        return (int) field(instance, name);
    }
}
