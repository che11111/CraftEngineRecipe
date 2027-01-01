package dev.che1s.craftenginerecipe.integration.fishing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Encode Paper's loaded tables with the same reloadable registries that resolve their references. */
final class RegisteredFishingTables {
    private final Object codec;
    private final Object ops;
    private final Method encode;
    private final Method result;
    private final Map<String, JsonObject> tables = new HashMap<>();

    RegisteredFishingTables() throws ReflectiveOperationException {
        Class<?> serverType = type("net.minecraft.server.MinecraftServer");
        Object server = serverType.getMethod("getServer").invoke(null);
        Object registries = serverType.getMethod("reloadableRegistries").invoke(server);
        Object lookup = registries.getClass().getMethod("lookup").invoke(registries);
        Class<?> dynamic = type("com.mojang.serialization.DynamicOps");
        Object jsonOps = type("com.mojang.serialization.JsonOps").getField("INSTANCE").get(null);
        this.ops = type("net.minecraft.core.HolderLookup$Provider")
                .getMethod("createSerializationContext", dynamic).invoke(lookup, jsonOps);
        this.codec = type("net.minecraft.world.level.storage.loot.LootTable").getField("DIRECT_CODEC").get(null);
        this.encode = type("com.mojang.serialization.Encoder").getMethod("encodeStart", dynamic, Object.class);
        this.result = type("com.mojang.serialization.DataResult").getMethod("result");
    }

    JsonObject read(String id) {
        return tables.computeIfAbsent(id, name -> {
            var key = NamespacedKey.fromString(name);
            var table = key == null ? null : Bukkit.getLootTable(key);
            if (table == null) throw new IllegalStateException("Missing registered fishing loot table " + name);
            try {
                Object handle = table.getClass().getMethod("getHandle").invoke(table);
                Object encoded = encode.invoke(codec, ops, handle);
                Optional<?> json = (Optional<?>) result.invoke(encoded);
                return ((JsonElement) json.orElseThrow(() ->
                        new IllegalStateException("Cannot encode fishing table " + name + ": " + encoded))).getAsJsonObject();
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Cannot read registered fishing table " + name, ex);
            }
        });
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, Bukkit.getServer().getClass().getClassLoader());
    }
}
