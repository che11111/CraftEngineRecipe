package dev.che1s.cerweb;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** 读取 CER 物品目录中保存的原始 Base64 数据。 */
final class ItemDataPayloads {
    private ItemDataPayloads() {}

    static Map<String, String> read(Path root, Logger logger) {
        Map<String, String> result = new HashMap<>();
        if (!Files.isDirectory(root)) return Map.of();
        try (Stream<Path> directories = Files.list(root)) {
            for (Path directory : directories.filter(Files::isDirectory).toList()) {
                Path file = directory.resolve("items.yml");
                if (!Files.isRegularFile(file)) continue;
                YamlConfiguration yaml = new YamlConfiguration();
                try {
                    yaml.load(file.toFile());
                } catch (IOException | InvalidConfigurationException error) {
                    logger.warning("Could not read CER item data " + file.getFileName() + ": " + error.getMessage());
                    continue;
                }
                int schema = yaml.getInt("schema");
                if (schema != 2 || !yaml.isList("items")) continue;
                for (Map<?, ?> row : yaml.getMapList("items")) {
                    Object encoded = row.get("data");
                    if (!(encoded instanceof String data) || data.isBlank()) continue;
                    put(result, row.get("canonical-id"), data);
                    put(result, row.get("cer-id"), data);
                }
            }
        } catch (IOException error) {
            logger.warning("Could not list CER item data files: " + error.getMessage());
        }
        return Map.copyOf(result);
    }

    private static void put(Map<String, String> values, Object id, String data) {
        if (id instanceof String itemId && !itemId.isBlank()) values.putIfAbsent(itemId, data);
    }
}
