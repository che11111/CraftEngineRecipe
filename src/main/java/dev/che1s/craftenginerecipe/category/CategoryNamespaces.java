package dev.che1s.craftenginerecipe.category;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.config.NavigationFolders;
import dev.che1s.craftenginerecipe.config.NavigationTree;
import dev.che1s.craftenginerecipe.config.NavigationPersistence;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * 管理分类命名空间的可见性、排序数据文件（categories.yml），以及菜单中的自定义按钮。
 *
 * <p>文件的 {@code tree} 是一棵有序目录树，每项既可以是命名空间（{@code id} + {@code visibility} + {@code permission}），
 * 也可以是自定义按钮（{@code display} + {@code actions}），它们可以自由混排，列表顺序即菜单显示顺序。</p>
 *
 * <p>自定义按钮支持以下 action（以字符串列表形式写在 actions 下，键为点击类型：all/left/right/shift_left/shift_right/middle）：</p>
 * <ul>
 *   <li>{@code sound: <声音>-<音量>-<音调>} —— 播放声音（音量、音调可省略）</li>
 *   <li>{@code close} —— 关闭菜单</li>
 *   <li>{@code delay: <秒>}（或 {@code delay: <tick>t}）—— 延时后执行后续动作</li>
 *   <li>{@code console: <指令>} —— 以控制台身份执行</li>
 *   <li>{@code command: / player: <指令>} —— 以玩家身份执行</li>
 *   <li>{@code op: <指令>} —— 以临时 OP 身份执行</li>
 * </ul>
 */
public final class CategoryNamespaces {
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern FULL_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern ID_PATH = Pattern.compile("[a-z0-9_./-]+");

    public enum Visibility {
        ADMIN,
        PLAYER,
        PERMISSION
    }

    public sealed interface Entry {
    }

    public record NamespaceEntry(
            String id,
            Visibility visibility,
            String permission,
            boolean categoryEntry,
            LocalizedCategoryText iconName,
            LocalizedCategoryText itemLore,
            LocalizedCategoryText iconLore,
            LocalizedCategoryText subIconLore,
            boolean sortByNamespace,
            boolean hideItemsWithoutRecipes,
            Map<String, Set<String>> hiddenItems,
            Set<String> hiddenCategories,
            boolean hiddenRulesAffectWorkstations,
            boolean hideInaccessible,
            String managedBy) implements Entry {
        public NamespaceEntry {
            iconName = iconName == null ? LocalizedCategoryText.emptyText() : iconName;
            itemLore = itemLore == null ? LocalizedCategoryText.emptyLines() : itemLore;
            iconLore = iconLore == null ? LocalizedCategoryText.emptyLines() : iconLore;
            subIconLore = subIconLore == null ? LocalizedCategoryText.emptyLines() : subIconLore;
            Map<String, Set<String>> rules = new LinkedHashMap<>();
            hiddenItems.forEach((category, items) ->
                    rules.put(category, Collections.unmodifiableSet(new LinkedHashSet<>(items))));
            hiddenItems = Collections.unmodifiableMap(rules);
            hiddenCategories = Collections.unmodifiableSet(new LinkedHashSet<>(hiddenCategories));
            managedBy = managedBy == null ? "" : managedBy.trim();
        }

        public NamespaceEntry(String id, Visibility visibility, String permission, boolean categoryEntry,
                              String iconName, List<String> itemLore, List<String> iconLore,
                              List<String> subIconLore, boolean sortByNamespace,
                              boolean hideItemsWithoutRecipes, Map<String, Set<String>> hiddenItems,
                              Set<String> hiddenCategories, boolean hiddenRulesAffectWorkstations,
                              boolean hideInaccessible) {
            this(id, visibility, permission, categoryEntry, LocalizedCategoryText.text(iconName),
                    LocalizedCategoryText.lines(itemLore), LocalizedCategoryText.lines(iconLore),
                    LocalizedCategoryText.lines(subIconLore), sortByNamespace,
                    hideItemsWithoutRecipes, hiddenItems, hiddenCategories,
                    hiddenRulesAffectWorkstations, hideInaccessible, "");
        }

        public NamespaceEntry(String id, Visibility visibility, String permission, boolean categoryEntry,
                              LocalizedCategoryText iconName, LocalizedCategoryText itemLore,
                              LocalizedCategoryText iconLore, LocalizedCategoryText subIconLore,
                              boolean sortByNamespace, boolean hideItemsWithoutRecipes,
                              Map<String, Set<String>> hiddenItems, Set<String> hiddenCategories,
                              boolean hiddenRulesAffectWorkstations, boolean hideInaccessible) {
            this(id, visibility, permission, categoryEntry, iconName, itemLore, iconLore,
                    subIconLore, sortByNamespace, hideItemsWithoutRecipes, hiddenItems,
                    hiddenCategories, hiddenRulesAffectWorkstations, hideInaccessible, "");
        }

        public NamespaceEntry withManagedBy(String sourceJar) {
            return new NamespaceEntry(id, visibility, permission, categoryEntry, iconName,
                    itemLore, iconLore, subIconLore, sortByNamespace, hideItemsWithoutRecipes,
                    hiddenItems, hiddenCategories, hiddenRulesAffectWorkstations,
                    hideInaccessible, sourceJar);
        }
    }

