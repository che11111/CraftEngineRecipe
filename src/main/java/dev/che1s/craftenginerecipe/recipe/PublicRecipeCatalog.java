package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.category.CategoryNamespaces;
import dev.che1s.craftenginerecipe.util.CompatibilityWarnings;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.permissions.PermissibleBase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 从游戏配方浏览器使用的 CER 索引中逐项读取公开配方。在全局调度器上使用，每次推进最多检查一个来源条目。 */
public final class PublicRecipeCatalog {
    private final CraftEngineRecipePlugin plugin;
    private final Iterator<RecipeEntry> entries;
    private final ExternalRecipeSnapshot snapshot;
    private final Predicate<String> permission;
    private final Predicate<RecipeItem> allowed;
    private final Map<String, String> visibleItemAliases = new LinkedHashMap<>();
    private final Map<String, RecipeWorkstation> stations = new LinkedHashMap<>();

    PublicRecipeCatalog(CraftEngineRecipePlugin plugin, Set<String> namespaces, Set<String> permissions) {
        this.plugin = plugin;
        this.snapshot = plugin.externalRecipes().snapshot();
        this.entries = snapshot.entries().iterator();
        var grants = new HashSet<String>();
        permissions.forEach(node -> grants.add(node.toLowerCase(Locale.ROOT)));
        var viewer = new PermissibleBase(null);
        try {
            for (var node : viewer.getEffectivePermissions()) {
                if (node.getValue()) grants.add(node.getPermission());
            }
        } finally {
            viewer.clearPermissions();
        }
        this.permission = node -> node == null || grants.contains(node.toLowerCase(Locale.ROOT));
        var data = plugin.data();
        var categories = data.namespaces();
        Predicate<String> publicNamespace = id -> publicNamespace(categories, id, namespaces, this.permission);
        var graph = data.categoryGraph();
        var visible = graph.visible(plugin.browser().allTopCategories(),
                category -> publicNamespace.test(category.id().namespace())
                        && !categories.isCategoryHidden(category.id().toString()),
                category -> categories.hiddenItems(category.id().toString()));
        this.allowed = item -> {
            if (!item.provider().equals("craftengine") && !item.provider().equals("minecraft")) {
                return categories.findNamespace(item.provider()) == null || publicNamespace.test(item.provider());
            }
            Key key = graph.visibilityKey(Key.of(item.id()));
            if (!(key.namespace().equals("minecraft") && categories.findNamespace("minecraft") == null)
                    && !publicNamespace.test(key.namespace())) return false;
            if (graph.hasItemReference(key)) return visible.contains(key);
            var rule = categories.findNamespace(key.namespace());
            return key.namespace().equals("minecraft") || !data.items().containsKey(key)
                    || namespaces.contains(key.namespace()) || data.categoriesById().isEmpty()
                    || rule != null && !rule.categoryEntry();
        };
    }

    static boolean publicNamespace(CategoryNamespaces categories, String id, Set<String> published,
                                   Predicate<String> permission) {
        var entry = categories.findNamespace(id);
        if (entry == null || !categories.isApplied(id)) return false;
        if (published.contains(id)) return true;
        return switch (entry.visibility()) {
            case PLAYER -> true;
            case ADMIN -> false;
            case PERMISSION -> entry.permission() != null && !entry.permission().isBlank()
                    && permission.test(entry.permission());
        };
    }

    public boolean advance(Consumer<DisplayRecipe> accept) {
        return this.advanceEntry(entry -> accept.accept(entry.display()));
    }

    public boolean advanceEntry(Consumer<RecipeEntry> accept) {
        if (!entries.hasNext()) return false;
        RecipeEntry entry = entries.next();
        DisplayRecipe recipe;
        try {
            recipe = visibleEntry(entry, permission, allowed);
        } catch (RuntimeException | LinkageError error) {
            CompatibilityWarnings.warn("RecipeProvider.publicCatalog:" + entry.source(), error);
            return true;
        }
        if (recipe != null) {
            String key = snapshot.stationKey(entry.stationAddress());
            stations.computeIfAbsent(key, ignored -> recipe.workstation().withId(key));
            accept.accept(new RecipeEntry(entry.source(), entry.nativeRecipe(), canonicalRecipe(recipe, snapshot, visibleItemAliases),
                    entry.active(), entry.stationOwner()));
        }
        return true;
    }

    /** 遍历结束后才能读取，顺序与游戏内目录配置一致。 */
    public List<RecipeWorkstation> workstations() {
        if (entries.hasNext()) throw new IllegalStateException("Recipe catalog traversal is incomplete");
        var lang = plugin.lang().view(plugin.lang().locale());
        return plugin.recipeIndex().orderedWorkstations(stations, lang).stream()
                .filter(station -> allowed.test(station.icon()))
                .map(station -> canonicalWorkstation(station, snapshot, visibleItemAliases)).toList();
    }

