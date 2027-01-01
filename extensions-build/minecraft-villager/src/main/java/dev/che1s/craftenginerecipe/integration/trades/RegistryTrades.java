package dev.che1s.craftenginerecipe.integration.trades;

import static dev.che1s.craftenginerecipe.integration.trades.TradePage.*;

import com.google.gson.*;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Uses the loaded profession-to-set bindings and resolved holder sets, including datapack
 * overrides.
 */
final class RegistryTrades {
    private final TradePage pages;
    private final BookOffers books;

    RegistryTrades(TradePage pages) {
        this(pages, new BookOffers(BookOffers::lookup));
    }

    RegistryTrades(TradePage pages, BookOffers books) {
        this.pages = pages;
        this.books = books;
    }

    void read() throws ReflectiveOperationException {
        Class<?> serverType = Class.forName("net.minecraft.server.MinecraftServer");
        Object server = serverType.getMethod("getServer").invoke(null);
        Object access = serverType.getMethod("registryAccess").invoke(server);
        Class<?> resourceKey = Class.forName("net.minecraft.resources.ResourceKey");
        Class<?> registry = Class.forName("net.minecraft.core.Registry");
        Class<?> keys = Class.forName("net.minecraft.core.registries.Registries");
        Method lookup =
                Class.forName("net.minecraft.core.RegistryAccess")
                        .getMethod("lookupOrThrow", resourceKey);
        Object professions = lookup.invoke(access, keys.getField("VILLAGER_PROFESSION").get(null));
        Object tradeSets = lookup.invoke(access, keys.getField("TRADE_SET").get(null));
        Class<?> setType = Class.forName("net.minecraft.world.item.trading.TradeSet");
        Method members;
        try {
            members = setType.getMethod("trades");
        } catch (NoSuchMethodException older) {
            members = setType.getMethod("getTrades");
        }
        Method setForLevel =
                Class.forName("net.minecraft.world.entity.npc.villager.VillagerProfession")
                        .getMethod("getTrades", int.class);
        Method value = registry.getMethod("getValue", resourceKey);
        Method identifier = resourceKey.getMethod("identifier");
        Class<?> holder = Class.forName("net.minecraft.core.Holder");
        Method content = holder.getMethod("value");
        Method unwrap = holder.getMethod("unwrapKey");
        var codec = new RegistryJson(access);
        Object tradeCodec =
                Class.forName("net.minecraft.world.item.trading.VillagerTrade")
                        .getField("CODEC")
                        .get(null);

        for (Object entry : (Set<?>) registry.getMethod("entrySet").invoke(professions)) {
            Map.Entry<?, ?> profession = (Map.Entry<?, ?>) entry;
            String id = identifier.invoke(profession.getKey()).toString();
            if (!id.startsWith("minecraft:") || !JOBS.containsKey(id.substring(10))) continue;
            String job = id.substring(10);
            for (int level = 1; level <= 5; level++) {
                Object key = setForLevel.invoke(profession.getValue(), level);
                Object set = key == null ? null : value.invoke(tradeSets, key);
                if (set == null) continue;
                Pool pool = new Pool(job, level);
                int index = 0;
                for (Object trade : (Iterable<?>) members.invoke(set)) {
                    Optional<?> ref = (Optional<?>) unwrap.invoke(trade);
                    String path =
                            ref.isPresent()
                                    ? "key/"
                                            + identifier
                                                    .invoke(ref.get())
                                                    .toString()
                                                    .replace(':', '/')
                                    : "inline/" + index;
                    readTrade(pool, path, codec.encode(tradeCodec, content.invoke(trade)));
                    index++;
                }
            }
        }
    }

