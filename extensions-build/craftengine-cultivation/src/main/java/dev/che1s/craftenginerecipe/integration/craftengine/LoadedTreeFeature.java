package dev.che1s.craftenginerecipe.integration.craftengine;

import com.google.gson.JsonElement;
import net.momirealms.craftengine.bukkit.util.KeyUtils;
import net.momirealms.craftengine.bukkit.util.RegistryOps;
import net.momirealms.craftengine.bukkit.util.RegistryUtils;
import net.momirealms.craftengine.bukkit.world.BukkitWorldManager;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Bukkit;

import java.util.Optional;

/** Encode live feature objects so templates, config factories and data-pack overrides are resolved. */
final class LoadedTreeFeature {
    private static final String FEATURES = "net.minecraft.world.level.levelgen.feature.";

    static JsonElement read(Key key) throws ReflectiveOperationException {
        Object holder = BukkitWorldManager.instance().configuredFeatureHolderById(key);
        if (holder == null) return null;
        Object feature = type("net.minecraft.core.Holder").getMethod("value").invoke(holder);
        Class<?> owner;
        try {
            owner = type(FEATURES + "ConfiguredFeature");
        } catch (ClassNotFoundException modern) {
            owner = type(FEATURES + "Feature");
        }
        return encode(owner, feature);
    }

    static JsonElement provider(String id) {
        try {
            Object registryKey = type("net.minecraft.core.registries.Registries").getField("BLOCK_STATE_PROVIDER").get(null);
            Object registry = RegistryUtils.lookupOrThrow(registryKey);
            Object provider = RegistryUtils.getRegistryValue(registry, KeyUtils.toIdentifier(Key.of(id)));
            return provider == null ? null : encode(type(FEATURES + "stateproviders.BlockStateProvider"), provider);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot read block state provider " + id, failure);
        }
    }

    private static JsonElement encode(Class<?> owner, Object value) throws ReflectiveOperationException {
        Object codec = owner.getField("DIRECT_CODEC").get(null);
        Object ops = RegistryOps.class.getField("JSON").get(null);
        Object result = type("com.mojang.serialization.Encoder")
                .getMethod("encodeStart", type("com.mojang.serialization.DynamicOps"), Object.class)
                .invoke(codec, ops, value);
        Optional<?> encoded = (Optional<?>) type("com.mojang.serialization.DataResult").getMethod("result").invoke(result);
        return (JsonElement) encoded.orElseThrow(() -> new IllegalStateException("Cannot encode " + owner.getSimpleName()));
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, Bukkit.getServer().getClass().getClassLoader());
    }
}