    public record ButtonEntry(ButtonDisplay display, Map<String, List<String>> actions, Visibility visibility,
                              String permission, boolean hideInaccessible, NavigationFolders.Placement placement) implements Entry {
        public ButtonEntry(ButtonDisplay display, Map<String, List<String>> actions, Visibility visibility,
                           String permission, boolean hideInaccessible) {
            this(display, actions, visibility, permission, hideInaccessible, NavigationFolders.Placement.ROOT);
        }

        public ButtonEntry withPlacement(NavigationFolders.Placement folder) {
            return new ButtonEntry(display, actions, visibility, permission, hideInaccessible, folder);
        }

        public ButtonEntry {
            Map<String, List<String>> copied = new LinkedHashMap<>();
            actions.forEach((click, lines) -> copied.put(click, immutableList(lines)));
            actions = Collections.unmodifiableMap(copied);
        }

        public List<String> actionsFor(ClickType clickType) {
            if (clickType == null) {
                return this.actions.getOrDefault("all", List.of());
            }
            String key = clickType.name().toLowerCase(Locale.ROOT);
            List<String> list = this.actions.get(key);
            if (list == null) {
                list = this.actions.get("all");
            }
            return list == null ? List.of() : list;
        }
    }

    public record ButtonDisplay(String material, LocalizedCategoryText name, LocalizedCategoryText lore) {
        public ButtonDisplay {
            name = name == null ? LocalizedCategoryText.emptyText() : name;
            lore = lore == null ? LocalizedCategoryText.emptyLines() : lore;
        }

        public ButtonDisplay(String material, String name, List<String> lore) {
            this(material, LocalizedCategoryText.text(name), LocalizedCategoryText.lines(lore));
        }
    }

    private static <T> List<T> immutableList(List<T> values) {
        // 保持顺序及 null 动作项与现有动作执行器兼容。
        return Collections.unmodifiableList(new ArrayList<>(values));
    }

    private final LanguageManager language;
    private final Logger logger;
    private final NavigationPersistence persistence;
    private final NavigationFolders folders;
    private CompletableFuture<Void> categoriesWrite = CompletableFuture.completedFuture(null);
    private CompletableFuture<Void> extraWrite = CompletableFuture.completedFuture(null);
    private final File file;
    private final File extraFile;
    private final Map<String, NamespaceEntry> namespaceIndex = new LinkedHashMap<>();
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> extra = new ArrayList<>();
    private volatile long revision;

    public long revision() {
        return this.revision;
    }

    private final Map<String, Set<String>> hiddenItems = new LinkedHashMap<>();
    private final Set<String> hiddenCategories = new LinkedHashSet<>();
    private final Map<String, Set<String>> workstationHiddenItems = new LinkedHashMap<>();
    private final Set<String> workstationHiddenCategories = new LinkedHashSet<>();
    private final List<CategoryReference> categoryReferences = new ArrayList<>();

    private record CategoryReference(File source, String path, String id) {}

    public CategoryNamespaces(CraftEngineRecipePlugin plugin) {
        this(plugin.getDataFolder(), plugin.lang(), plugin.getLogger(), plugin.navigationPersistence(), plugin.folders());
    }

    CategoryNamespaces(File dataFolder, LanguageManager language, Logger logger) {
        this(dataFolder, language, logger, NavigationPersistence.direct(logger));
    }

    CategoryNamespaces(File dataFolder, LanguageManager language, Logger logger, NavigationPersistence persistence) {
        this(dataFolder, language, logger, persistence,
                new NavigationFolders(dataFolder.toPath(), persistence, null, logger));
    }

    private CategoryNamespaces(File dataFolder, LanguageManager language, Logger logger,
                               NavigationPersistence persistence, NavigationFolders folders) {
        this.language = language;
        this.logger = logger;
        this.persistence = persistence;
        this.folders = folders;
        this.file = new File(dataFolder, "navigation/categories.yml");
        this.extraFile = new File(dataFolder, "navigation/categories-unapplied.yml");
    }

    public void load() {
        this.namespaceIndex.clear();
        this.entries.clear();
        this.extra.clear();
        this.hiddenItems.clear();
        this.hiddenCategories.clear();
        this.workstationHiddenItems.clear();
        this.workstationHiddenCategories.clear();
        this.categoryReferences.clear();
        if (this.file.exists()) {
            this.loadCategoriesFile();
        }
        if (this.extraFile.exists()) {
            this.loadExtraFile();
        }
        this.rebuildNamespaceIndex();
        this.rebuildFilters();

    }