    void readTrade(Pool pool, String key, JsonObject trade) {
        List<String> details = new ArrayList<>();
        List<Stack> inputs = new ArrayList<>();
        inputs.add(stack(trade.getAsJsonObject("wants"), details));
        if (trade.has("additional_wants"))
            inputs.add(stack(trade.getAsJsonObject("additional_wants"), details));
        Stack output = stack(trade.getAsJsonObject("gives"), details);
        JsonElement modifiers =
                trade.has("given_item_modifier")
                        ? trade.get("given_item_modifier")
                        : trade.get("given_item_modifiers");
        var variants = books.read(trade.getAsJsonObject("gives"), modifiers);
        describeModifiers(modifiers, details, variants != null);
        JsonElement predicate = trade.get("merchant_predicate");
        if (predicate != null) {
            JsonElement variant = variant(predicate);
            if (variant == null)
                details.add(
                        pages.label(
                                "conditional",
                                "Requires the merchant conditions in this trade definition."));
            else
                details.add(
                        pages.label(
                                "variant",
                                "Villager variant: {variant}",
                                "variant",
                                variant.toString().replace("\"", "")));
        }
        if (variants == null) pages.add(pool, key, inputs, output, details);
        else pages.addBooks(pool, key, inputs, variants, output.amount(), details);
    }

    private void describeModifiers(JsonElement modifiers, List<String> details, boolean expanded) {
        if (modifiers == null || modifiers.isJsonArray() && modifiers.getAsJsonArray().isEmpty())
            return;
        List<JsonElement> functions =
                modifiers.isJsonArray() ? modifiers.getAsJsonArray().asList() : List.of(modifiers);
        boolean described = false;
        for (JsonElement function : functions) {
            if (!function.isJsonObject()) continue;
            JsonObject rule = function.getAsJsonObject();
            JsonElement type = rule.has("type") ? rule.get("type") : rule.get("function");
            if (type == null) continue;
            if (rule.has("include_additional_cost_component")
                    && rule.get("include_additional_cost_component").getAsBoolean()) {
                details.add(
                        pages.label(
                                "variablePrice",
                                "Emerald quantity varies with the generated enchantment."));
            }
            if (!expanded && "minecraft:enchant_randomly".equals(type.getAsString())) {
                details.add(
                        pages.label(
                                "enchant",
                                "Enchantment and level are chosen when the offer is generated."));
                if (rule.has("options")) {
                    details.add(
                            pages.label(
                                    "options",
                                    "Eligible enchantments: {options}",
                                    "options",
                                    rule.get("options").toString().replace("\"", "")));
                }
                described = true;
            }
        }
        if (!expanded && !described)
            details.add(
                    pages.label("modified", "The result is modified when the offer is generated."));
    }

    private static JsonElement variant(JsonElement element) {
        if (!element.isJsonObject()) return null;
        var object = element.getAsJsonObject();
        if (object.has("minecraft:villager/variant"))
            return object.get("minecraft:villager/variant");
        for (var child : object.entrySet()) {
            var match = variant(child.getValue());
            if (match != null) return match;
        }
        return null;
    }

    private Stack stack(JsonObject stack, List<String> details) {
        String item = stack.get("id").getAsString();
        JsonElement count = stack.get("count");
        if (count != null && !(count.isJsonPrimitive() && count.getAsJsonPrimitive().isNumber())) {
            details.add(
                    pages.label(
                            "quantity",
                            "Variable quantity ({item}): {count}",
                            "item",
                            item,
                            "count",
                            count.toString()));
            return new Stack(item, 1);
        }
        if (stack.has("components"))
            details.add(
                    pages.label(
                            "components",
                            "Item component requirements: {components}",
                            "components",
                            stack.get("components")));
        return new Stack(item, count == null ? 1 : count.getAsInt());
    }

    private static final class RegistryJson {
        private final Object ops;
        private final Method encode;
        private final Method get;

        RegistryJson(Object access) throws ReflectiveOperationException {
            Class<?> dynamic = Class.forName("com.mojang.serialization.DynamicOps");
            Object json =
                    Class.forName("com.mojang.serialization.JsonOps")
                            .getField("INSTANCE")
                            .get(null);
            ops =
                    Class.forName("net.minecraft.core.HolderLookup$Provider")
                            .getMethod("createSerializationContext", dynamic)
                            .invoke(access, json);
            encode =
                    Class.forName("com.mojang.serialization.Encoder")
                            .getMethod("encodeStart", dynamic, Object.class);
            get = Class.forName("com.mojang.serialization.DataResult").getMethod("getOrThrow");
        }

        JsonObject encode(Object codec, Object value) throws ReflectiveOperationException {
            return ((JsonElement) get.invoke(encode.invoke(codec, ops, value))).getAsJsonObject();
        }
    }
}
