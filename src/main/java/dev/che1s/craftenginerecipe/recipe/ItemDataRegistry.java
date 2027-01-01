package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.TreeSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;

/** 按来源保存当前配方索引中的实际物品数据，并保留各 ID 对同一物品的映射。 */
final class ItemDataRegistry {
    private ItemDataRegistry() {}

    static void persist(Path itemDirectory, List<ExternalRecipeSnapshot.ItemDataRecord> records) throws IOException {
        persist(itemDirectory, records, () -> true);
    }

    static synchronized void persist(Path itemDirectory, List<ExternalRecipeSnapshot.ItemDataRecord> records,
                                     BooleanSupplier current) throws IOException {
        if (!current.getAsBoolean()) return;
        Path root = itemDirectory.toAbsolutePath().normalize();
        Map<Path, byte[]> desired = documents(root, records);
        requireDirectory(root);
        Set<Path> managed = managedFiles(root);
        Map<Path, byte[]> previous = new LinkedHashMap<>();
        Map<Path, byte[]> changes = new LinkedHashMap<>();
        for (var entry : desired.entrySet()) {
            Path file = entry.getKey();
            requireDirectory(file.getParent());
            if (Files.exists(file, LinkOption.NOFOLLOW_LINKS) && !managed.contains(file)) {
                throw new IOException("Refusing to replace an unrecognized item data file: " + file);
            }
            byte[] old = managed.contains(file) ? Files.readAllBytes(file) : null;
            if (!java.util.Arrays.equals(old, entry.getValue())) {
                previous.put(file, old);
                changes.put(file, entry.getValue());
            }
        }
        for (Path file : managed) {
            if (!desired.containsKey(file)) previous.put(file, Files.readAllBytes(file));
        }
        if (previous.isEmpty()) return;

        Path staging = Files.createTempDirectory(root.getParent(), ".item-data-");
        try {
            for (var entry : changes.entrySet()) {
                Path staged = staging.resolve(root.relativize(entry.getKey()));
                Files.createDirectories(staged.getParent());
                Files.write(staged, entry.getValue());
            }
            if (!current.getAsBoolean()) return;
            try {
                for (Path file : changes.keySet()) move(staging.resolve(root.relativize(file)), file);
                for (Path file : previous.keySet()) {
                    if (!desired.containsKey(file)) Files.delete(file);
                }
            } catch (IOException | RuntimeException error) {
                restore(previous, error);
                throw error;
            }
            for (Path file : previous.keySet()) {
                if (!desired.containsKey(file)) {
                    try { Files.delete(file.getParent()); }
                    catch (DirectoryNotEmptyException ignored) { }
                }
            }
        } finally {
            try (var paths = Files.walk(staging)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static Map<Path, byte[]> documents(Path root,
                                              List<ExternalRecipeSnapshot.ItemDataRecord> records) throws IOException {
        Map<String, Map<String, Map<String, Object>>> bySource = new TreeMap<>();
        for (var record : records) {
            String source = record.source();
            if (source == null || !source.matches("[a-z0-9_.-]+") || source.equals(".") || source.equals("..")) {
                throw new IOException("Invalid item source: " + source);
            }
            String address = CerItemId.format(RecipeItem.of(record.provider(), record.id()));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("provider", record.provider());
            row.put("id", record.id());
            row.put("cer-id", address);
            row.put("canonical-id", record.canonicalId());
            row.put("fingerprint", record.fingerprint());
            row.put("data", record.data());
            var sourceItems = bySource.computeIfAbsent(source, ignored -> new TreeMap<>());
            Map<String, Object> previous = sourceItems.putIfAbsent(address, row);
            if (previous != null && !previous.equals(row)) {
                throw new IOException("Conflicting item data for " + address + " in " + source);
            }
        }
        Map<Path, byte[]> result = new LinkedHashMap<>();
        for (var source : bySource.entrySet()) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("schema", 2);
            yaml.set("source", source.getKey());
            yaml.set("items", List.copyOf(source.getValue().values()));
            result.put(root.resolve(source.getKey()).resolve("items.yml"),
                    yaml.saveToString().getBytes(StandardCharsets.UTF_8));
        }
        return result;
    }

    private static Set<Path> managedFiles(Path root) throws IOException {
        Set<Path> result = new TreeSet<>();
        try (var directories = Files.list(root)) {
            for (Path directory : directories.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)).toList()) {
                Path file = directory.resolve("items.yml");
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                YamlConfiguration yaml = new YamlConfiguration();
                try { yaml.load(file.toFile()); }
                catch (InvalidConfigurationException error) { throw new IOException("Could not read " + file, error); }
                int schema = yaml.getInt("schema");
                if (schema == 2 && yaml.isList("items")) result.add(file);
            }
        }
        return result;
    }

    private static void requireDirectory(Path directory) throws IOException {
        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)
                && !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Item data directory is not a regular directory: " + directory);
        }
        Files.createDirectories(directory);
    }

    private static void restore(Map<Path, byte[]> previous, Exception original) {
        for (var entry : previous.entrySet()) {
            try {
                if (entry.getValue() == null) Files.deleteIfExists(entry.getKey());
                else {
                    requireDirectory(entry.getKey().getParent());
                    Files.write(entry.getKey(), entry.getValue());
                }
            } catch (IOException failure) { original.addSuppressed(failure); }
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException ignored) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