    private void loadCategoriesFile() {
        YamlConfiguration yaml = readYaml(this.file);
        var leaves = NavigationTree.read(yaml);
        int moves = yaml.getMapList("folder-moves").size();
        for (int index = 0; index < leaves.size(); index++) {
            var leaf = leaves.get(index);
            if (!(leaf.value() instanceof Map<?, ?> m)) continue;
            this.diagnoseEntry(m, this.file, "tree[" + index + "]");
            if (m.get("display") instanceof Map<?, ?>) {
                ButtonEntry button = CategoryNamespaceCodec.button(m);
                if (button != null) {
                    this.entries.add(button.withPlacement(leaf.placement(moves)));
                }
            } else {
                NamespaceEntry ns = CategoryNamespaceCodec.namespace(m);
                if (ns != null) {
                    this.entries.add(ns);
                }
            }
        }
    }

    private void rebuildFilters() {
        this.hiddenItems.clear();
        this.hiddenCategories.clear();
        this.workstationHiddenItems.clear();
        this.workstationHiddenCategories.clear();
        Set<String> seen = new LinkedHashSet<>();
        for (Entry entry : this.allEntries()) {
            if (entry instanceof NamespaceEntry namespace && seen.add(namespace.id())) {
                mergeHiddenItems(this.hiddenItems, namespace.hiddenItems());
                this.hiddenCategories.addAll(namespace.hiddenCategories());
                if (namespace.hiddenRulesAffectWorkstations()) {
                    mergeHiddenItems(this.workstationHiddenItems, namespace.hiddenItems());
                    this.workstationHiddenCategories.addAll(namespace.hiddenCategories());
                }
            }
        }
        this.hiddenItems.replaceAll((category, items) -> Set.copyOf(items));
        this.workstationHiddenItems.replaceAll((category, items) -> Set.copyOf(items));
        this.revision++;
    }

    private static void mergeHiddenItems(Map<String, Set<String>> target, Map<String, Set<String>> source) {
        source.forEach((category, items) ->
                target.computeIfAbsent(category, ignored -> new LinkedHashSet<>()).addAll(items));
    }

    private void loadExtraFile() {
        YamlConfiguration yaml = readYaml(this.extraFile);
        List<?> list = yaml.getList("entries");
        if (list == null) {
            return;
        }
        for (int index = 0; index < list.size(); index++) {
            Object o = list.get(index);
            if (!(o instanceof Map<?, ?> m)) continue;
            this.diagnoseEntry(m, this.extraFile, "entries[" + index + "]");
            if (m.get("display") instanceof Map<?, ?>) {
                ButtonEntry button = CategoryNamespaceCodec.button(m);
                if (button != null) this.extra.add(button);
            } else {
                NamespaceEntry namespace = CategoryNamespaceCodec.namespace(m);
                if (namespace != null) this.extra.add(namespace);
            }
        }
    }

    private void diagnoseEntry(Map<?, ?> entry, File source, String path) {
        if (entry.get("display") instanceof Map<?, ?> display) {
            String material = str(display.get("material"));
            if (material.isBlank()) return; // 空材质会刻意沿用现有的石头回退值。
            String prefix = "source:CraftEngine:";
            if (material.startsWith(prefix)) {
                this.diagnoseId(material.substring(prefix.length()), source, path + ".display.material");
            } else if (!FULL_ID.matcher(material).matches() && !ID_PATH.matcher(material).matches()
                    && Material.matchMaterial(material) == null) {
                this.warn("logs.config-invalid-material", source, path + ".display.material", material);
            }
        } else {
            this.diagnoseNamespace(entry, source, path);
        }
    }

    private void diagnoseNamespace(Map<?, ?> entry, File source, String path) {
        String id = str(entry.get("id"));
        if (!NAMESPACE.matcher(id).matches()) this.warn("logs.config-invalid-id", source, path + ".id", id);
        this.diagnoseHiddenItems(entry.get("hidden-items"), source, path + ".hidden-items");
        if (entry.get("hidden-categories") instanceof List<?> categories) {
            for (int index = 0; index < categories.size(); index++) {
                this.diagnoseCategory(str(categories.get(index)), source, path + ".hidden-categories[" + index + "]");
            }
        }
    }

