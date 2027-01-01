package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.debug.Diagnostics;
import dev.che1s.craftenginerecipe.recipe.access.RecipeAccessPolicy;
import net.momirealms.craftengine.core.item.recipe.Recipe;
import net.momirealms.craftengine.core.item.recipe.RecipeType;
import net.momirealms.craftengine.core.util.Key;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import org.bukkit.entity.Player;

public final class RecipeIndex {

    private final CraftEngineRecipePlugin plugin;

    public RecipeIndex(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
    }

    public List<Recipe> recipesForResult(Key result) {
        return this.plugin.data().recipeSnapshot().forResult(result);
    }

    public List<Recipe> recipesUsingIngredient(Key ingredient) {
        return this.plugin.data().recipeSnapshot().usingIngredient(ingredient);
    }

    public List<Recipe> recipesByType(RecipeType type) {
        return this.plugin.data().recipeSnapshot().byType(type);
    }

    public long generation() {
        // 高 32 位来自 CE 数据（物品/分类），低 32 位来自配方文件监视。
        // 两个来源独立刷新，组合值保证任一侧变化都会让缓存的点击动作失效。
        return (this.plugin.data().generation() << 32) ^ this.plugin.externalRecipes().generation();
    }

    public record CatalogVersion(long recipeGeneration, long folders, long workstations, long categories) {}

    public CatalogVersion catalogVersion() {
        return new CatalogVersion(generation(), plugin.folders().revision(), plugin.workstationConfig().revision(),
                plugin.data().namespaces().revision());
    }

    public List<RecipeEntry> entries(Key item, boolean usage, Player player) {
        return this.entries(item, usage, this.plugin.browser(player).visibility(player));
    }

    public List<RecipeEntry> entries(Key item, boolean usage, RecipeAccessPolicy visibility) {
        try (var timing = this.plugin.diagnostics().measure(Diagnostics.Operation.RECIPE_QUERY)) {
        var snapshot = this.plugin.externalRecipes().snapshot();
        return (usage ? snapshot.usages() : snapshot.results()).getOrDefault(item, List.of())
                .stream().filter(visibility::canView).toList();
        }
    }

    public List<RecipeEntry.Output> outputs(String station, Player player) {
        Map<Key, List<RecipeEntry>> grouped = new LinkedHashMap<>();
        var visibility = this.plugin.browser(player).visibility(player);
        java.util.function.Predicate<RecipeEntry> policy = visibility::canViewWorkstation;
        var snapshot = this.plugin.externalRecipes().snapshot();
        for (RecipeEntry entry : snapshot.stations().getOrDefault(snapshot.stationKey(station), List.of())) {
            if (!policy.test(entry)) continue;
            var seen = new java.util.HashSet<Key>();
            for (var result : entry.display().results()) {
                Key key = snapshot.canonicalItemKey(ExternalRecipeSnapshot.key(result.item()));
                if (seen.add(key)) {
                    grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
                }
            }
        }
        return grouped.entrySet().stream().map(entry -> new RecipeEntry.Output(entry.getKey(), entry.getValue())).toList();
    }

    public List<RecipeWorkstation> workstations(Player player) {
        var snapshot = this.plugin.externalRecipes().snapshot();
        var policy = this.plugin.browser(player).recipeVisibility(player);
        var stations = new LinkedHashMap<String, RecipeWorkstation>();
        snapshot.workstations().forEach((id, station) -> {
            if (snapshot.stations().getOrDefault(id, List.of()).stream().anyMatch(policy)) stations.put(id, station);
        });
        return orderedWorkstations(stations, this.plugin.lang(player));
    }

    public PublicRecipeCatalog publicCatalog(Set<String> namespaces, Set<String> permissions) {
        return new PublicRecipeCatalog(this.plugin, Set.copyOf(namespaces), Set.copyOf(permissions));
    }

