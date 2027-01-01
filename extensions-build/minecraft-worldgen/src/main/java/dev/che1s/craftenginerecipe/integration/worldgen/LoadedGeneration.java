package dev.che1s.craftenginerecipe.integration.worldgen;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;


/** The NMS boundary. All worldgen values come from the active level and its frozen registries. */
final class LoadedGeneration {
    private static final String CORE = "net.minecraft.core.";
    private static final String FEATURE = "net.minecraft.world.level.levelgen.feature.";
    private static final String PLACED = "net.minecraft.world.level.levelgen.placement.PlacedFeature";
    private static final String DYNAMIC = "com.mojang.serialization.DynamicOps";
    private final Object registryAccess;
    private final Object ops;
    private final Object resources;
    private final Object generator;
    private final boolean modern;
    private record RuleRegistry(Object registry, String codec, Map<String, JsonElement> encoded) {}
    private final Map<String, RuleRegistry> registries = new HashMap<>();
    private final Map<String, JsonElement> documents = new HashMap<>();
    record Placement(Object value, Set<String> biomes) {}

    LoadedGeneration(World world) throws ReflectiveOperationException {
        // 26.3+ uses FEATURE and BLOCK_STATE_PROVIDER instead of CONFIGURED_FEATURE.
        this.modern = java.util.Arrays.stream(type(CORE + "registries.Registries").getFields())
                .anyMatch(field -> field.getName().equals("BLOCK_STATE_PROVIDER"));
        Object level = world.getClass().getMethod("getHandle").invoke(world);
        registryAccess = call(level, "registryAccess");
        ops = type(CORE + "HolderLookup$Provider").getMethod("createSerializationContext", type(DYNAMIC))
                .invoke(registryAccess, field("com.mojang.serialization.JsonOps", "INSTANCE"));
        generator = call(call(level, "getChunkSource"), "getGenerator");
        resources = call(call(level, "getServer"), "getResourceManager");
    }

    Map<String, Placement> placements() throws ReflectiveOperationException {
        var placements = new java.util.TreeMap<String, Placement>();
        Object source = call(generator, "getBiomeSource");
        Method settings = generator.getClass().getMethod("getBiomeGenerationSettings", type(CORE + "Holder"));
        for (Object biome : (Iterable<?>) call(source, "possibleBiomes")) {
            String biomeId = key(biome);
            for (Object step : (Iterable<?>) call(settings.invoke(generator, biome), "features")) {
                for (Object holder : (Iterable<?>) step) {
                    String id = key(holder);
                    if (id == null || biomeId == null) continue;
                    var placed = placements.get(id);
                    if (placed == null) {
                        placed = new Placement(value(holder), new TreeSet<>());
                        placements.put(id, placed);
                    }
                    placed.biomes.add(biomeId);
                }
            }
        }
        return placements;
    }

    JsonElement placed(Object value) throws ReflectiveOperationException {
        return encode(PLACED, value);
    }

    JsonElement resolve(String kind, String id) {
        try {
            if (!registries.containsKey(kind)) {
                String fieldName;
                String codec;
                switch (kind) {
                    case "feature" -> {
                        fieldName = modern ? "FEATURE" : "CONFIGURED_FEATURE";
                        codec = FEATURE + (modern ? "Feature" : "ConfiguredFeature");
                    }
                    case "placed" -> { fieldName = "PLACED_FEATURE"; codec = PLACED; }
                    case "provider" -> {
                        if (!modern) return null;
                        fieldName = "BLOCK_STATE_PROVIDER";
                        codec = FEATURE + "stateproviders.BlockStateProvider";
                    }
                    default -> throw new IllegalArgumentException(kind);
                }
                Object registry = type(CORE + "RegistryAccess").getMethod("lookupOrThrow",
                        type("net.minecraft.resources.ResourceKey")).invoke(registryAccess,
                        field(CORE + "registries.Registries", fieldName));
                registries.put(kind, new RuleRegistry(registry, codec, new HashMap<>()));
            }
            var rules = registries.get(kind);
            if (!rules.encoded.containsKey(id)) {
                Class<?> identifier = type("net.minecraft.resources.Identifier");
                Object name = identifier.getMethod("parse", String.class).invoke(null, id);
                Object value = type(CORE + "Registry").getMethod("getValue", identifier).invoke(rules.registry, name);
                rules.encoded.put(id, value == null ? null : encode(rules.codec, value));
            }
            return rules.encoded.get(id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot read active " + kind + " registry", ex);
        }
    }

    private JsonElement encode(String codecOwner, Object value) throws ReflectiveOperationException {
        Object codec = field(codecOwner, "DIRECT_CODEC");
        Object result = type("com.mojang.serialization.Encoder").getMethod("encodeStart", type(DYNAMIC), Object.class)
                .invoke(codec, ops, value);
        Optional<?> json = (Optional<?>) type("com.mojang.serialization.DataResult").getMethod("result").invoke(result);
        return (JsonElement) json.orElse(null);
    }

    JsonElement loot(Material block) throws ReflectiveOperationException {
        Object nms = type(Bukkit.getServer().getClass().getPackageName() + ".util.CraftMagicNumbers")
                .getMethod("getBlock", Material.class).invoke(null, block);
        Optional<?> key = (Optional<?>) call(nms, "getLootTable");
        return key.isPresent() ? document("loot_table", call(key.get(), "identifier").toString()) : null;
    }

    JsonElement document(String directory, String id) {
        String[] parts = id.split(":", 2);
        String path = parts.length == 2 ? parts[0] + ":" + directory + "/" + parts[1] : "minecraft:" + directory + "/" + id;
        if (documents.containsKey(path)) return documents.get(path);
        try {
            Class<?> identifier = type("net.minecraft.resources.Identifier");
            Object name = identifier.getMethod("parse", String.class).invoke(null, path + ".json");
            Optional<?> resource = (Optional<?>) type("net.minecraft.server.packs.resources.ResourceProvider")
                    .getMethod("getResource", identifier).invoke(resources, name);
            JsonElement json = null;
            if (resource.isPresent()) {
                try (Reader reader = (Reader) call(resource.get(), "openAsReader")) {
                    json = JsonParser.parseReader(reader);
                }
            }
            documents.put(path, json);
            return json;
        } catch (ReflectiveOperationException | IOException ex) {
            throw new IllegalStateException("Cannot read active pack resource " + path, ex);
        }
    }

    private static Object value(Object holder) throws ReflectiveOperationException {
        return type(CORE + "Holder").getMethod("value").invoke(holder);
    }

    private static String key(Object holder) throws ReflectiveOperationException {
        Optional<?> key = (Optional<?>) type(CORE + "Holder").getMethod("unwrapKey").invoke(holder);
        return key.isEmpty() ? null : call(key.get(), "identifier").toString();
    }

    private static Object call(Object receiver, String name) throws ReflectiveOperationException {
        return receiver.getClass().getMethod(name).invoke(receiver);
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, Bukkit.getServer().getClass().getClassLoader());
    }

    private static Object field(String owner, String name) throws ReflectiveOperationException {
        return type(owner).getField(name).get(null);
    }
}
