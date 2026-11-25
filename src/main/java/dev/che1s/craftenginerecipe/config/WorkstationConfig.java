package dev.che1s.craftenginerecipe.config;

import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.category.CategoryNamespaces;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * 管理“按合成器浏览”的有序条目，包括合成器与自定义按钮。
 * 新发现的合成器会自动追加，已有顺序和按钮不会被覆盖。
 */
public final class WorkstationConfig {
    private static final String HEADER = """
            CraftEngineRecipe 合成器按钮配置 / Workstation button configuration
            合成器条目使用 id；自定义按钮使用 display + actions。
            Workstation entries use id; custom buttons use display + actions.
            按钮支持 visibility、permission、hide-inaccessible 与 actions。
            Buttons support visibility, permission, hide-inaccessible and actions.
            未列出的新合成器会自动追加到末尾，已有条目顺序不会被覆盖。
            Newly discovered workstations are appended automatically without replacing existing entries.
            """;

    private final Path targetFile;
    private final Path legacyFile;
    private Path file;
    private final Logger logger;
    private final NavigationPersistence persistence;
    private volatile CompletableFuture<Void> pendingWrite = CompletableFuture.completedFuture(null);
    private volatile List<Entry> entries = List.of();

    public WorkstationConfig(Path dataFolder, Logger logger) {
        this(dataFolder, logger, NavigationPersistence.direct(logger));
    }

    public WorkstationConfig(Path dataFolder, Logger logger, NavigationPersistence persistence) {
        this.targetFile = dataFolder.resolve("navigation/workstations.yml");
        this.legacyFile = dataFolder.resolve("workstations.yml");
        this.file = this.resolveSource();
        this.logger = logger;
        this.persistence = persistence;
    }

    public void load() {
        this.file = this.resolveSource();
        if (!Files.isRegularFile(this.file)) {
            this.entries = List.of();
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            boolean legacySource = !this.file.equals(this.targetFile);
            yaml.load(this.file.toFile());
            List<Entry> parsed = new ArrayList<>();
            List<?> configured = yaml.getList("entries");
            boolean legacyOrder = configured == null;
            if (configured != null) {
                for (Object value : configured) {
                    if (!(value instanceof Map<?, ?> map)) continue;
                    if (map.get("display") instanceof Map<?, ?>) {
                        parsed.add(new ButtonEntry(CategoryNamespaces.parseButtonEntry(map)));
                        continue;
                    }
                    String id = text(map.get("id"));
                    if (!id.isBlank()) parsed.add(new StationEntry(id, text(map.get("cer-managed-by"))));
                }
            } else {
                // 兼容最初版本的 order: 列表。
                for (String id : yaml.getStringList("order")) {
                    if (id != null && !id.isBlank()) parsed.add(new StationEntry(id.trim()));
                }
            }
            this.entries = deduplicateStations(parsed);
            if (legacyOrder || legacySource) this.save();
        } catch (IOException | InvalidConfigurationException error) {
            this.logger.warning("Cannot load workstations.yml: " + error.getMessage());
        }
    }

    private Path resolveSource() {
        // 优先使用 navigation/workstations.yml；仅在旧文件存在且新文件不存在时回退。
        return Files.isRegularFile(this.targetFile) || !Files.isRegularFile(this.legacyFile)
                ? this.targetFile : this.legacyFile;
    }

    /** 将已发现但尚未写入配置的合成器追加到末尾。 */
    public synchronized int sync(Collection<String> discovered) {
        return this.sync(discovered, List.of(), ignored -> "");
    }

    /**
     * 应用扩展导航、标记归属，并移除归属于不可用 JAR 的条目。
     * 现有本地条目保持原位，仅追加缺失条目。
     */
    public synchronized Reconciliation reconcile(
            Collection<String> discovered,
            Collection<dev.che1s.craftenginerecipe.integration.extension.ExtensionManager.ManagedWorkstationPreset> presets,
            Set<String> activeJarNames,
            Function<String, String> ownerResolver) {
        Set<String> active = activeJarNames == null ? Set.of() : Set.copyOf(activeJarNames);
        int removed = 0;
        List<Entry> next = new ArrayList<>(this.entries.size());
        Set<String> removedStations = new LinkedHashSet<>();
        for (Entry entry : this.entries) {
            if (entry instanceof StationEntry station && !station.managedBy().isBlank()
                    && !active.contains(station.managedBy())) {
                removed++;
                removedStations.add(station.id());
                continue;
            }
            next.add(entry);
        }

        LinkedHashMap<String, Integer> stationIndexes = new LinkedHashMap<>();
        for (int index = 0; index < next.size(); index++) {
            if (next.get(index) instanceof StationEntry station) {
                stationIndexes.putIfAbsent(station.id(), index);
            }
        }

        int added = 0;
        for (var preset : presets) {
            String id = preset.stationId();
            String owner = ownerResolver == null ? "" : ownerResolver.apply(id);
            Integer existing = stationIndexes.get(id);
            if (existing == null) {
                stationIndexes.put(id, next.size());
                next.add(new StationEntry(id, owner));
                added++;
                continue;
            }
            if (owner.isBlank()) continue;
            StationEntry station = (StationEntry) next.get(existing);
            if (station.managedBy().isBlank()) next.set(existing, new StationEntry(id, owner));
        }
        for (String id : discovered) {
            if (id == null || id.isBlank()) continue;
            String normalized = id.trim();
            String owner = ownerResolver == null ? "" : ownerResolver.apply(normalized);
            if (removedStations.contains(normalized)
                    || !owner.isBlank() && !active.contains(owner)) continue;
            Integer existing = stationIndexes.get(normalized);
            if (existing == null) {
                stationIndexes.put(normalized, next.size());
                next.add(new StationEntry(normalized, owner));
                added++;
                continue;
            }
            if (owner.isBlank()) continue;
            StationEntry station = (StationEntry) next.get(existing);
            if (station.managedBy().isBlank()) {
                next.set(existing, new StationEntry(normalized, owner));
            }
        }

        boolean changed = added > 0 || removed > 0 || !next.equals(this.entries);
        if (changed) {
            this.entries = List.copyOf(next);
            this.save();
        }
        return new Reconciliation(added, removed);
    }

