package dev.che1s.craftenginerecipe.config;

import dev.che1s.craftenginerecipe.category.LocalizedCategoryText;
import dev.che1s.craftenginerecipe.integration.extension.ExtensionManager;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** 管理员显式设置的位置优先于扩展预设的目录。 */
public final class NavigationFolders {
    public enum Kind { CATEGORY, WORKSTATION }
    private record Target(Kind kind, String id) {}
    public record FolderPresentation(String icon, LocalizedCategoryText name, LocalizedCategoryText lore) {}
    private record Relocation(Kind kind, String from, String to) {
        String apply(Kind type, String path) {
            if (kind != type || !(path.equals(from) || path.startsWith(from + "/"))) return path;
            return to + path.substring(from.length());
        }
    }
    private record State(Map<Target, String> overrides, List<Relocation> moves) {}

    private final Path directory;
    private final NavigationPersistence writes;
    private final ExtensionManager extensions;
    private final Logger logger;
    private volatile State state = new State(Map.of(), List.of());
    private volatile Map<Target, FolderPresentation> presentations = Map.of();
    private State committed = this.state;
    private volatile long revision;

    public NavigationFolders(Path directory, NavigationPersistence writes, ExtensionManager extensions, Logger logger) {
        this.directory = directory;
        this.writes = writes;
        this.extensions = extensions;
        this.logger = logger;
    }

    private Path file(Kind kind) {
        return this.directory.resolve("navigation/" + configKey(kind) + ".yml");
    }

    public synchronized void load() {
        State loaded = this.committed;
        Map<Target, FolderPresentation> loadedPresentations = new LinkedHashMap<>();
        for (Kind kind : Kind.values()) {
            Path source = this.file(kind);
            try {
                YamlConfiguration yaml = NavigationPersistence.readYaml(source);
                State layout = readLayout(yaml, kind);
                loaded = replaceKind(loaded, layout, kind);
                NavigationTree.folderProperties(yaml).forEach((path, row) -> {
                    String icon = text(row.get("icon"));
                    var name = LocalizedCategoryText.text(row.get("name"));
                    var lore = LocalizedCategoryText.lines(row.get("lore"));
                    if (!icon.isEmpty() || !name.isBlank() || !lore.isBlank()) {
                        loadedPresentations.put(new Target(kind, path), new FolderPresentation(icon, name, lore));
                    }
                });
            } catch (IOException | InvalidConfigurationException error) {
                this.logger.warning("Cannot load folders from " + source.getFileName() + ": " + error.getMessage());
            }
        }
        this.committed = this.state = loaded;
        this.presentations = Map.copyOf(loadedPresentations);
        this.revision++;
    }

    private static State replaceKind(State state, State replacement, Kind kind) {
        Map<Target, String> overrides = new LinkedHashMap<>(state.overrides());
        overrides.keySet().removeIf(target -> target.kind() == kind);
        replacement.overrides().forEach((target, folder) -> {
            if (target.kind() == kind) overrides.put(target, folder);
        });
        List<Relocation> moves = new ArrayList<>(state.moves());
        moves.removeIf(move -> move.kind() == kind);
        replacement.moves().stream().filter(move -> move.kind() == kind).forEach(moves::add);
        return new State(Map.copyOf(overrides), List.copyOf(moves));
    }

    public String folder(Kind kind, String id) {
        State snapshot = this.state;
        String explicit = snapshot.overrides().get(new Target(kind, id));
        if (explicit != null) return explicit;
        id = fallbackId(kind, id);
        explicit = snapshot.overrides().get(new Target(kind, id));
        if (explicit != null) return explicit;
        return relocated(snapshot, kind, this.defaultFolder(kind, id));
    }

    /** Anonymous buttons follow folder moves made since their configuration was loaded. */
    public record Placement(String path, long appliedMoves) {
        public static final Placement ROOT = new Placement("", 0);
    }

    private static String resolvePlacement(List<Relocation> moves, Kind kind, Placement placement) {
        String path = placement.path();
        long seen = 0;
        for (Relocation move : moves) {
            if (move.kind() == kind && seen++ >= placement.appliedMoves()) path = move.apply(kind, path);
        }
        return path;
    }

    public String folder(Kind kind, Placement placement) {
        return resolvePlacement(this.state.moves(), kind, placement);
    }

    private static String fallbackId(Kind kind, String id) {
        if (kind == Kind.WORKSTATION) return dev.che1s.craftenginerecipe.api.CerAddress.localStationId(id);
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(0, colon);
    }

