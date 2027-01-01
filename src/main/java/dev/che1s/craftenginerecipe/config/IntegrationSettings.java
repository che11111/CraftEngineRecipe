package dev.che1s.craftenginerecipe.config;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** 外部适配插件的持久化启用策略。 */
public final class IntegrationSettings {
    public enum Mode {
        ASK,
        ENABLED,
        DISABLED
    }

    private final CraftEngineRecipePlugin plugin;
    private FileConfiguration config = new YamlConfiguration();
    private ExtensionSettingsFiles settingsFiles;
    public IntegrationSettings(CraftEngineRecipePlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.reload();
    }

    /** 从各扩展自己的目录重载设置。 */
    public void reload() {
        YamlConfiguration loaded = new YamlConfiguration();
        ExtensionSettingsFiles files = new ExtensionSettingsFiles(this.plugin.getDataFolder().toPath());
        try {
            files.load(loaded);
        } catch (IOException | InvalidConfigurationException error) {
            this.plugin.getLogger().warning("Cannot load extension settings: " + error.getMessage());
            return;
        }
        this.config = loaded;
        this.settingsFiles = files;
        for (String id : this.plugin.extensions().ids()) {
            var defaults = this.plugin.extensions().integrationDefaults(id);
            applyMissingDefaults(this.config, id, this.plugin.extensions().defaultMode(id), defaults.options());
            defaults.comments().forEach((key, lines) -> this.config.setComments(path(id) + "." + key, lines));
        }
        this.save();
    }

    static void applyMissingDefaults(FileConfiguration config, String sourceId, Mode mode, Map<String, ?> options) {
        String section = path(sourceId) + ".";
        if (!config.isSet(section + "mode")) config.set(section + "mode", mode.name().toLowerCase(Locale.ROOT));
        options.forEach((key, value) -> {
            if (!config.isSet(section + key)) config.set(section + key, value);
        });
    }

    /** 将配置编辑器中的三个开关保存到运行时实际使用的同一份状态。 */
    public boolean setCoreSources(PluginConfigEditor.DataSettings settings) {
        if (!PluginConfigEditor.valid(settings)) return false;
        Map<String, Object> previous = new java.util.LinkedHashMap<>();
        List.of("craftengine", "minecraft_cultivation", "craftengine_cultivation").forEach(source -> {
            String key = path(source) + ".mode";
            previous.put(key, this.config.get(key));
        });
        if (!setCoreSourceModes(this.config, settings, this.plugin.extensions()::sourceEnabled)) return true;
        if (this.save()) return true;
        previous.forEach(this.config::set);
        return false;
    }

    static boolean setCoreSourceModes(FileConfiguration integrations, PluginConfigEditor.DataSettings settings) {
        return setCoreSourceModes(integrations, settings,
                source -> mode(integrations, source, Mode.ENABLED) == Mode.ENABLED);
    }

    private static boolean setCoreSourceModes(FileConfiguration integrations,
                                              PluginConfigEditor.DataSettings settings,
                                              Predicate<String> effectiveEnabled) {
        Map<String, Boolean> requested = Map.of(
                "craftengine", settings.craftEngine(),
                "minecraft_cultivation", settings.minecraftCultivation(),
                "craftengine_cultivation", settings.craftEngineCultivation());
        boolean changed = false;
        for (var entry : requested.entrySet()) {
            if (effectiveEnabled.test(entry.getKey()) == entry.getValue()) continue;
            integrations.set(path(entry.getKey()) + ".mode", entry.getValue() ? "enabled" : "disabled");
            changed = true;
        }
        return changed;
    }

    public List<Map<?, ?>> categoryPresets() {
        return this.config.getMapList("category-presets");
    }

    public Mode mode(String sourceId) {
        return mode(sourceId, this.plugin.extensions().defaultMode(sourceId));
    }

    public Mode mode(String sourceId, Mode fallback) {
        return mode(this.config, sourceId, fallback);
    }

    public boolean isConfigured(String sourceId) {
        return this.config.isSet(path(sourceId) + ".mode");
    }

    public Mode categoryPresetMode(String namespace) {
        for (Map<?, ?> entry : this.categoryPresets()) {
            if (namespace.equals(String.valueOf(entry.get("id")))) {
                return parseMode(entry.get("mode"), Mode.ASK);
            }
        }
        return Mode.ASK;
    }

