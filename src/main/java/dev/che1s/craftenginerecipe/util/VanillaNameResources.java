package dev.che1s.craftenginerecipe.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** 加载指定 Minecraft 版本内置的精简原版物品名称翻译。 */
public final class VanillaNameResources {
    private VanillaNameResources() {
    }

    public static Map<String, Map<String, String>> read(ClassLoader loader, String minecraftVersion)
            throws IOException {
        if (loader == null || minecraftVersion == null || minecraftVersion.isBlank()) return Map.of();
        String version = minecraftVersion.trim().replaceFirst("[-+].*$", "");
        String resource = "vanilla-name-lang/minecraft-" + version + ".json";
        InputStream stream = loader.getResourceAsStream(resource);
        // 26.x 的补丁服沿用该发布系列的名称文件，例如 26.1.2 使用 26.1。
        if (stream == null && version.matches("(?:2[6-9]|[3-9][0-9])\\.\\d+\\.\\d+")) {
            String family = version.substring(0, version.lastIndexOf('.'));
            stream = loader.getResourceAsStream("vanilla-name-lang/minecraft-" + family + ".json");
        }
        if (stream == null) return Map.of();
        try (InputStream input = stream) {
            try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (!parsed.isJsonObject()) throw new IOException(resource + ": expected an object");
                Map<String, Map<String, String>> result = new LinkedHashMap<>();
                for (var localeEntry : parsed.getAsJsonObject().entrySet()) {
                    if (!localeEntry.getValue().isJsonObject()) continue;
                    Map<String, String> names = new LinkedHashMap<>();
                    flatten("", localeEntry.getValue().getAsJsonObject(), names);
                    result.put(localeEntry.getKey(), Map.copyOf(names));
                }
                return Map.copyOf(result);
            }
        }
    }

    private static void flatten(String prefix, JsonObject object, Map<String, String> output) {
        for (var entry : object.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            JsonElement value = entry.getValue();
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                output.put(key, value.getAsString());
            } else if (value.isJsonObject()) {
                flatten(key, value.getAsJsonObject(), output);
            }
        }
    }
}
