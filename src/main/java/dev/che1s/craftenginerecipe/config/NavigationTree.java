package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.file.YamlConfiguration;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Ordered YAML folders and leaves. Folder paths are derived for runtime operations. */
public final class NavigationTree {
    public record Leaf(Object value, String folder) {
        public NavigationFolders.Placement placement(int moves) {
            return folder == null || folder.isEmpty() ? new NavigationFolders.Placement("", moves)
                    : new NavigationFolders.Placement(folder, moves);
        }
    }
    private final List<Object> children = new ArrayList<>();
    private final Map<String, NavigationTree> folders = new LinkedHashMap<>();
    private final Map<String, Map<String, Object>> folderProperties;
    private final String path;

    public NavigationTree() {
        this(Map.of());
    }

    public NavigationTree(Map<String, Map<String, Object>> folderProperties) {
        this(folderProperties, "");
    }

    private NavigationTree(Map<String, Map<String, Object>> folderProperties, String path) {
        this.folderProperties = folderProperties;
        this.path = path;
    }

    public static List<Leaf> read(YamlConfiguration yaml) {
        List<Leaf> result = new ArrayList<>();
        readChildren(yaml.getList("tree", List.of()), "", result);
        return result;
    }

    private static void readChildren(List<?> entries, String path, List<Leaf> result) {
        for (Object entry : entries) {
            if (entry instanceof Map<?, ?> row && row.get("folder") instanceof String name
                    && row.get("children") instanceof List<?> children) {
                String childPath = NavigationFolders.normalize(path + "/" + name);
                if (children.isEmpty()) result.add(new Leaf(null, childPath));
                else readChildren(children, childPath, result);
            } else {
                result.add(new Leaf(entry, path));
            }
        }
    }

    public static Map<String, Map<String, Object>> folderProperties(YamlConfiguration yaml) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        readFolderProperties(yaml.getList("tree"), "", result);
        return result;
    }

    public static Map<String, Map<String, Object>> relocateProperties(
            Map<String, Map<String, Object>> properties, List<String[]> moves) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        properties.forEach((path, value) -> {
            String destination = path;
            for (String[] move : moves) {
                if (destination.equals(move[0]) || destination.startsWith(move[0] + "/")) {
                    destination = move[1] + destination.substring(move[0].length());
                }
            }
            result.put(destination, value);
        });
        return result;
    }

    private static void readFolderProperties(List<?> entries, String parent,
                                             Map<String, Map<String, Object>> result) {
        if (entries == null) return;
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> row) || !(row.get("folder") instanceof String name)
                    || !(row.get("children") instanceof List<?> children)) continue;
            String path = NavigationFolders.normalize(parent + "/" + name);
            Map<String, Object> properties = new LinkedHashMap<>();
            row.forEach((key, value) -> {
                if (!"children".equals(key)) properties.put(String.valueOf(key), value);
            });
            result.put(path, properties);
            readFolderProperties(children, path, result);
        }
    }

    /** Wrap an anonymous button in its parent folders before merging it with the ordered entries. */
    public static Map<String, Object> branch(String path, Map<String, Object> entry) {
        if (path.isEmpty()) return entry;
        String[] parts = path.split("/");
        for (int i = parts.length - 1; i >= 0; i--) entry = folderNode(parts[i], List.of(entry));
        return entry;
    }

    private static Map<String, Object> folderNode(String name, List<?> children) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("folder", name);
        row.put("children", children);
        return row;
    }

    public void add(String path, Object entry) {
        NavigationTree target = this;
        if (path != null && !path.isEmpty()) {
            for (String part : path.split("/")) target = target.child(part);
        }
        if (entry != null) target.children.add(entry);
    }

    private NavigationTree child(String name) {
        return this.folders.computeIfAbsent(name, key -> {
            String childPath = this.path.isEmpty() ? key : this.path + "/" + key;
            NavigationTree child = new NavigationTree(this.folderProperties, childPath);
            Map<String, Object> row = new LinkedHashMap<>(this.folderProperties.getOrDefault(childPath, Map.of()));
            row.put("folder", key);
            row.put("children", child.children);
            this.children.add(row);
            return child;
        });
    }

    public void write(YamlConfiguration yaml) {
        yaml.set("tree", this.children);
    }
}
