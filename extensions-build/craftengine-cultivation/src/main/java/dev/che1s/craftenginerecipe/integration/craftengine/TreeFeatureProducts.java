package dev.che1s.craftenginerecipe.integration.craftengine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Reads the effective tree codec, including the flattened block-state syntax in 26.3. */
final class TreeFeatureProducts {
    private final Set<String> states = new LinkedHashSet<>();
    private final Set<String> resolving = new LinkedHashSet<>();
    private final Function<String, JsonElement> providers;

    private TreeFeatureProducts(Function<String, JsonElement> providers) {
        this.providers = providers;
    }

    static List<String> read(JsonElement feature, Function<String, JsonElement> providers) {
        if (feature == null || !feature.isJsonObject()) return List.of();
        JsonObject root = feature.getAsJsonObject();
        if (!root.has("type") || !root.get("type").getAsString().equals("minecraft:tree")) return List.of();
        JsonObject tree = root.has("config") ? root.getAsJsonObject("config") : root;
        TreeFeatureProducts products = new TreeFeatureProducts(providers);
        products.provider(tree.get("trunk_provider"));
        products.provider(tree.get("foliage_provider"));
        // Custom placers can generate additional blocks (e.g. a palm's coconuts).
        for (String key : List.of("trunk_placer", "foliage_placer", "root_placer")) {
            if (tree.has(key)) {
                tree.getAsJsonObject(key).entrySet().stream()
                        .filter(entry -> entry.getKey().endsWith("_provider"))
                        .forEach(entry -> products.provider(entry.getValue()));
            }
        }
        return List.copyOf(products.states);
    }

    private void provider(JsonElement value) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonPrimitive()) {
            String ref = value.getAsString();
            if (resolving.add(ref)) {
                try {
                    provider(providers.apply(ref));
                } finally {
                    resolving.remove(ref);
                }
            }
            return;
        }
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(this::provider);
            return;
        }
        JsonObject node = value.getAsJsonObject();
        if (node.has("id") || node.has("Name")) {
            state(node);
            return;
        }
        // A string in a provider field is a registry reference, while a string in a
        // state field (including weighted entries) is the block ID itself.
        for (String key : List.of("state", "default_state", "states", "low_states", "high_states", "data")) {
            state(node.get(key));
        }
        for (String key : List.of("source", "entries", "fallback", "rules", "then")) {
            provider(node.get(key));
        }
    }

    private void state(JsonElement value) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(this::state);
        } else if (value.isJsonPrimitive()) {
            states.add(value.getAsString());
        } else {
            JsonObject node = value.getAsJsonObject();
            JsonElement id = node.has("id") ? node.get("id") : node.get("Name");
            if (id != null) states.add(id.getAsString());
        }
    }
}