    private String defaultFolder(Kind kind, String id) {
        if (kind == Kind.WORKSTATION) {
            id = dev.che1s.craftenginerecipe.api.CerAddress.localStationId(id);
            if (id.startsWith("minecraft:")) return "minecraft";
        } else if (id.equals("minecraft")) {
            return "";
        }
        String suggested = this.extensions == null ? ""
                : normalize(this.extensions.suggestedFolder(kind == Kind.WORKSTATION, id));
        if (!suggested.isEmpty()) return suggested;
        return kind == Kind.WORKSTATION ? "other" : "";
    }

    private static String relocated(State snapshot, Kind kind, String path) {
        for (Relocation relocation : snapshot.moves()) path = relocation.apply(kind, path);
        return path;
    }

    public String label(Kind kind, String path, dev.che1s.craftenginerecipe.i18n.LanguageManager.Localized language) {
        FolderPresentation presentation = this.presentations.get(new Target(kind, path));
        if (presentation != null && !presentation.name().isBlank()) {
            return presentation.name().resolve(language);
        }
        String segment = path.substring(path.lastIndexOf('/') + 1);
        var presetName = kind == Kind.WORKSTATION && this.extensions != null
                ? this.extensions.workstationFolderName(segment) : LocalizedCategoryText.emptyText();
        if (!presetName.isBlank()) return presetName.resolve(language);
        String name = segment.equals("minecraft") ? language.text("ui.folders.vanilla")
                : this.extensions.displayName(segment, language.locale());
        return kind == Kind.WORKSTATION ? language.text("ui.folders.stations", "name", name) : name;
    }

    public String icon(Kind kind, String path) {
        FolderPresentation presentation = this.presentations.get(new Target(kind, path));
        return presentation == null ? "" : presentation.icon();
    }

    public List<String> lore(Kind kind, String path,
                             dev.che1s.craftenginerecipe.i18n.LanguageManager.Localized language) {
        FolderPresentation presentation = this.presentations.get(new Target(kind, path));
        if (presentation != null && !presentation.lore().isBlank()) return presentation.lore().resolveLines(language);
        if (kind == Kind.WORKSTATION && this.extensions != null) {
            return this.extensions.workstationFolderLore(path.substring(path.lastIndexOf('/') + 1))
                    .resolveLines(language);
        }
        return List.of();
    }

    public List<String> categoryFolderIcons(String path) {
        return this.extensions.categoryIcons(id -> {
            String folder = this.folder(Kind.CATEGORY, id);
            return folder.equals(path) || folder.startsWith(path + "/");
        });
    }

    public List<String> workstationFolderIcons(String path) {
        State snapshot = this.state;
        var icons = this.extensions.workstationFolderIcons(preset ->
                path.equals(relocated(snapshot, Kind.WORKSTATION, normalize(preset))));
        if (icons.isEmpty() && path.equals(relocated(snapshot, Kind.WORKSTATION, "minecraft"))) {
            return List.of("minecraft:crafting_table");
        }
        return icons;
    }

    public long revision() {
        return this.revision;
    }

    public synchronized CompletableFuture<Void> move(Kind kind, String id, String expected, String folder, long expectedRevision) {
        if (this.revision != expectedRevision) {
            return CompletableFuture.failedFuture(new IllegalStateException("Folder tree changed while editing"));
        }
        return this.move(kind, id, expected, folder);
    }

    public synchronized CompletableFuture<Void> move(Kind kind, String id, String expected, String folder) {
        if (!this.folder(kind, id).equals(expected)) {
            return CompletableFuture.failedFuture(new IllegalStateException("Folder changed while editing"));
        }
        Map<Target, String> updated = new LinkedHashMap<>(this.state.overrides());
        updated.put(new Target(kind, id), normalize(folder));
        return this.save(kind, new State(Map.copyOf(updated), this.state.moves()));
    }