    /** 公开目录中通过可见性筛选、实际参与配方的来源物品地址及对应主地址。 */
    public Map<String, String> itemAliases() {
        if (entries.hasNext()) throw new IllegalStateException("Recipe catalog traversal is incomplete");
        return Collections.unmodifiableMap(visibleItemAliases);
    }

    static DisplayRecipe visibleEntry(RecipeEntry entry, Predicate<String> permission, Predicate<RecipeItem> allowed) {
        var recipe = entry.display();
        if (recipe == null || !entry.active().getAsBoolean() || recipe.visibility() != null
                || !permission.test(recipe.permission())) return null;
        return visibleRecipe(recipe, allowed);
    }

    /** 先过滤可见性，再注册图标、计算物品用途或构建合成链。 */
    static DisplayRecipe visibleRecipe(DisplayRecipe recipe, Predicate<RecipeItem> allowed) {
        if (recipe.results().isEmpty() || recipe.results().stream().anyMatch(r -> !allowed.test(r.item()))
                || !allowed.test(recipe.workstation().icon())) return null;
        var inputs = new ArrayList<RecipeIngredient>();
        for (var input : recipe.ingredients()) {
            var choices = input.choices().stream().filter(allowed).toList();
            if (choices.isEmpty()) {
                if (input.role() == RecipeIngredient.Role.INFO) continue;
                return null;
            }
            inputs.add(choices.size() == input.choices().size() ? input :
                    new RecipeIngredient(choices, input.amount(), input.slot(), input.role(), input.query()));
        }
        var station = recipe.workstation();
        if (station.displayIcon() != null && !allowed.test(station.displayIcon()))
            station = new RecipeWorkstation(station.id(), station.icon(), station.name(), station.localizedText(), null, station.query());
        if (station == recipe.workstation() && inputs.equals(recipe.ingredients())) return recipe;
        return new DisplayRecipe(recipe.id(), station, recipe.layout(), inputs, recipe.results(),
                recipe.description(), recipe.permission(), recipe.visibility());
    }

    /** 可见性按来源身份检查完成后，公开目录统一使用相同物品数据对应的身份。 */
    static DisplayRecipe canonicalRecipe(DisplayRecipe recipe, ExternalRecipeSnapshot snapshot,
                                        Map<String, String> visibleAliases) {
        if (recipe == null || snapshot.itemAliases().isEmpty()) return recipe;
        var station = canonicalWorkstation(recipe.workstation(), snapshot, visibleAliases);
        var inputs = recipe.ingredients().stream().map(input -> {
            // 装饰和说明保留原本身份，不作为物品数据归一的参与者。
            if (input.role() == RecipeIngredient.Role.INFO) return input;
            var choices = input.choices().stream().map(item -> canonicalItem(item, snapshot, visibleAliases)).toList();
            return sameReferences(choices, input.choices()) ? input :
                    new RecipeIngredient(choices, input.amount(), input.slot(), input.role(), input.query());
        }).toList();
        var outputs = recipe.results().stream().map(output -> {
            var item = canonicalItem(output.item(), snapshot, visibleAliases);
            return item == output.item() ? output : new RecipeResult(item, output.amount(), output.slot(),
                    output.note(), output.viewerLore(), output.query());
        }).toList();
        if (station == recipe.workstation() && sameReferences(inputs, recipe.ingredients())
                && sameReferences(outputs, recipe.results()))
            return recipe;
        return new DisplayRecipe(recipe.id(), station, recipe.layout(), inputs, outputs,
                recipe.description(), recipe.permission(), recipe.visibility());
    }

    private static RecipeWorkstation canonicalWorkstation(RecipeWorkstation station, ExternalRecipeSnapshot snapshot,
                                                           Map<String, String> visibleAliases) {
        var icon = canonicalItem(station.icon(), snapshot, visibleAliases);
        return icon == station.icon() ? station : new RecipeWorkstation(station.id(), icon, station.name(),
                station.localizedText(), station.displayIcon(), station.query());
    }

    private static RecipeItem canonicalItem(RecipeItem item, ExternalRecipeSnapshot snapshot,
                                            Map<String, String> visibleAliases) {
        Key key = ExternalRecipeSnapshot.key(item);
        Key canonical = snapshot.canonicalItemKey(key);
        if (canonical.equals(key)) return item;
        var identity = ExternalRecipeSnapshot.identity(canonical);
        visibleAliases.putIfAbsent(CerItemId.format(item), CerItemId.format(identity));
        return new RecipeItem(identity.provider(), identity.id(), item.icon(), item.name(), item.lore(),
                item.localizedNames(), item.localizedLore());
    }

    /** 映射前后的列表长度相同，只检查是否复用了原对象，避免再次比较完整物品数据。 */
    private static boolean sameReferences(List<?> mapped, List<?> original) {
        for (int index = 0; index < mapped.size(); index++) {
            if (mapped.get(index) != original.get(index)) return false;
        }
        return true;
    }
}