    /** 返回目录条目的公开地址，包含即使当前没有配方也会列出的原版工作站。 */
    public String stationAddress(String id) {
        if (id.startsWith("cer-station:")) return CerAddress.parse(id, CerAddress.Kind.STATION).toString();
        var snapshot = plugin.externalRecipes().snapshot();
        var rows = snapshot.stations().get(snapshot.stationKey(id));
        if (rows != null) return rows.getFirst().stationAddress();
        if (nativeType(id) != null) return CerAddress.station("craftengine", id).toString();
        throw new IllegalArgumentException("Unknown or ambiguous workstation: " + id);
    }

    private static final Map<RecipeType, String> NATIVE_STATIONS = nativeStations();

    private static Map<RecipeType, String> nativeStations() {
        var icons = new LinkedHashMap<RecipeType, String>();
        icons.put(RecipeType.CRAFTING, "crafting_table");
        icons.put(RecipeType.SMELTING, "furnace");
        icons.put(RecipeType.BLASTING, "blast_furnace");
        icons.put(RecipeType.SMOKING, "smoker");
        icons.put(RecipeType.CAMPFIRE_COOKING, "campfire");
        icons.put(RecipeType.STONECUTTING, "stonecutter");
        icons.put(RecipeType.SMITHING, "smithing_table");
        icons.put(RecipeType.BREWING, "brewing_stand");
        return java.util.Collections.unmodifiableMap(icons);
    }

    List<RecipeWorkstation> orderedWorkstations(Map<String, RecipeWorkstation> visible, LanguageManager.Localized language) {
        var stations = new LinkedHashMap<String, RecipeWorkstation>();
        NATIVE_STATIONS.forEach((type, material) -> {
            String id = stationId(type);
            stations.put(id, new RecipeWorkstation(id, RecipeItem.of("minecraft:" + material),
                    language.text("ui.workstations.categories." + type.name().toLowerCase(Locale.ROOT))));
        });
        visible.forEach(stations::putIfAbsent);
        return this.plugin.workstationConfig().sort(stations.values());
    }

    /** 在配方快照刷新后同步 workstations.yml，不依赖某个玩家是否已打开页面。 */
    public int syncWorkstations() {
        var discovered = new java.util.LinkedHashSet<String>();
        NATIVE_STATIONS.keySet().forEach(type -> discovered.add(stationId(type)));
        discovered.addAll(this.plugin.externalRecipes().snapshot().workstations().keySet());
        return this.plugin.workstationConfig().reconcile(
                discovered,
                this.plugin.extensions().workstationPresets(),
                this.plugin.extensions().activeManagedJarNames(),
                this.plugin.extensions()::configuredOwnerForWorkstation).added();
    }

    public static String stationId(RecipeType type) { return "minecraft:" + type.name().toLowerCase(Locale.ROOT); }
    public static RecipeType nativeType(String station) {
        if (station == null || !station.startsWith("minecraft:")) return null;
        try { return RecipeType.valueOf(station.substring(10).toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    public static RecipeUiKind uiKindOf(Recipe recipe) {
        RecipeType type = recipe.type();
        if (type == null) {
            return RecipeUiKind.NONE;
        }
        return switch (type) {
            case CRAFTING -> RecipeUiKind.CRAFTING;
            case SMELTING -> RecipeUiKind.SMELTING;
            case BLASTING -> RecipeUiKind.BLASTING;
            case SMOKING -> RecipeUiKind.SMOKING;
            case CAMPFIRE_COOKING -> RecipeUiKind.CAMPFIRE;
            case STONECUTTING -> RecipeUiKind.STONECUTTING;
            case SMITHING -> RecipeUiKind.SMITHING;
            case BREWING -> RecipeUiKind.BREWING;
        };
    }

    public enum RecipeUiKind {
        CRAFTING,
        SMELTING,
        BLASTING,
        SMOKING,
        CAMPFIRE,
        STONECUTTING,
        SMITHING,
        BREWING,
        NONE
    }
}
