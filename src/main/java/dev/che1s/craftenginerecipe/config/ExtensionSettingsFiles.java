package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 管理菜单合并各扩展的配置供界面读取，每个扩展分别持有自己的配置文件。 */
final class ExtensionSettingsFiles {
    private static final Map<String, List<String>> COMMON_COMMENTS = Map.of(
            "mode", List.of("扩展状态：ask 等待管理员选择，enabled 启用，disabled 停用。",
                    "Extension mode: ask waits for administrator approval, enabled enables it, disabled disables it."),
            "export-missing", List.of("自动导出此来源缺少的配方文件。",
                    "Automatically export missing recipe files for this source."),
            "reexport-on-reload", List.of("CER 重载来源配方时，重新导出此来源的配方文件。",
                    "Re-export this source when CER reloads source recipes."),
            "reexport-craftengine-on-ce-reload", List.of("允许在 CraftEngine 重载后自动重新导出配方。",
                    "Allow recipe re-export after CraftEngine reloads."),
            "cultivation", List.of("导出此来源提供的栽培数据。",
                    "Export the cultivation data provided by this source."),
            "presets", List.of("物品分类预设及各预设的启用状态。",
                    "Item category presets and their activation modes."));

    private final Path directory;
    private final Map<Path,String> previous = new LinkedHashMap<>();
    private final Map<String,String> presetOwners = new LinkedHashMap<>();

    ExtensionSettingsFiles(Path dataFolder) { this.directory = dataFolder.resolve("extdata"); }

    private Path file(String source) throws IOException {
        if (!source.matches("[a-z0-9][a-z0-9_.-]*"))
            throw new IOException("Invalid extension directory name: " + source);
        return directory.resolve(source).resolve("integration.yml");
    }

    void load(FileConfiguration combined) throws IOException, InvalidConfigurationException {
        if (!Files.isDirectory(directory)) return;
        Map<Object, Map<?,?>> presets = new LinkedHashMap<>();
        for (Map<?,?> preset : combined.getMapList("category-presets")) presets.put(preset.get("id"), preset);
        try (var paths = Files.list(directory)) {
            for (Path dir : paths.sorted().toList()) {
                if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) continue;
                String source = dir.getFileName().toString();
                Path path = dir.resolve("integration.yml");
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
                if (!file(source).equals(path)) throw new IOException("Invalid extension settings path: " + path);
                String raw = Files.readString(path);
                YamlConfiguration config = new YamlConfiguration();
                config.loadFromString(raw);
                previous.put(path, raw);
                for (String key : config.getKeys(true)) {
                    if (!key.equals("presets") && !config.isConfigurationSection(key))
                        combined.set("integrations." + source + "." + key, config.get(key));
                }
                for (Map<?,?> preset : config.getMapList("presets")) {
                    if (preset.get("id") instanceof String id) {
                        presets.put(id, preset);
                        presetOwners.put(id, source);
                    }
                }
            }
        }
        if (!presets.isEmpty()) combined.set("category-presets", List.copyOf(presets.values()));
    }

    void save(FileConfiguration combined, Collection<String> installed, Map<String,String> owners) throws IOException {
        Map<String,YamlConfiguration> bySource = new LinkedHashMap<>();
        installed.forEach(source -> bySource.put(source, new YamlConfiguration()));
        var sources = combined.getConfigurationSection("integrations");
        if (sources != null) for (String source : sources.getKeys(false)) {
            var values = sources.getConfigurationSection(source);
            if (values == null) continue;
            var local = bySource.computeIfAbsent(source, ignored -> new YamlConfiguration());
            for (String key : values.getKeys(true)) {
                if (!values.isConfigurationSection(key)) local.set(key, values.get(key));
            }
        }
        Map<String,List<Map<?,?>>> grouped = new LinkedHashMap<>();
        for (var preset : combined.getMapList("category-presets")) {
            String id = String.valueOf(preset.get("id"));
            String owner = presetOwners.getOrDefault(id, owners.getOrDefault(id, "local-presets"));
            grouped.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(preset);
        }
        grouped.forEach((owner,presets) -> bySource.computeIfAbsent(owner, ignored -> new YamlConfiguration())
                .set("presets", presets));

        // 写入管理员的选择之前，先检查所有发生变化的文件。
        Map<Path,String> changed = new LinkedHashMap<>();
        for (var entry : bySource.entrySet()) {
            Path path = file(entry.getKey());
            String old = previous.get(path);
            YamlConfiguration current = new YamlConfiguration();
            if (old != null) try {
                current.loadFromString(old);
            } catch (InvalidConfigurationException error) { throw new IOException(path.toString(), error); }
            var next = entry.getValue();
            boolean dirty = old == null;
            for (String key : current.getKeys(false)) {
                if (!next.contains(key)) { current.set(key, null); dirty = true; }
            }
            for (String key : next.getKeys(true)) {
                if (!next.isConfigurationSection(key) && !Objects.equals(current.get(key), next.get(key))) {
                    current.set(key, next.get(key)); dirty = true;
                }
            }
            for (String key : current.getKeys(true)) {
                if (!current.getComments(key).isEmpty() || !current.getInlineComments(key).isEmpty()) continue;
                List<String> comments = combined.getComments("integrations." + entry.getKey() + "." + key);
                if (comments.isEmpty()) comments = COMMON_COMMENTS.getOrDefault(key, List.of());
                if (!comments.isEmpty()) {
                    current.setComments(key, comments);
                    dirty = true;
                }
            }
            if (!dirty) continue;
            if (!Objects.equals(old, Files.exists(path) ? Files.readString(path) : null))
                throw new IOException(path + " changed externally; reload before saving");
            changed.put(path, current.saveToString());
        }
        Map<Path,String> written = new LinkedHashMap<>();
        try {
            for (var entry : changed.entrySet()) {
                Path path = entry.getKey();
                Files.createDirectories(path.getParent());
                String old = previous.get(path);
                if (old == null) {
                    Files.writeString(path, entry.getValue(), java.nio.file.StandardOpenOption.CREATE_NEW);
                } else IntegrationSettings.writeIfUnchanged(path, old, entry.getValue());
                written.put(path, old);
            }
        } catch (IOException failure) {
            for (var entry : written.entrySet()) try {
                Path path = entry.getKey();
                if (entry.getValue() != null) IntegrationSettings.writeIfUnchanged(path, changed.get(path), entry.getValue());
                else if (changed.get(path).equals(Files.readString(path))) Files.delete(path);
            } catch (IOException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
        previous.putAll(changed);
    }
}
