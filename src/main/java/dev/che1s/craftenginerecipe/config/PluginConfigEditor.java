package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/** 将管理页面中已校验的修改应用到可由外部编辑的 config.yml。 */
public final class PluginConfigEditor {
    public enum ReloadScope {
        PLUGIN_CONFIG(false),
        PLUGIN_CONFIG_AND_RECIPE_INDEX(true);

        private final boolean reloadRecipeIndex;

        ReloadScope(boolean reloadRecipeIndex) {
            this.reloadRecipeIndex = reloadRecipeIndex;
        }

        public boolean reloadsRecipeIndex() {
            return this.reloadRecipeIndex;
        }
    }

    public record RuntimeSnapshot(
            boolean craftEngineSource,
            boolean minecraftCultivationSource,
            boolean craftEngineCultivationSource,
            boolean recipeBookEnabled,
            boolean recipeBookCraftingEnabled) {
    }

    public record GeneralSettings(
            String landingPage,
            boolean personalization,
            boolean rememberLastPage,
            boolean hotkey,
            boolean checkForUpdates) {
    }

    public record DataSettings(
            boolean craftEngine,
            boolean minecraftCultivation,
            boolean craftEngineCultivation,
            boolean autoReload,
            int pollInterval,
            int rotateInterval,
            int searchMaxLength,
            int searchMaxResults) {
    }

    public record BookSettings(boolean enabled, boolean craftingEnabled,
                               String locale, String name, List<String> lore) {
    }

    private PluginConfigEditor() {
    }

    public static boolean apply(FileConfiguration config, GeneralSettings settings) {
        if (config == null || settings == null) return false;
        String landingPage = normalizeLandingPage(settings.landingPage());
        if (landingPage == null) return false;
        set(config, "browser.default-main-page", landingPage);
        set(config, "personalization.enabled", settings.personalization());
        set(config, "browser.remember-last-page", settings.rememberLastPage());
        set(config, "hotkey.enabled", settings.hotkey());
        set(config, "check-for-updates", settings.checkForUpdates());
        return true;
    }

    public static boolean apply(FileConfiguration config, DataSettings settings) {
        if (config == null || !valid(settings)) return false;
        set(config, "recipes.auto-reload", settings.autoReload());
        set(config, "recipes.poll-interval", settings.pollInterval());
        set(config, "recipe.rotate-interval", settings.rotateInterval());
        set(config, "search.max-length", settings.searchMaxLength());
        set(config, "search.max-results", settings.searchMaxResults());
        return true;
    }

    public static boolean valid(DataSettings settings) {
        if (settings == null) return false;
        if (outOfRange(settings.pollInterval(), 10, 200)
                || outOfRange(settings.rotateInterval(), 5, 200)
                || outOfRange(settings.searchMaxLength(), 1, 64)
                || outOfRange(settings.searchMaxResults(), 1, 1000)) {
            return false;
        }
        return true;
    }

    public static boolean apply(FileConfiguration config, BookSettings settings) {
        if (config == null || settings == null || settings.locale() == null
                || settings.name() == null
                || settings.name().isBlank() || settings.lore() == null
                || settings.lore().isEmpty()) {
            return false;
        }
        set(config, "recipe-book.enabled", settings.enabled());
        set(config, "recipe-book.crafting-enabled", settings.craftingEnabled());
        set(config, "recipe-book.name-overrides." + settings.locale(), settings.name().trim());
        set(config, "recipe-book.lore-overrides." + settings.locale(), List.copyOf(settings.lore()));
        return true;
    }

    public static RuntimeSnapshot runtimeSnapshot(FileConfiguration config, Predicate<String> sourceEnabled) {
        if (config == null) return null;
        return new RuntimeSnapshot(
                sourceEnabled.test("craftengine"),
                sourceEnabled.test("minecraft_cultivation"),
                sourceEnabled.test("craftengine_cultivation"),
                config.getBoolean("recipe-book.enabled", true),
                config.getBoolean("recipe-book.crafting-enabled", true));
    }

    /**
     * 按运行时影响判断 config.yml 修改的重载范围；菜单、搜索、
     * 快捷键、轮询与纯显示设置的变更无需重建配方索引。
     */
    public static ReloadScope reloadScope(RuntimeSnapshot before, RuntimeSnapshot after) {
        if (before == null || after == null) return ReloadScope.PLUGIN_CONFIG_AND_RECIPE_INDEX;
        boolean recipesChanged = before.craftEngineSource() != after.craftEngineSource()
                || before.minecraftCultivationSource() != after.minecraftCultivationSource()
                || before.craftEngineCultivationSource() != after.craftEngineCultivationSource()
                || before.recipeBookEnabled() != after.recipeBookEnabled()
                || before.recipeBookCraftingEnabled() != after.recipeBookCraftingEnabled();
        return recipesChanged
                ? ReloadScope.PLUGIN_CONFIG_AND_RECIPE_INDEX
                : ReloadScope.PLUGIN_CONFIG;
    }

    public static Integer parseWithinRange(String value, int min, int max) {
        try {
            int parsed = Integer.parseInt(value == null ? "" : value.trim());
            return parsed >= min && parsed <= max ? parsed : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static String normalizeLandingPage(String value) {
        if (value == null) return null;
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "namespaces" -> "namespaces";
            case "workstations" -> "workstations";
            default -> null;
        };
    }

    private static boolean outOfRange(int value, int min, int max) {
        return value < min || value > max;
    }

    private static void set(FileConfiguration config, String path, Object value) {
        if (!Objects.equals(config.get(path), value)) config.set(path, value);
    }
}