    public boolean setCategoryPresetMode(String namespace, Mode mode) {
        Object old = this.config.get("category-presets");
        if (!setCategoryPresetMode(this.config, namespace, mode)) return false;
        if (this.save()) return true;
        this.config.set("category-presets", old);
        return false;
    }

    static boolean setCategoryPresetMode(FileConfiguration config, String namespace, Mode mode) {
        List<Map<String, Object>> updated = new java.util.ArrayList<>();
        boolean found = false;
        for (Map<?, ?> entry : config.getMapList("category-presets")) {
            Map<String, Object> copied = new java.util.LinkedHashMap<>();
            entry.forEach((key, value) -> copied.put(String.valueOf(key), value));
            if (namespace.equals(String.valueOf(copied.get("id")))) {
                copied.put("mode", mode.name().toLowerCase(Locale.ROOT));
                found = true;
            }
            updated.add(copied);
        }
        if (!found && namespace != null && !namespace.isBlank() && mode != null) {
            Map<String, Object> state = new java.util.LinkedHashMap<>();
            state.put("id", namespace);
            state.put("mode", mode.name().toLowerCase(Locale.ROOT));
            updated.add(state);
            found = true;
        }
        if (found) config.set("category-presets", updated);
        return found;
    }

    static Mode mode(FileConfiguration config, String sourceId) {
        return mode(config, sourceId, Mode.ASK);
    }

    static Mode mode(FileConfiguration config, String sourceId, Mode fallback) {
        String path = path(sourceId) + ".mode";
        if (!config.isSet(path)) {
            return fallback;
        }
        return parseMode(config.getString(path, fallback.name().toLowerCase(Locale.ROOT)), fallback);
    }

    private static Mode parseMode(Object value, Mode fallback) {
        if (value == null) return fallback;
        return switch (String.valueOf(value).trim().toLowerCase(Locale.ROOT)) {
            case "enabled" -> Mode.ENABLED;
            case "disabled" -> Mode.DISABLED;
            case "ask" -> Mode.ASK;
            default -> fallback;
        };
    }

    public boolean enabled(String sourceId) {
        return this.mode(sourceId) == Mode.ENABLED;
    }

    public boolean enabled(String sourceId, Mode fallback) {
        return this.mode(sourceId, fallback) == Mode.ENABLED;
    }

    public boolean cultivation(String sourceId) {
        return this.enabled(sourceId)
                && this.option(sourceId, "cultivation", true);
    }

    public boolean exportMissing(String sourceId) {
        return this.option(sourceId, "export-missing", true);
    }

    public boolean reexportOnReload(String sourceId) {
        return this.option(sourceId, "reexport-on-reload", true);
    }

    public boolean reexportOnCeReload(String sourceId) {
        return this.option(sourceId, "reexport-craftengine-on-ce-reload", true);
    }

    public boolean option(String sourceId, String option, boolean fallback) {
        if (sourceId == null || sourceId.isBlank() || option == null || option.isBlank()) return fallback;
        String optionPath = path(sourceId) + "." + option;
        if (this.config.isSet(optionPath)) return this.config.getBoolean(optionPath, fallback);
        return this.plugin.extensions().integrationOption(sourceId, option, fallback);
    }

    public String option(String sourceId, String option, String fallback) {
        if (sourceId == null || sourceId.isBlank() || option == null || option.isBlank()) return fallback;
        String optionPath = path(sourceId) + "." + option;
        if (this.config.isSet(optionPath)) {
            return this.config.get(optionPath) instanceof String text ? text : fallback;
        }
        return this.plugin.extensions().integrationDefaults(sourceId).option(option, fallback);
    }

    public List<String> enabledSources() {
        return configuredSources().stream().filter(this::enabled).toList();
    }

    /** 启用该适配插件时要同步应用的内置分类预设。 */
    public List<String> categoryPresets(String sourceId) {
        return categoryPresets(this.config, sourceId);
    }

