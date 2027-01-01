package dev.che1s.cerweb;

import net.momirealms.craftengine.core.pack.model.generation.ModelGenerator;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.util.Key;
import net.momirealms.craftengine.core.util.MinecraftVersion;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 在 ZIP 加密前保存模型快照，使用与 CE 构建客户端资源包相同的生成模型。 */
final class GeneratedAssets {
    static Map<String, byte[]> capture(CraftEngine engine, String gameVersion) {
        Map<String, byte[]> files = new HashMap<>();
        var items = engine.itemManager();
        MinecraftVersion version = MinecraftVersion.byName(gameVersion);
        items.modernItemModels1_21_4().forEach((key, model) -> files.put(
                path("items", key, ".json"), model.toJson(version).toString().getBytes(StandardCharsets.UTF_8)));
        for (ModelGenerator source : List.of(items, engine.blockManager())) {
            source.modelsToGenerate().forEach((key, model) -> files.put(
                    path("models", key, ".json"), model.get().toString().getBytes(StandardCharsets.UTF_8)));
            source.texturesToGenerate().forEach((key, png) -> files.put(path("textures", key, ".png"), png));
        }
        return files;
    }

    private static String path(String folder, Key key, String suffix) {
        return "assets/" + key.namespace() + "/" + folder + "/" + key.value() + suffix;
    }
}