    private synchronized int sync(
            Collection<String> discovered,
            Collection<dev.che1s.craftenginerecipe.integration.extension.ExtensionManager.ManagedWorkstationPreset> presets,
            Function<String, String> ownerResolver) {
        LinkedHashSet<String> stations = new LinkedHashSet<>();
        for (Entry entry : this.entries) {
            if (entry instanceof StationEntry station) stations.add(station.id());
        }
        List<Entry> next = new ArrayList<>(this.entries);
        int added = 0;
        for (var preset : presets) {
            if (preset.stationId() == null || preset.stationId().isBlank()
                    || !stations.add(preset.stationId())) continue;
            next.add(new StationEntry(preset.stationId(), ownerResolver.apply(preset.stationId())));
            added++;
        }
        for (String id : discovered) {
            if (id == null || id.isBlank() || !stations.add(id.trim())) continue;
            String normalized = id.trim();
            next.add(new StationEntry(normalized, ownerResolver.apply(normalized)));
            added++;
        }
        if (added > 0) {
            this.entries = List.copyOf(next);
            this.save();
        }
        return added;
    }

    public List<RecipeWorkstation> sort(Collection<RecipeWorkstation> stations) {
        LinkedHashMap<String, RecipeWorkstation> remaining = new LinkedHashMap<>();
        for (RecipeWorkstation station : stations) {
            remaining.putIfAbsent(station.id(), station);
        }
        List<RecipeWorkstation> result = new ArrayList<>(remaining.size());
        for (Entry entry : this.entries) {
            if (!(entry instanceof StationEntry station)) continue;
            RecipeWorkstation definition = remaining.remove(station.id());
            if (definition != null) result.add(definition);
        }
        result.addAll(remaining.values());
        return List.copyOf(result);
    }

    public List<Entry> entries() {
        return this.entries;
    }

    /** 调整 workstations.yml 中的合成器或按钮顺序。 */
    public synchronized boolean moveEntry(int index, int offset) {
        if (index < 0 || index >= this.entries.size() || offset == 0) return false;
        int target = index + offset;
        if (target < 0 || target >= this.entries.size()) return false;
        List<Entry> next = new ArrayList<>(this.entries);
        Entry entry = next.remove(index);
        next.add(target, entry);
        this.entries = List.copyOf(next);
        return this.save();
    }

    /** 更新 workstations.yml 中的自定义按钮。 */
    public synchronized boolean updateButton(int index, CategoryNamespaces.ButtonEntry button) {
        if (button == null || index < 0 || index >= this.entries.size()
                || !(this.entries.get(index) instanceof ButtonEntry)) return false;
        List<Entry> next = new ArrayList<>(this.entries);
        next.set(index, new ButtonEntry(button));
        this.entries = List.copyOf(next);
        return this.save();
    }

    public synchronized boolean moveEntry(int index, int offset, Entry expected) {
        return expected != null && index >= 0 && index < this.entries.size()
                && this.entries.get(index) == expected && this.moveEntry(index, offset);
    }

    public synchronized boolean updateButton(int index, CategoryNamespaces.ButtonEntry button,
                                             CategoryNamespaces.ButtonEntry expected) {
        return expected != null && index >= 0 && index < this.entries.size()
                && this.entries.get(index) instanceof ButtonEntry current && current.button() == expected
                && this.updateButton(index, button);
    }

    public CompletableFuture<Void> pendingWrites() {
        return this.pendingWrite;
    }

    public boolean usesLegacyFile() {
        return !this.file.equals(this.targetFile);
    }

    private boolean save() {
        List<Entry> snapshot = this.entries;
        this.pendingWrite = this.persistence.write(this.targetFile, () -> yaml(snapshot));
        this.file = this.targetFile;
        return !this.pendingWrite.isCompletedExceptionally();
    }

    private static YamlConfiguration yaml(List<Entry> snapshot) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().header(HEADER);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Entry entry : snapshot) {
            if (entry instanceof StationEntry station) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("id", station.id());
                if (!station.managedBy().isBlank()) {
                    map.put("cer-managed-by", station.managedBy());
                }
                list.add(map);
            } else if (entry instanceof ButtonEntry button) {
                list.add(CategoryNamespaces.buttonMap(button.button()));
            }
        }
        yaml.set("entries", list);
        return yaml;
    }

    private static List<Entry> deduplicateStations(List<Entry> input) {
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<Entry> result = new ArrayList<>(input.size());
        for (Entry entry : input) {
            if (entry instanceof StationEntry station) {
                if (!seen.add(station.id())) continue;
            }
            result.add(entry);
        }
        return List.copyOf(result);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    public sealed interface Entry permits StationEntry, ButtonEntry {
    }

    public record StationEntry(String id, String managedBy) implements Entry {
        public StationEntry {
            managedBy = managedBy == null ? "" : managedBy.trim();
        }

        public StationEntry(String id) {
            this(id, "");
        }
    }

    public record ButtonEntry(CategoryNamespaces.ButtonEntry button) implements Entry {
    }

    public record Reconciliation(int added, int removed) {
    }

}