    static List<String> categoryPresets(FileConfiguration config, String sourceId) {
        return config.getStringList(path(sourceId) + ".category-presets").stream()
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    public java.util.Set<String> linkedCategoryPresets() {
        java.util.LinkedHashSet<String> linked = new java.util.LinkedHashSet<>();
        for (String source : this.configuredSources()) linked.addAll(this.categoryPresets(source));
        return java.util.Collections.unmodifiableSet(linked);
    }

    /** 当前在 integrations 下声明的所有来源 ID，包括仅由扩展提供的 ID。 */
    public List<String> configuredSources() {
        java.util.LinkedHashSet<String> sources =
                new java.util.LinkedHashSet<>(this.plugin.extensions().ids());
        var section = this.config.getConfigurationSection("integrations");
        if (section != null) sources.addAll(section.getKeys(false));
        return List.copyOf(sources);
    }

    /** 交互式启用会同时打开普通配方和对应栽培数据。 */
    public void enable(Collection<String> sources) {
        Map<String, Mode> modes = new java.util.LinkedHashMap<>();
        for (String source : sources) modes.put(source, Mode.ENABLED);
        this.setModes(modes);
    }

    /** 永久忽略只停止后续导出，不删除已经生成的 recipes/<source>/。 */
    public void disable(Collection<String> sources) {
        Map<String, Mode> modes = new java.util.LinkedHashMap<>();
        for (String source : sources) modes.put(source, Mode.DISABLED);
        this.setModes(modes);
    }

    /**
     * 逐项保存适配插件的显式选择。管理页中的 ask 也必须是持久化的真实状态，
     * 不能只处理 enabled/disabled，否则旧状态会继续生效。
     */
    public boolean setModes(Map<String, Mode> modes) {
        return this.setModes(modes, this.configuredSources());
    }

    public boolean setModes(Map<String, Mode> modes, Collection<String> knownSources) {
        if (modes == null || modes.isEmpty()) return true;
        Map<String, Object> old = new java.util.LinkedHashMap<>();
        for (String id : modes.keySet()) for (String option : List.of(".mode", ".cultivation")) {
            String key = path(id) + option;
            old.put(key, this.config.get(key));
        }
        if (!setModes(this.config, modes, knownSources) || this.save()) return true;
        old.forEach(this.config::set);
        return false;
    }

    static boolean setModes(FileConfiguration config, Map<String, Mode> modes) {
        return setModes(config, modes, modes == null ? List.of() : modes.keySet());
    }

    static boolean setModes(FileConfiguration config, Map<String, Mode> modes,
                            Collection<String> knownSources) {
        if (config == null || modes == null || modes.isEmpty()) return false;
        boolean changed = false;
        for (var entry : modes.entrySet()) {
            String source = entry.getKey();
            Mode mode = entry.getValue();
            if (source == null || knownSources == null || !knownSources.contains(source)
                    || !source.matches("[a-z0-9_.-]+") || mode == null) continue;
            String modePath = path(source) + ".mode";
            String cultivationPath = path(source) + ".cultivation";
            String value = mode.name().toLowerCase(Locale.ROOT);
            if (!value.equals(config.getString(modePath))) {
                config.set(modePath, value);
                changed = true;
            }
            if (mode == Mode.ENABLED
                    && (!config.isSet(cultivationPath) || !config.getBoolean(cultivationPath, true))) {
                config.set(cultivationPath, true);
                changed = true;
            } else if (mode == Mode.DISABLED
                    && (!config.isSet(cultivationPath) || config.getBoolean(cultivationPath, true))) {
                config.set(cultivationPath, false);
                changed = true;
            }
        }
        return changed;
    }

    private synchronized boolean save() {
        try {
            if (this.settingsFiles == null) throw new IOException("Extension settings have not loaded");
            Map<String,String> owners = new java.util.LinkedHashMap<>();
            for (var preset : this.plugin.extensions().bundledCategoryPresets()) {
                if (preset.definition().get("id") instanceof String id) owners.putIfAbsent(id, preset.sourceId());
            }
            this.settingsFiles.save(this.config, this.plugin.extensions().ids(), owners);
            return true;
        } catch (IOException error) {
            this.plugin.getLogger().warning("Cannot save extdata integration settings: " + error.getMessage());
            return false;
        }
    }

    static synchronized String writeIfUnchanged(Path file, String expected, String updated) throws IOException {
        Path target = file.toAbsolutePath().normalize();
        if (expected == null || !Files.readString(target, StandardCharsets.UTF_8).equals(expected)) {
            throw new IOException(target + " changed externally; reload before saving");
        }
        Path temporary = Files.createTempFile(target.getParent(), ".cer-integrations-", ".tmp");
        try {
            Files.writeString(temporary, updated, StandardCharsets.UTF_8);
            if (!Files.readString(target, StandardCharsets.UTF_8).equals(expected)) {
                throw new IOException(target + " changed while saving");
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return updated;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String path(String sourceId) {
        return "integrations." + sourceId;
    }
}