    public synchronized CompletableFuture<Void> moveFolder(Kind kind, String source, String parent, long expectedRevision) {
        String destination = normalize(parent);
        if (expectedRevision != this.revision || source.isEmpty() || destination.equals(source)
                || destination.startsWith(source + "/")) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid or stale destination folder"));
        }
        if (destination.equals(parent(source))) return CompletableFuture.completedFuture(null);
        String name = source.substring(source.lastIndexOf('/') + 1);
        var move = new Relocation(kind, source, destination.isEmpty() ? name : destination + "/" + name);
        var moves = new ArrayList<>(this.state.moves());
        moves.add(move);
        Map<Target, String> updated = new LinkedHashMap<>();
        this.state.overrides().forEach((target, path) -> updated.put(target, move.apply(target.kind(), path)));
        return this.save(kind, new State(Map.copyOf(updated), List.copyOf(moves)));
    }

    private CompletableFuture<Void> save(Kind kind, State next) {
        this.state = next;
        this.revision++;
        return this.writes.update(this.file(kind), yaml -> {
            State stored = readLayout(yaml, kind);
            Map<Target, String> folders = new LinkedHashMap<>(stored.overrides());
            // 新发现的条目可能在目录菜单打开之后才由条目写入补齐。
            List<Relocation> moves = next.moves().stream().filter(move -> move.kind() == kind).toList();
            int from = stored.moves().size();
            List<Relocation> added = List.of();
            if (from <= moves.size() && moves.subList(0, from).equals(stored.moves())) {
                added = moves.subList(from, moves.size());
                for (Relocation move : added) {
                    folders.replaceAll((target, path) -> move.apply(kind, path));
                }
            }
            folders.putAll(next.overrides());
            List<String[]> propertyMoves = added.stream()
                    .map(move -> new String[]{move.from(), move.to()}).toList();
            var properties = NavigationTree.relocateProperties(NavigationTree.folderProperties(yaml), propertyMoves);
            writeLayout(yaml, new State(folders, moves), kind, Map.of(), added, List.of(), properties);
            return yaml;
        }).whenComplete((ignored, failure) -> {
            synchronized (this) {
                if (failure == null) {
                    this.committed = replaceKind(this.committed, next, kind);
                    this.reloadPresentation(kind);
                } else if (sameKind(this.state, next, kind)) {
                    this.state = replaceKind(this.state, this.committed, kind);
                    this.revision++;
                }
            }
        });
    }

    private static boolean sameKind(State left, State right, Kind kind) {
        State empty = new State(Map.of(), List.of());
        return replaceKind(empty, left, kind).equals(replaceKind(empty, right, kind));
    }

    public CompletableFuture<Void> writeEntries(Kind kind, List<String> ids, Supplier<YamlConfiguration> snapshot) {
        return this.writeEntries(kind, ids, ignored -> snapshot.get());
    }

    /** 写入条目和顺序时，从同一写入队列中保留已有的目录编辑。 */
    public CompletableFuture<Void> writeEntries(Kind kind, List<String> ids,
                                                Function<Function<Placement, String>, YamlConfiguration> snapshot) {
        Map<String, String> defaults = new LinkedHashMap<>();
        for (String id : ids) defaults.put(id, this.defaultFolder(kind, id));
        return this.writes.update(this.file(kind), current -> {
            State layout = readLayout(current, kind);
            YamlConfiguration entries = snapshot.apply(placement -> resolvePlacement(layout.moves(), kind, placement));
            var emptyFolders = NavigationTree.read(current).stream()
                    .filter(leaf -> leaf.value() == null).map(NavigationTree.Leaf::folder).toList();
            writeLayout(entries, layout, kind, defaults, List.of(), emptyFolders,
                    NavigationTree.folderProperties(current));
            return entries;
        });
    }

    private synchronized void reloadPresentation(Kind kind) {
        try {
            var yaml = NavigationPersistence.readYaml(this.file(kind));
            Map<Target, FolderPresentation> updated = new LinkedHashMap<>(this.presentations);
            updated.keySet().removeIf(target -> target.kind() == kind);
            NavigationTree.folderProperties(yaml).forEach((path, row) -> {
                String icon = text(row.get("icon"));
                var name = LocalizedCategoryText.text(row.get("name"));
                var lore = LocalizedCategoryText.lines(row.get("lore"));
                if (!icon.isEmpty() || !name.isBlank() || !lore.isBlank()) {
                    updated.put(new Target(kind, path), new FolderPresentation(icon, name, lore));
                }
            });
            this.presentations = Map.copyOf(updated);
        } catch (IOException | InvalidConfigurationException error) {
            this.logger.warning("Cannot reload folder presentation from " + this.file(kind).getFileName()
                    + ": " + error.getMessage());
        }
    }

    private static State readLayout(YamlConfiguration yaml, Kind kind) {
        Map<Target, String> overrides = readOverrides(yaml.getList("folder-overrides"), kind);
        for (var leaf : NavigationTree.read(yaml)) {
            if (leaf.folder() != null && leaf.value() instanceof Map<?, ?> row
                    && !row.containsKey("display") && row.get("id") instanceof String id) {
                overrides.put(new Target(kind, id), leaf.folder());
            }
        }
        return new State(overrides, readMoves(yaml, "folder-moves", kind));
    }

    private static Map<Target, String> readOverrides(List<?> rows, Kind kind) {
        Map<Target, String> overrides = new LinkedHashMap<>();
        if (rows == null) return overrides;
        for (var row : rows) {
            if (row instanceof Map<?, ?> entry && !entry.containsKey("display")
                    && entry.get("id") instanceof String id && entry.get("folder") instanceof String folder) {
                overrides.put(new Target(kind, id), normalize(folder));
            }
        }
        return overrides;
    }

    private static List<Relocation> readMoves(YamlConfiguration yaml, String key, Kind kind) {
        List<Relocation> moves = new ArrayList<>();
        for (var entry : yaml.getMapList(key)) {
            if (entry.get("from") instanceof String from && entry.get("to") instanceof String to
                    && !normalize(from).isEmpty() && !normalize(to).isEmpty()) {
                moves.add(new Relocation(kind, normalize(from), normalize(to)));
            }
        }
        return moves;
    }

    private static void writeLayout(YamlConfiguration yaml, State layout, Kind kind, Map<String, String> defaults,
                                    List<Relocation> addedMoves, List<String> emptyFolders,
                                    Map<String, Map<String, Object>> folderProperties) {
        Map<Target, String> remaining = new LinkedHashMap<>(layout.overrides());
        if (yaml.isList("tree")) {
            NavigationTree tree = new NavigationTree(folderProperties);
            for (var leaf : NavigationTree.read(yaml)) {
                Object value = leaf.value();
                String path = leaf.folder() == null ? "" : leaf.folder();
                for (Relocation move : addedMoves) path = move.apply(kind, path);
                if (value instanceof Map<?, ?> row) {
                    if (!row.containsKey("display") && row.get("id") instanceof String id) {
                        Target target = new Target(kind, id);
                        remaining.remove(target);
                        path = layout.overrides().get(target);
                        if (path == null) path = layout.overrides().get(new Target(kind, fallbackId(kind, id)));
                        if (path == null) path = relocated(layout, kind, defaults.getOrDefault(id, ""));
                    }
                    if (row.containsKey("folder")) {
                        var copy = new LinkedHashMap<>(row);
                        copy.remove("folder");
                        value = copy;
                    }
                }
                tree.add(path, value);
            }
            for (String empty : emptyFolders) tree.add(empty, null);
            tree.write(yaml);
        }
        var overrides = remaining.entrySet().stream().filter(entry -> entry.getKey().kind() == kind)
                .map(entry -> Map.of("id", entry.getKey().id(), "folder", entry.getValue())).toList();
        var moves = layout.moves().stream().filter(move -> move.kind() == kind)
                .map(move -> Map.of("from", move.from(), "to", move.to())).toList();
        yaml.set("folder-overrides", overrides.isEmpty() ? null : overrides);
        yaml.set("folder-moves", moves.isEmpty() ? null : moves);
    }

    private static String configKey(Kind kind) {
        return kind == Kind.CATEGORY ? "categories" : "workstations";
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    public static String normalize(String path) {
        if (path == null) return "";
        return String.join("/", java.util.Arrays.stream(path.split("/")).map(String::strip)
                .filter(part -> !part.isEmpty()).toList());
    }

    public static String parent(String path) {
        int separator = path.lastIndexOf('/');
        return separator < 0 ? "" : path.substring(0, separator);
    }

    /** 按原有顺序显示当前层级中通过可见性检查的叶节点。 */
    public static <T> List<T> children(String parent, List<T> leaves, Function<T, String> folderOf,
                                       Function<String, T> folderEntry) {
        String prefix = parent.isEmpty() ? "" : parent + "/";
        List<T> children = new ArrayList<>();
        var seen = new HashSet<String>();
        for (T leaf : leaves) {
            String folder = folderOf.apply(leaf);
            if (folder.equals(parent)) children.add(leaf);
            else if (folder.startsWith(prefix)) {
                int separator = folder.indexOf('/', prefix.length());
                String child = separator < 0 ? folder : folder.substring(0, separator);
                if (seen.add(child)) children.add(folderEntry.apply(child));
            }
        }
        return children;
    }
}
