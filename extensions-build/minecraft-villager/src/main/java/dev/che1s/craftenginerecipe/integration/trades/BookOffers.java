package dev.che1s.craftenginerecipe.integration.trades;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.che1s.craftenginerecipe.api.VanillaEnchantedBook;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;

/** Expands only modifier chains whose complete set of single-enchantment outcomes is known. */
final class BookOffers {
    record Levels(NamespacedKey key, int min, int max) {}
    private final Function<String, List<Levels>> resolve;

    BookOffers(Function<String, List<Levels>> resolve) {
        this.resolve = resolve;
    }

    static List<Levels> lookup(String option) {
        var registry = Registry.ENCHANTMENT;
        Collection<Enchantment> values;
        if (option.startsWith("#")) {
            var tag = RegistryKey.ENCHANTMENT.tagKey(option.substring(1));
            values = registry.hasTag(tag) ? registry.getTagValues(tag) : List.of();
        } else {
            var value = registry.get(NamespacedKey.fromString(option));
            values = value == null ? List.of() : List.of(value);
        }
        return values.stream().map(e -> new Levels(e.getKey(), e.getStartLevel(), e.getMaxLevel())).toList();
    }

    List<VanillaEnchantedBook> range(List<String> options, int min, int max) {
        var found = new TreeMap<String, VanillaEnchantedBook>();
        for (String option : options) {
            for (var enchant : resolve.apply(option)) {
                int first = Math.max(min, enchant.min());
                int last = Math.min(max, enchant.max());
                for (int level = first; level <= last; level++) {
                    var book = new VanillaEnchantedBook(enchant.key(), level);
                    found.put(book.id(), book);
                }
            }
        }
        return List.copyOf(found.values());
    }

    // null leaves unfamiliar data pack rules in their original generic form.
    List<VanillaEnchantedBook> read(JsonObject gives, JsonElement modifiers) {
        if (!VanillaEnchantedBook.MATERIAL.equals(gives.get("id").getAsString())) return null;
        List<VanillaEnchantedBook> books = null;
        if (gives.has("components")) {
            books = fixed(gives.getAsJsonObject("components").get("minecraft:stored_enchantments"));
            if (books == null) return null;
        }
        boolean guarded = false;
        for (JsonElement function : elements(modifiers)) {
            if (!function.isJsonObject()) return null;
            JsonObject rule = function.getAsJsonObject();
            if (rule.has("conditions") && !elements(rule.get("conditions")).isEmpty()) return null;
            switch (type(rule)) {
                case "minecraft:enchant_randomly" -> {
                    if (books != null || !rule.has("options")
                            || !rule.has("only_compatible") || rule.get("only_compatible").getAsBoolean()) return null;
                    var options = elements(rule.get("options"));
                    if (options.stream().anyMatch(v -> !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isString())) return null;
                    books = range(options.stream().map(JsonElement::getAsString).toList(), 1, 255);
                }
                case "minecraft:set_enchantments" -> {
                    if (books != null) return null;
                    books = fixed(rule.get("enchantments"));
                    if (books == null) return null;
                }
                case "minecraft:filtered" -> {
                    if (books == null || !isDiscardGuard(rule)) return null;
                    var predicate = rule.getAsJsonObject("item_filter").getAsJsonObject("predicates")
                            .getAsJsonArray("minecraft:stored_enchantments").get(0).getAsJsonObject();
                    if (!predicate.isEmpty()) {
                        if (predicate.size() != 1 || !predicate.has("levels") || !predicate.get("levels").isJsonPrimitive()) return null;
                        int required = predicate.get("levels").getAsInt();
                        books = books.stream().filter(book -> book.level() == required).toList();
                    }
                    guarded = true;
                }
                default -> { return null; }
            }
        }
        return books != null && books.isEmpty() && !guarded ? null : books;
    }

    private List<VanillaEnchantedBook> fixed(JsonElement enchants) {
        if (enchants == null || !enchants.isJsonObject() || enchants.getAsJsonObject().size() != 1) return null;
        var entry = enchants.getAsJsonObject().entrySet().iterator().next();
        if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isNumber()) return null;
        int level = entry.getValue().getAsInt();
        if (level <= 0 || level > 255) return null;
        return resolve.apply(entry.getKey()).stream().map(e -> new VanillaEnchantedBook(e.key(), level)).toList();
    }

    private static boolean isDiscardGuard(JsonObject rule) {
        if (rule.has("on_pass") || !rule.has("on_fail") || !rule.get("on_fail").isJsonObject()
                || !rule.has("item_filter") || !rule.get("item_filter").isJsonObject()) return false;
        JsonObject fail = rule.getAsJsonObject("on_fail");
        if (fail.size() != 1 || !type(fail).equals("minecraft:discard")) return false;
        JsonObject filter = rule.getAsJsonObject("item_filter");
        if (filter.size() != 2 || !filter.has("items") || !filter.get("items").isJsonPrimitive()
                || !VanillaEnchantedBook.MATERIAL.equals(filter.get("items").getAsString())
                || !filter.has("predicates") || !filter.get("predicates").isJsonObject()) return false;
        var predicates = filter.getAsJsonObject("predicates");
        var stored = predicates.get("minecraft:stored_enchantments");
        return predicates.size() == 1 && stored != null && stored.isJsonArray()
                && stored.getAsJsonArray().size() == 1 && stored.getAsJsonArray().get(0).isJsonObject();
    }

    private static String type(JsonObject rule) {
        var type = rule.has("type") ? rule.get("type") : rule.get("function");
        return type != null && type.isJsonPrimitive() ? type.getAsString() : "";
    }

    private static List<JsonElement> elements(JsonElement value) {
        if (value == null) return List.of();
        return value.isJsonArray() ? value.getAsJsonArray().asList() : List.of(value);
    }
}