    private void diagnoseHiddenItems(Object value, File source, String path) {
        if (!(value instanceof List<?> rules)) return;
        for (int index = 0; index < rules.size(); index++) {
            if (!(rules.get(index) instanceof Map<?, ?> rule)) continue;
            String rulePath = path + "[" + index + "]";
            this.diagnoseCategory(str(rule.get("category")), source, rulePath + ".category");
            if (rule.get("items") instanceof List<?> items) {
                for (int itemIndex = 0; itemIndex < items.size(); itemIndex++) {
                    String item = str(items.get(itemIndex));
                    if (!item.equals("*")) this.diagnoseId(item, source, rulePath + ".items[" + itemIndex + "]");
                }
            }
        }
    }

    private void diagnoseId(String value, File source, String path) {
        if (!FULL_ID.matcher(value).matches()) this.warn("logs.config-invalid-id", source, path, value);
    }

    private void diagnoseCategory(String value, File source, String path) {
        this.diagnoseId(value, source, path);
        this.categoryReferences.add(new CategoryReference(source, path, value));
    }

    private void warn(String message, File source, String path, String value) {
        this.logger.warning(this.language.text(message, "path", source.getName() + ":" + path, "value", value));
    }

    /** 在 CraftEngine 分类快照就绪后发出警告；不得删除或改写已配置的规则。 */
    public void validateReferences(Set<Key> categories) {
        Set<String> known = new LinkedHashSet<>();
        for (Key category : categories) known.add(category.toString());
        for (CategoryReference reference : this.categoryReferences) {
            if (FULL_ID.matcher(reference.id()).matches() && !known.contains(reference.id())) {
                this.warn("logs.config-missing-category", reference.source(), reference.path(), reference.id());
            }
        }
    }

    private YamlConfiguration readYaml(File file) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalStateException(this.language.text("logs.category-read-failed", "file", file.getName()), e);
        }
        return yaml;
    }

    static NamespaceEntry parseNamespace(Map<?, ?> raw) {
        return CategoryNamespaceCodec.namespace(raw);
    }

    public static ButtonEntry parseButtonEntry(Map<?, ?> raw) {
        return CategoryNamespaceCodec.button(raw);
    }

    /**
     * 将 CraftEngine 中存在、但未在 categories.yml 中配置的命名空间写入 categories-unapplied.yml。
     * 保留 categories-unapplied.yml 中已有的自定义（可见性/悬浮提示），仅追加新出现的命名空间（默认仅管理员可见）。
     */
    public void sync(Collection<String> namespaces) {
        Set<String> inCategories = new LinkedHashSet<>();
        for (Entry e : this.entries) {
            if (e instanceof NamespaceEntry n) {
                inCategories.add(n.id());
            }
        }
        Map<String, NamespaceEntry> existing = new LinkedHashMap<>();
        for (Entry value : this.extra) {
            if (value instanceof NamespaceEntry namespace) existing.put(namespace.id(), namespace);
        }
        Set<String> availableNamespaces = Set.copyOf(namespaces);
        List<Entry> next = new ArrayList<>();
        Set<String> retainedNamespaces = new LinkedHashSet<>();
        for (Entry entry : this.extra) {
            if (entry instanceof ButtonEntry) {
                next.add(entry);
            } else if (entry instanceof NamespaceEntry namespace
                    && !inCategories.contains(namespace.id())
                    && availableNamespaces.contains(namespace.id())
                    && retainedNamespaces.add(namespace.id())) {
                next.add(namespace);
            }
        }
        for (String namespace : namespaces) {
            if (inCategories.contains(namespace) || !retainedNamespaces.add(namespace)) continue;
            NamespaceEntry entry = existing.get(namespace);
            next.add(entry == null ? new NamespaceEntry(namespace, Visibility.ADMIN, "", true,
                    "", List.of(), List.of(), List.of(), false, false, Map.of(), Set.of(), true, false)
                    : entry);
        }
        boolean extraChanged = !next.equals(this.extra);
        this.extra.clear();
        this.extra.addAll(next);
        this.rebuildNamespaceIndex();
        this.rebuildFilters();
        if (extraChanged) {
            this.saveExtra();
        }
        if (!this.file.exists()) {
            this.save();
        }
    }

    public synchronized List<String> orderedNamespaces() {
        List<String> out = new ArrayList<>();
        for (Entry e : this.allEntries()) {
            if (e instanceof NamespaceEntry n) {
                out.add(n.id());
            }
        }
        return out;
    }

    public synchronized List<Entry> entries() {
        return List.copyOf(this.entries);
    }

    public synchronized List<Entry> allEntries() {
        List<Entry> out = new ArrayList<>(this.entries);
        out.addAll(this.extra);
        return List.copyOf(out);
    }

    public synchronized List<NamespaceEntry> unappliedEntries() {
        return this.extra.stream()
                .filter(NamespaceEntry.class::isInstance)
                .map(NamespaceEntry.class::cast)
                .toList();
    }

    public synchronized List<Entry> unappliedAllEntries() {
        return List.copyOf(this.extra);
    }

    public synchronized NamespaceEntry unappliedEntry(String namespace) {
        for (Entry entry : this.extra) {
            if (entry instanceof NamespaceEntry namespaceEntry && namespaceEntry.id().equals(namespace)) {
                return namespaceEntry;
            }
        }
        return null;
    }

    public synchronized NamespaceEntry appliedEntry(String namespace) {
        for (Entry entry : this.entries) {
            if (entry instanceof NamespaceEntry namespaceEntry && namespaceEntry.id().equals(namespace)) {
                return namespaceEntry;
            }
        }
        return null;
    }

    public synchronized boolean isApplied(String namespace) {
        return this.appliedEntry(namespace) != null;
    }

    /**
     * 更新当前加载快照中的正式或未应用命名空间条目，并只写回其来源文件。
     */
    public synchronized boolean updateNamespace(String namespace, NamespaceEntry updated) {
        if (namespace == null || updated == null || !namespace.equals(updated.id())) return false;
        for (int index = 0; index < this.entries.size(); index++) {
            Entry current = this.entries.get(index);
            if (!(current instanceof NamespaceEntry entry) || !entry.id().equals(namespace)) continue;
            this.entries.set(index, updated);
            this.namespaceIndex.put(namespace, updated);
            this.rebuildFilters();
            this.save();
            return true;
        }
        for (int index = 0; index < this.extra.size(); index++) {
            Entry value = this.extra.get(index);
            if (!(value instanceof NamespaceEntry current) || !current.id().equals(namespace)) continue;
            this.extra.set(index, updated);
            this.namespaceIndex.put(namespace, updated);
            this.rebuildFilters();
            this.saveExtra();
            return true;
        }
        return false;
    }

    /** 兼容旧调用：只更新命中文件中的未应用条目，不触碰正式 entries。 */
    public synchronized boolean updateUnapplied(String namespace, Visibility visibility, String permission,
                                                 boolean categoryEntry, String iconName, boolean sortByNamespace,
                                                 boolean hideItemsWithoutRecipes,
                                                 boolean hiddenRulesAffectWorkstations) {
        for (int index = 0; index < this.extra.size(); index++) {
            Entry value = this.extra.get(index);
            if (!(value instanceof NamespaceEntry current) || !current.id().equals(namespace)) continue;
            NamespaceEntry updated = new NamespaceEntry(current.id(), visibility, permission,
                    categoryEntry, LocalizedCategoryText.text(iconName),
                    current.itemLore(), current.iconLore(), current.subIconLore(),
                    sortByNamespace, hideItemsWithoutRecipes, current.hiddenItems(), current.hiddenCategories(),
                    hiddenRulesAffectWorkstations, current.hideInaccessible());
            return this.updateNamespace(namespace, updated);
        }
        return false;
    }

    /**
     * 将未应用条目加入 categories.yml 末尾。加入后仍可通过管理菜单调整位置。
     */
    public synchronized boolean applyUnapplied(String namespace) {
        if (this.appliedEntry(namespace) != null) return false;
        for (int index = 0; index < this.extra.size(); index++) {
            Entry value = this.extra.get(index);
            if (!(value instanceof NamespaceEntry entry) || !entry.id().equals(namespace)) continue;
            this.extra.remove(index);
            this.entries.add(entry);
            this.namespaceIndex.put(namespace, entry);
            this.rebuildFilters();
            this.save();
            this.saveExtra();
            return true;
        }
        return false;
    }

    /**
     * 将内置预设中的完整命名空间配置追加到 categories.yml。
     * 旧版本同步生成的同 ID 未应用条目会被移除，避免重复。
     */
    public synchronized boolean applyPreset(NamespaceEntry preset) {
        if (preset == null || this.appliedEntry(preset.id()) != null) return false;
        this.extra.removeIf(entry -> entry instanceof NamespaceEntry namespace
                && namespace.id().equals(preset.id()));
        this.entries.add(preset);
        this.namespaceIndex.put(preset.id(), preset);
        this.rebuildFilters();
        this.save();
        this.saveExtra();
        return true;
    }

    /**
     * 将已有条目认领给扩展 JAR，但不改服主已经编辑过的分类配置。
     */
    public synchronized boolean claimManagedBy(String namespace, String sourceJar) {
        if (namespace == null || namespace.isBlank() || sourceJar == null || sourceJar.isBlank()) {
            return false;
        }
        for (int index = 0; index < this.entries.size(); index++) {
            if (!(this.entries.get(index) instanceof NamespaceEntry entry)
                    || !entry.id().equals(namespace) || !entry.managedBy().isBlank()) continue;
            NamespaceEntry claimed = entry.withManagedBy(sourceJar);
            this.entries.set(index, claimed);
            this.namespaceIndex.put(namespace, claimed);
            this.save();
            return true;
        }
        return false;
    }

    /**
     * 删除由不再可用的扩展 JAR 写入的条目。没有所有权标记的本地条目永不删除。
     */
    public synchronized int cleanupManagedBy(Set<String> activeJarNames) {
        Set<String> active = activeJarNames == null ? Set.of() : Set.copyOf(activeJarNames);
        int beforeEntries = this.entries.size();
        this.entries.removeIf(entry -> {
            if (!(entry instanceof NamespaceEntry namespace) || namespace.managedBy().isBlank()
                    || active.contains(namespace.managedBy())) return false;
            return true;
        });
        int beforeExtra = this.extra.size();
        this.extra.removeIf(entry -> {
            if (!(entry instanceof NamespaceEntry namespace) || namespace.managedBy().isBlank()
                    || active.contains(namespace.managedBy())) return false;
            return true;
        });
        int entriesRemoved = beforeEntries - this.entries.size();
        int extrasRemoved = beforeExtra - this.extra.size();
        this.rebuildNamespaceIndex();
        if (entriesRemoved == 0 && extrasRemoved == 0) return 0;
        this.rebuildFilters();
        if (entriesRemoved > 0) this.save();
        if (extrasRemoved > 0) this.saveExtra();
        return entriesRemoved + extrasRemoved;
    }

    /** 已应用条目优先；未应用条目也必须进入索引，供管理页按对象快照安全修改。 */
    private void rebuildNamespaceIndex() {
        this.namespaceIndex.clear();
        for (Entry entry : this.entries) {
            if (entry instanceof NamespaceEntry namespace) {
                this.namespaceIndex.putIfAbsent(namespace.id(), namespace);
            }
        }
        for (Entry entry : this.extra) {
            if (entry instanceof NamespaceEntry namespace) {
                this.namespaceIndex.putIfAbsent(namespace.id(), namespace);
            }
        }
    }

    /** 将任意未应用条目追加到 categories.yml；索引对应 {@link #unappliedAllEntries()}。 */
    public synchronized boolean applyUnappliedEntry(int index) {
        if (index < 0 || index >= this.extra.size()) return false;
        Entry entry = this.extra.remove(index);
        this.entries.add(entry);
        if (entry instanceof NamespaceEntry namespace) this.namespaceIndex.put(namespace.id(), namespace);
        this.rebuildFilters();
        this.save();
        this.saveExtra();
        return true;
    }

    /**
     * 将任意正式条目移动到 categories-unapplied.yml 末尾，并保留其完整配置。
     * 索引对应 {@link #entries()}。
     */
    public synchronized boolean unapplyEntry(int index) {
        if (index < 0 || index >= this.entries.size()) return false;
        Entry entry = this.entries.get(index);
        if (entry instanceof NamespaceEntry namespace && this.unappliedEntry(namespace.id()) != null) return false;
        this.entries.remove(index);
        this.extra.add(entry);
        this.rebuildFilters();
        this.save();
        this.saveExtra();
        return true;
    }

    /**
     * 调整正式 entries 的顺序；索引对应 {@link #entries()}。
     */
    public synchronized boolean moveEntry(int index, int offset) {
        if (index < 0 || index >= this.entries.size() || offset == 0) return false;
        int target = index + offset;
        if (target < 0 || target >= this.entries.size()) return false;
        Entry entry = this.entries.remove(index);
        this.entries.add(target, entry);
        this.rebuildFilters();
        this.save();
        return true;
    }

    /** 更新 categories.yml 中的自定义按钮；索引对应 {@link #entries()}。 */
    public synchronized boolean updateButton(int index, ButtonEntry updated) {
        if (index < 0 || index >= this.entries.size() || updated == null) return false;
        if (!(this.entries.get(index) instanceof ButtonEntry)) return false;
        this.entries.set(index, updated);
        this.save();
        return true;
    }

    /** 更新 categories-unapplied.yml 中的自定义按钮；索引对应 {@link #unappliedAllEntries()}。 */
    public synchronized boolean updateUnappliedButton(int index, ButtonEntry updated) {
        if (index < 0 || index >= this.extra.size() || updated == null) return false;
        if (!(this.extra.get(index) instanceof ButtonEntry)) return false;
        this.extra.set(index, updated);
        this.saveExtra();
        return true;
    }

    /**
     * 切换某个分类下单个物品的隐藏状态。取消隐藏“全部物品”规则时，
     * 仅恢复指定物品，其余直接物品继续隐藏。
     */
    public synchronized boolean setItemHidden(String namespace, String categoryId, String itemId,
                                              boolean hidden, Collection<String> directItems) {
        NamespaceEntry current = this.findNamespace(namespace);
        if (current == null || categoryId == null || categoryId.isBlank() || itemId == null || itemId.isBlank()) {
            return false;
        }
        Map<String, Set<String>> rules = copyRules(current.hiddenItems());
        Set<String> items = new LinkedHashSet<>(rules.getOrDefault(categoryId, Set.of()));
        if (hidden) {
            items.add(itemId);
        } else if (items.remove("*")) {
            items.clear();
            if (directItems != null) {
                for (String direct : directItems) {
                    if (direct != null && !direct.isBlank() && !direct.equals(itemId)) items.add(direct);
                }
            }
        } else {
            items.remove(itemId);
        }
        putRule(rules, categoryId, items);
        return this.updateHiddenState(current, rules, current.hiddenCategories());
    }

    /** 隐藏或显示分类中的全部直接物品；不影响子分类入口。 */
    public synchronized boolean setAllItemsHidden(String namespace, String categoryId, boolean hidden) {
        NamespaceEntry current = this.findNamespace(namespace);
        if (current == null || categoryId == null || categoryId.isBlank()) return false;
        Map<String, Set<String>> rules = copyRules(current.hiddenItems());
        if (hidden) {
            LinkedHashSet<String> items = new LinkedHashSet<>(rules.getOrDefault(categoryId, Set.of()));
            items.add("*");
            rules.put(categoryId, items);
        } else {
            rules.remove(categoryId);
        }
        return this.updateHiddenState(current, rules, current.hiddenCategories());
    }

    /** 隐藏分类入口及经过该分类的全部浏览路径。 */
    public synchronized boolean setCategoryHidden(String namespace, String categoryId, boolean hidden) {
        NamespaceEntry current = this.findNamespace(namespace);
        if (current == null || categoryId == null || categoryId.isBlank()) return false;
        Set<String> categories = new LinkedHashSet<>(current.hiddenCategories());
        if (hidden) categories.add(categoryId);
        else categories.remove(categoryId);
        return this.updateHiddenState(current, current.hiddenItems(), categories);
    }

    private boolean updateHiddenState(NamespaceEntry current, Map<String, Set<String>> rules,
                                      Set<String> categories) {
        NamespaceEntry updated = new NamespaceEntry(current.id(), current.visibility(), current.permission(),
                current.categoryEntry(), current.iconName(), current.itemLore(), current.iconLore(),
                current.subIconLore(), current.sortByNamespace(), current.hideItemsWithoutRecipes(),
                rules, categories, current.hiddenRulesAffectWorkstations(), current.hideInaccessible(),
                current.managedBy());
        return this.updateNamespace(current.id(), updated);
    }

    private static Map<String, Set<String>> copyRules(Map<String, Set<String>> source) {
        Map<String, Set<String>> copied = new LinkedHashMap<>();
        source.forEach((category, items) -> copied.put(category, new LinkedHashSet<>(items)));
        return copied;
    }

    private static void putRule(Map<String, Set<String>> rules, String category, Set<String> items) {
        if (items.isEmpty()) rules.remove(category);
        else rules.put(category, items);
    }

    public synchronized NamespaceEntry findNamespace(String ns) {
        return this.namespaceIndex.get(ns);
    }

    /** 旧菜单回调必须仍指向该位置上的同一个不可变条目。 */
    public synchronized boolean applyUnappliedEntry(int index, Entry expected) {
        return matches(this.extra, index, expected) && this.applyUnappliedEntry(index);
    }

    public synchronized boolean applyUnapplied(String namespace, NamespaceEntry expected) {
        return expected != null && this.namespaceIndex.get(namespace) == expected && this.applyUnapplied(namespace);
    }

    public synchronized boolean unapplyEntry(int index, Entry expected) {
        return matches(this.entries, index, expected) && this.unapplyEntry(index);
    }

    /** 交换同一目录下的两个可见条目，保留其他目录的条目位置。 */
    public synchronized boolean swapEntries(int first, Entry expectedFirst, int second, Entry expectedSecond) {
        if (first < 0 || second < 0 || first >= this.entries.size() || second >= this.entries.size()
                || this.entries.get(first) != expectedFirst || this.entries.get(second) != expectedSecond) return false;
        java.util.Collections.swap(this.entries, first, second);
        this.rebuildFilters();
        this.save();
        return true;
    }

    public synchronized boolean moveEntry(int index, int offset, Entry expected) {
        return matches(this.entries, index, expected) && this.moveEntry(index, offset);
    }

    public synchronized boolean updateButton(int index, ButtonEntry updated, ButtonEntry expected) {
        return matches(this.entries, index, expected) && this.updateButton(index, updated);
    }

    public synchronized boolean updateUnappliedButton(int index, ButtonEntry updated, ButtonEntry expected) {
        return matches(this.extra, index, expected) && this.updateUnappliedButton(index, updated);
    }

    public synchronized boolean updateNamespace(String namespace, NamespaceEntry updated, NamespaceEntry expected) {
        return this.namespaceIndex.get(namespace) == expected && this.updateNamespace(namespace, updated);
    }

    private static boolean matches(List<Entry> entries, int index, Entry expected) {
        return expected != null && index >= 0 && index < entries.size() && entries.get(index) == expected;
    }

    public synchronized CompletableFuture<Void> pendingWrites() {
        return CompletableFuture.allOf(this.categoriesWrite, this.extraWrite);
    }

    public boolean canView(Player player, String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        if (e == null) {
            return false;
        }
        if (isAdmin(player)) {
            return true;
        }
        return switch (e.visibility()) {
            case PLAYER -> true;
            case ADMIN -> false;
            case PERMISSION -> e.permission() != null && !e.permission().isBlank() && player.hasPermission(e.permission());
        };
    }

    public boolean canViewButton(Player player, ButtonEntry b) {
        if (isAdmin(player)) {
            return true;
        }
        return switch (b.visibility()) {
            case PLAYER -> true;
            case ADMIN -> false;
            case PERMISSION -> b.permission() != null && !b.permission().isBlank() && player.hasPermission(b.permission());
        };
    }

    public Visibility visibilityOf(String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        return e == null ? Visibility.ADMIN : e.visibility();
    }

    public String permissionOf(String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        return e == null ? "" : e.permission();
    }

    public boolean hidesItemsWithoutRecipes(String namespace) {
        NamespaceEntry entry = findNamespace(namespace);
        return entry != null && entry.hideItemsWithoutRecipes();
    }

    public LocalizedCategoryText iconNameOf(String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        return e == null ? LocalizedCategoryText.emptyText() : e.iconName();
    }

    public LocalizedCategoryText itemLoreOf(String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        return e == null ? LocalizedCategoryText.emptyLines() : e.itemLore();
    }

    public LocalizedCategoryText iconLoreOf(String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        return e == null ? LocalizedCategoryText.emptyLines() : e.iconLore();
    }

    public LocalizedCategoryText subIconLoreOf(String namespace) {
        NamespaceEntry e = findNamespace(namespace);
        return e == null ? LocalizedCategoryText.emptyLines() : e.subIconLore();
    }

    public synchronized Set<String> hiddenItems(String categoryId) {
        return this.hiddenItems.get(categoryId);
    }

    public synchronized boolean isCategoryHidden(String categoryId) {
        return this.hiddenCategories.contains(categoryId);
    }

    public synchronized Set<String> hiddenItemsForWorkstations(String categoryId) {
        return this.workstationHiddenItems.getOrDefault(categoryId, Set.of());
    }

    public synchronized boolean isCategoryHiddenForWorkstations(String categoryId) {
        return this.workstationHiddenCategories.contains(categoryId);
    }

    /** 显式过滤器可以指向未出现在 CE 顶层浏览列表中的分类。 */
    public synchronized Set<String> filteredCategoryIds() {
        Set<String> ids = new LinkedHashSet<>(this.hiddenCategories);
        ids.addAll(this.hiddenItems.keySet());
        return Set.copyOf(ids);
    }

    public static boolean isAdmin(Player player) {
        return player != null && (player.isOp() || player.hasPermission("craftenginerecipe.admin"));
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private void save() {
        List<Entry> snapshot = List.copyOf(this.entries);
        List<String> ids = snapshot.stream().filter(NamespaceEntry.class::isInstance)
                .map(NamespaceEntry.class::cast).map(NamespaceEntry::id).toList();
        this.categoriesWrite = this.folders.writeEntries(NavigationFolders.Kind.CATEGORY, ids, location -> yaml(snapshot, null, location));
    }

    private static YamlConfiguration yaml(List<Entry> snapshot, String header, Function<NavigationFolders.Placement, String> location) {
        YamlConfiguration yaml = new YamlConfiguration();
        if (header != null) yaml.options().header(header);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Entry e : snapshot) {
            if (e instanceof NamespaceEntry n) {
                list.add(CategoryNamespaceCodec.namespaceMap(n));
            } else if (e instanceof ButtonEntry b) {
                list.add(buttonMap(b, location));
            }
        }
        yaml.set(header == null ? "tree" : "entries", list);
        return yaml;
    }

    public static Map<String, Object> buttonMap(ButtonEntry button) {
        return CategoryNamespaceCodec.buttonMap(button);
    }

    public static Map<String, Object> buttonMap(ButtonEntry button, Function<NavigationFolders.Placement, String> location) {
        return NavigationTree.branch(location.apply(button.placement()), buttonMap(button));
    }

    private void saveExtra() {
        List<Entry> snapshot = List.copyOf(this.extra);
        String header = this.language.text("headers.unapplied");
        this.extraWrite = this.persistence.write(this.extraFile.toPath(), () -> yaml(snapshot, header, ignored -> ""));
    }

}
