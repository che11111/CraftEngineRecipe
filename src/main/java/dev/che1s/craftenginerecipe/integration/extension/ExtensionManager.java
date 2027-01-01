package dev.che1s.craftenginerecipe.integration.extension;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.category.LocalizedCategoryText;
import dev.che1s.craftenginerecipe.util.CompatibilityWarnings;
import dev.che1s.craftenginerecipe.api.extension.ChestPresentation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSourceProvider;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.gui.ChestPageResolver;
import dev.che1s.craftenginerecipe.i18n.IntegrationText;
import dev.che1s.craftenginerecipe.recipe.io.CustomRecipeLoader;
import dev.che1s.craftenginerecipe.recipe.presentation.RecipePresentation;
import dev.che1s.craftenginerecipe.util.PackagedNameOverrides;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.FilterInputStream;
import java.io.InputStreamReader;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * 从 {@code plugins/CraftEngineRecipe/extensions} 发现可选的配方来源扩展。
 *
 * <p>每个 JAR 使用独立的类加载器，其父加载器为核心插件类加载器。
 * 根据清单元数据选择提供器类，实例化前进行校验，并保留到插件停用。
 * 替换 JAR 后需要重启服务器；关闭 URL 类加载器并不会卸载
 * 已经被提供器引用的类。</p>
 */
public final class ExtensionManager {
    public static final String DIRECTORY_NAME = "extensions";
    public static final String MANIFEST_PROVIDER_CLASS = "CraftEngineRecipe-Provider-Class";
    public static final String MANIFEST_API_VERSION = "CraftEngineRecipe-Api-Version";
    public static final String MANIFEST_MINECRAFT = "CraftEngineRecipe-Minecraft";
    public static final String DEFINITION_RESOURCE = "extension.yml";
    public static final String WORKSTATION_PRESETS_RESOURCE = "workstation-presets.yml";
    public static final String CATEGORY_PRESETS_RESOURCE = "category-presets.yml";

    private final CraftEngineRecipePlugin plugin;
    private final Path directory;
    // 发布新映射时一次性替换，GUI 和异步读取不会看到半加载的扩展集合。
    private volatile Map<String, LoadedExtension> extensions = Map.of();
    private volatile List<UnavailableExtension> unavailable = List.of();
    private volatile Map<String, String> resourcePackOwners = Map.of();
    private final java.util.Set<String> warnedRecipeLayouts = new java.util.HashSet<>();
    private long warningGeneration = Long.MIN_VALUE;
    private List<String> jarFingerprint = List.of();

    public ExtensionManager(CraftEngineRecipePlugin plugin) {
        this.plugin = plugin;
        this.directory = plugin.getDataFolder().toPath().resolve(DIRECTORY_NAME);
    }

    public void load() {
        try {
            Files.createDirectories(this.directory);
            this.load(this.scanJars());
        } catch (IOException error) {
            this.plugin.getLogger().warning("Cannot create extension directory " + this.directory + ": "
                    + error.getMessage());
        }
    }

    /**
     * 仅在扩展目录中的 JAR 集合或内容发生变化时重新加载提供器。
     */
    public boolean refreshIfChanged() {
        try {
            Files.createDirectories(this.directory);
            List<Path> jars = this.scanJars();
            List<String> nextFingerprint = fingerprint(jars);
            if (nextFingerprint.equals(this.jarFingerprint)) return false;
            this.load(jars);
            return true;
        } catch (IOException error) {
            this.plugin.getLogger().warning("Cannot scan extension directory " + this.directory + ": "
                    + error.getMessage());
            return false;
        }
    }

    /** 仅重载配方时也会检查放错目录的 CERWeb，此时无需重新加载来源。 */
    public void checkWebPlugin() {
        try {
            this.scanJars();
        } catch (IOException error) {
            this.plugin.getLogger().warning("Cannot scan extension directory " + this.directory + ": " + error.getMessage());
        }
    }

    private List<Path> scanJars() throws IOException {
        try (var paths = Files.list(this.directory)) {
            List<Path> extensions = paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
            var server = this.plugin.getServer();
            Path plugins = server.getPluginsFolder().toPath();
            String updateFolder = server.getUpdateFolder();
            Path updates = updateFolder == null || updateFolder.isBlank() ? null : server.getUpdateFolderFile().toPath();
            return WebPluginInstaller.separate(extensions, plugins, updates, this.plugin.getLogger());
        }
    }

    private void load(List<Path> jars) throws IOException {
        Map<String, LoadedExtension> loaded = new LinkedHashMap<>();
        List<UnavailableExtension> unavailableExtensions = new ArrayList<>();
        Map<String, String> owners = new LinkedHashMap<>();
        this.jarFingerprint = fingerprint(jars);
        List<Path> selected = selectLatestByCanonicalName(jars);
        if (selected.size() < jars.size()) {
            this.plugin.getLogger().info("Ignoring " + (jars.size() - selected.size())
                    + " shadowed extension JAR(s); only the highest declared version of each "
                    + "canonical extension name is loaded");
        }
        for (Path jar : selected) {
            this.loadJar(jar, loaded, unavailableExtensions, owners);
        }
        List<LoadedExtension> previous = List.copyOf(this.extensions.values());
        this.extensions = Collections.unmodifiableMap(new LinkedHashMap<>(loaded));
        this.unavailable = List.copyOf(unavailableExtensions);
        this.resourcePackOwners = Collections.unmodifiableMap(new LinkedHashMap<>(owners));
        this.plugin.getLogger().info("Loaded " + this.extensions.size()
                + " CraftEngineRecipe extension(s) from " + this.directory);
        closeLoaders(previous);
    }

    static List<String> fingerprint(List<Path> jars) throws IOException {
        List<String> values = new ArrayList<>(jars.size());
        for (Path jar : jars) {
            values.add(jar.getFileName() + ":" + Files.size(jar) + ":"
                    + Files.getLastModifiedTime(jar).toMillis());
        }
        return List.copyOf(values);
    }

    static List<Path> selectLatestByCanonicalName(List<Path> jars) {
        Map<String, Path> selected = new LinkedHashMap<>();
        for (Path jar : jars) {
            if (jar == null) continue;
            String key = canonicalJarName(jar.getFileName().toString())
                    .toLowerCase(Locale.ROOT);
            Path current = selected.get(key);
            if (current == null || compareCandidates(jar, current) > 0) {
                selected.put(key, jar);
            }
        }
        return List.copyOf(selected.values());
    }

    private static int compareCandidates(Path left, Path right) {
        int versions = compareVersions(declaredVersion(left), declaredVersion(right));
        if (versions != 0) return versions;
        return left.getFileName().toString().compareTo(right.getFileName().toString());
    }

    private static String declaredVersion(Path jar) {
        try {
            String version = readDeclaration(jar).version();
            return version.isBlank() ? versionFromJarName(jar.getFileName().toString()) : version;
        } catch (IOException | InvalidConfigurationException | RuntimeException ignored) {
            return versionFromJarName(jar.getFileName().toString());
        }
    }

    private static String versionFromJarName(String fileName) {
        if (fileName == null) return "";
        var matcher = java.util.regex.Pattern.compile(
                "(?i)_v(\\d[0-9A-Za-z._+-]*)\\.jar$").matcher(fileName);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static ExtensionDeclaration readDeclaration(Path jar)
            throws IOException, InvalidConfigurationException {
        try (JarFile file = new JarFile(jar.toFile(), false)) {
            var entry = file.getJarEntry(DEFINITION_RESOURCE);
            if (entry == null || entry.isDirectory()) return ExtensionDeclaration.EMPTY;
            YamlConfiguration yaml = new YamlConfiguration();
            try (var stream = file.getInputStream(entry)) {
                yaml.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }
            return new ExtensionDeclaration(
                    yaml.getString("id", "").trim(),
                    yaml.getString("version", "").trim(),
                    yaml.getString("requires-cer", "").trim());
        }
    }

    private void loadJar(Path jar, Map<String, LoadedExtension> loaded,
                         List<UnavailableExtension> unavailableExtensions,
                         Map<String, String> owners) {
        URLClassLoader loader = null;
        RecipeSourceProvider provider = null;
        String providerClass = null;
        String id = canonicalJarName(jar.getFileName().toString()).replaceFirst("(?i)\\.jar$", "");
        String displayName = id;
        String version = "unknown";
        try {
            ExtensionDeclaration declaration = readDeclaration(jar);
            if (!declaration.id().isBlank()) id = declaration.id();
            if (!declaration.version().isBlank()) version = declaration.version();
            String coreVersion = this.plugin.getDescription().getVersion();
            if (!versionMatches(coreVersion, declaration.requiresCer())) {
                throw new IllegalArgumentException("extension requires CraftEngineRecipe "
                        + declaration.requiresCer() + " but core is " + coreVersion);
            }
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            String reason = error.getMessage() == null ? error.toString() : error.getMessage();
            unavailableExtensions.add(new UnavailableExtension(id, displayName, jar, version, reason));
            this.plugin.getLogger().warning("Cannot inspect extension " + jar.getFileName() + ": "
                    + reason);
            return;
        }
        try (JarFile file = new JarFile(jar.toFile(), false)) {
            Manifest manifest = file.getManifest();
            if (manifest == null) {
                throw new IllegalArgumentException("missing manifest");
            }
            Attributes attributes = manifest.getMainAttributes();
            providerClass = required(attributes, MANIFEST_PROVIDER_CLASS);
            int apiVersion = integer(attributes, MANIFEST_API_VERSION, -1);
            if (version.equals("unknown")) {
                version = attributes.getValue(Attributes.Name.IMPLEMENTATION_VERSION);
                if (version == null || version.isBlank()) version = "unknown";
            }
            if (apiVersion != RecipeSourceProvider.API_VERSION) {
                throw new IllegalArgumentException("extension API " + apiVersion
                        + " is incompatible with core API " + RecipeSourceProvider.API_VERSION);
            }
            this.checkMinecraftCompatibility(attributes.getValue(MANIFEST_MINECRAFT));

            loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, this.plugin.getClass().getClassLoader());
            Class<?> providerType = Class.forName(providerClass, true, loader);
            if (!RecipeSourceProvider.class.isAssignableFrom(providerType)) {
                throw new IllegalArgumentException(providerClass + " does not implement RecipeSourceProvider");
            }
            provider = (RecipeSourceProvider) providerType.getDeclaredConstructor().newInstance();
            if (provider.requiredApiVersion() != RecipeSourceProvider.API_VERSION) {
                throw new IllegalArgumentException("provider requires API " + provider.requiredApiVersion());
            }
            id = provider.id();
            displayName = provider.displayName();
            if (id == null || !id.matches("[a-z0-9_.-]+")) {
                throw new IllegalArgumentException("invalid provider id: " + id);
            }
            if (loaded.containsKey(id)) {
                throw new IllegalArgumentException("duplicate provider id '" + id + "' in "
                        + loaded.get(id).jar().getFileName());
            }
            ExtensionDefinition definition = this.loadDefinition(loader, jar, id);
            this.registerDefinition(id, jar, definition, owners);
            loaded.put(id, new LoadedExtension(
                    id, jar, loader, provider, version, definition));
        } catch (ReflectiveOperationException | LinkageError | IOException | RuntimeException error) {
            if (loader != null) {
                try {
                    loader.close();
                } catch (IOException ignored) {
                }
            }
            String reason = error.getMessage() == null ? error.toString() : error.getMessage();
            unavailableExtensions.add(new UnavailableExtension(id, displayName, jar, version, reason));
            this.plugin.getLogger().warning("Cannot load extension " + jar.getFileName() + ": "
                    + reason);
        }
    }

    private void checkMinecraftCompatibility(String declaration) {
        if (declaration == null || declaration.isBlank() || declaration.trim().equals("*")) return;
        String current = Bukkit.getBukkitVersion();
        String normalized = current == null ? "" : current.toLowerCase(Locale.ROOT);
        boolean compatible = List.of(declaration.split("\\s*,\\s*")).stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .anyMatch(value -> normalized.equals(value) || normalized.startsWith(value + "-")
                        || normalized.startsWith(value + "."));
        if (!compatible) {
            throw new IllegalArgumentException("Minecraft " + current
                    + " is not listed as compatible by " + declaration);
        }
    }

    private static String required(Attributes attributes, String key) {
        String value = attributes.getValue(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("manifest is missing " + key);
        }
        return value.trim();
    }

    private static int integer(Attributes attributes, String key, int fallback) {
        String value = attributes.getValue(key);
        if (value == null || value.isBlank()) return fallback;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public List<RecipeSourceProvider> providers() {
        return this.extensions.values().stream().map(LoadedExtension::provider).toList();
    }

    public ChestPresentation chestPresentation(DisplayRecipe recipe) {
        if (RecipePresentation.nativePageOverflows(recipe)) return defaultAfterOverflow(recipe);
        ChestPresentation theme = null;
        for (LoadedExtension extension : this.extensions.values()) {
            if (!this.sourceEnabled(extension.id())) continue;
            try {
                var context = new ExtensionSourceContext(this, this.plugin, extension, null);
                theme = extension.provider().chestPresentation(recipe, context);
                if (theme != null) break;
            } catch (RuntimeException | LinkageError error) {
                CompatibilityWarnings.warn("chestPresentation." + extension.id(), error);
            }
        }
        return ChestPageResolver.resolve(recipe, theme, this::warnOverflow);
    }

    public ChestPresentation defaultAfterOverflow(DisplayRecipe recipe) {
        return ChestPageResolver.fallback(recipe, this::warnOverflow);
    }

    private synchronized void warnOverflow(DisplayRecipe recipe, DefaultRecipePage fallback) {
        long generation = this.plugin.recipeIndex().generation();
        if (warningGeneration != generation) {
            warnedRecipeLayouts.clear();
            warningGeneration = generation;
        }
        if (warnedRecipeLayouts.add(recipe.id())) {
            this.plugin.getLogger().warning(this.plugin.lang().text("logs.recipe-layout-overflow",
                    "recipe", recipe.id(), "inputs", String.valueOf(recipe.ingredients().size()),
                    "outputs", String.valueOf(recipe.results().size()), "layout", fallback.id()));
        }
    }

    public List<String> ids() {
        return List.copyOf(this.extensions.keySet());
    }

    public RecipeSourceProvider provider(String id) {
        LoadedExtension extension = this.extensions.get(id);
        return extension == null ? null : extension.provider();
    }

    public String displayName(String id) {
        RecipeSourceProvider provider = this.provider(id);
        return provider == null ? id : provider.displayName();
    }

    public String displayName(String id, String locale) {
        LoadedExtension extension = this.extensions.get(id);
        if (extension == null) return id;
        return extension.definition().localizedName(locale, extension.provider().displayName());
    }

    public String description(String id, String locale) {
        LoadedExtension extension = this.extensions.get(id);
        return extension == null ? ""
                : extension.definition().localizedDescription(locale, "");
    }

    public List<String> supportedLanguages(String id) {
        LoadedExtension extension = this.extensions.get(id);
        return extension == null ? List.of() : extension.definition().supportedLanguages();
    }

    public List<String> integrationButtonIcons(String id) {
        LoadedExtension extension = this.extensions.get(id);
        return extension == null ? List.of() : extension.definition().buttonIcons();
    }

    public List<String> categoryIcons(java.util.function.Predicate<String> matchesNamespace) {
        var icons = new LinkedHashSet<String>();
        for (LoadedExtension extension : this.extensions.values()) {
            for (var preset : extension.definition().categoryPresets()) {
                if (preset.get("icons") instanceof List<?> candidates
                        && matchesNamespace.test(string(preset.get("id")))) {
                    for (Object candidate : candidates) {
                        if (candidate instanceof String icon && !icon.isBlank()) icons.add(icon.trim());
                    }
                }
            }
        }
        return List.copyOf(icons);
    }

    public List<String> workstationFolderIcons(java.util.function.Predicate<String> matchesFolder) {
        var icons = new LinkedHashSet<String>();
        for (LoadedExtension extension : this.extensions.values()) {
            var preset = extension.definition().presentation();
            if (!preset.folderIcons().isEmpty() && matchesFolder.test(preset.folder())) {
                icons.addAll(preset.folderIcons());
            }
        }
        return List.copyOf(icons);
    }

    public LocalizedCategoryText workstationFolderName(String folderId) {
        for (LoadedExtension extension : this.extensions.values()) {
            var presentation = extension.definition().presentation();
            if (folderId.equals(presentation.folder()) && !presentation.folderName().isBlank()) {
                return presentation.folderName();
            }
        }
        return LocalizedCategoryText.emptyText();
    }

    public LocalizedCategoryText workstationFolderLore(String folderId) {
        for (LoadedExtension extension : this.extensions.values()) {
            var presentation = extension.definition().presentation();
            if (folderId.equals(presentation.folder()) && !presentation.folderLore().isBlank()) {
                return presentation.folderLore();
            }
        }
        return LocalizedCategoryText.emptyLines();
    }

    public List<String> resourcePacks(String id) {
        LoadedExtension extension = this.extensions.get(id);
        return extension == null ? List.of() : extension.definition().resourcePacks();
    }

    public List<String> resourcePackIds() {
        LinkedHashSet<String> packs = new LinkedHashSet<>();
        this.extensions.values().forEach(extension ->
                packs.addAll(extension.definition().resourcePacks()));
        return List.copyOf(packs);
    }

    public List<String> languageSources() {
        return this.extensions.values().stream().filter(extension -> !extension.definition().languageSource().isBlank())
                .map(LoadedExtension::id).toList();
    }

    public java.io.InputStream languageResource(String source, String locale) {
        LoadedExtension extension = this.extensions.get(source);
        if (extension == null) extension = this.extensions.values().stream()
                .filter(loaded -> source.equals(loaded.definition().languageSource()))
                .findFirst().orElse(null);
        if (extension == null) return null;
        try {
            return jarResource(extension.jar(), "lang/" + locale + ".yml");
        } catch (IOException error) {
            this.plugin.getLogger().warning("Cannot read language resource lang/" + locale + ".yml from "
                    + extension.jar().getFileName() + ": " + error.getMessage());
            return null;
        }
    }

    static java.io.InputStream jarResource(Path jarPath, String entryName) throws IOException {
        JarFile jar = new JarFile(jarPath.toFile());
        var entry = jar.getJarEntry(entryName);
        if (entry == null || entry.isDirectory()) {
            jar.close();
            return null;
        }
        return new FilterInputStream(jar.getInputStream(entry)) {
            @Override
            public void close() throws IOException {
                try {
                    super.close();
                } finally {
                    jar.close();
                }
            }
        };
    }

    private ExtensionDefinition loadDefinition(URLClassLoader loader, Path jar, String providerId) {
        return loadDefinition(loader, jar, providerId, this.plugin.getLogger());
    }

    static ExtensionDefinition loadDefinition(URLClassLoader loader, Path jar, String providerId,
                                               java.util.logging.Logger logger) {
        try (var stream = loader.getResourceAsStream(DEFINITION_RESOURCE)) {
            if (stream == null) {
                logger.warning("Extension " + jar.getFileName()
                        + " has no " + DEFINITION_RESOURCE + "; using core icon fallback");
                return ExtensionDefinition.EMPTY;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            int schema = yaml.getInt("schema", 1);
            if (schema != 1) {
                throw new IllegalArgumentException("unsupported extension.yml schema " + schema);
            }
            String declaredId = yaml.getString("id", "").trim();
            if (!declaredId.isBlank() && !declaredId.equals(providerId)) {
                throw new IllegalArgumentException("extension.yml id '" + declaredId
                        + "' does not match provider id '" + providerId + "'");
            }
            Map<String, String> names = localizedText(yaml, "names");
            Map<String, String> descriptions = localizedText(yaml, "descriptions");
            List<String> authors = stringList(yaml.get("author", yaml.get("authors")));
            List<String> supportedLanguages = stringList(yaml, "supported-languages").stream()
                    .map(String::toLowerCase)
                    .distinct()
                    .toList();
            String languageSource = yaml.getString("language-source", "").trim();
            if (!languageSource.isBlank() && !languageSource.matches("[a-z0-9_.-]+")) {
                throw new IllegalArgumentException("invalid language-source: " + languageSource);
            }
            List<String> resourcePacks = stringList(yaml, "resource-packs");
            for (String pack : resourcePacks) {
                if (!pack.matches("[a-z0-9_-]+")) {
                    throw new IllegalArgumentException("invalid resource pack id: " + pack);
                }
            }
            List<PluginDependency> dependencies = new ArrayList<>();
            for (Map<?, ?> raw : yaml.getMapList("dependencies.plugins")) {
                String name = string(raw.get("name"));
                if (name.isBlank()) continue;
                dependencies.add(new PluginDependency(
                        name,
                        stringList(raw.get("main-classes")),
                        stringList(raw.get("package-prefixes")),
                        stringList(raw.get("authors")),
                        stringList(raw.get("actual-names")),
                        string(raw.get("version")),
                        bool(raw.get("primary"))));
            }
            List<String> icons = yaml.getStringList("integration-button.icons").stream()
                    .map(String::trim)
                    .filter(value -> !value.isBlank())
                    .filter(value -> value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                    .distinct()
                    .toList();
            IntegrationDefaults integrationDefaults = loadIntegrationDefaults(yaml);
            WorkstationPresentation presentation = loadWorkstationPresets(loader, jar);
            List<Map<String, Object>> categoryPresets = loadCategoryPresets(loader, jar);
            return new ExtensionDefinition(declaredId, names, descriptions, authors,
                    supportedLanguages, languageSource, resourcePacks, dependencies, icons,
                    integrationDefaults, presentation, categoryPresets);
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            throw new IllegalArgumentException("Cannot read " + DEFINITION_RESOURCE + " from "
                    + jar.getFileName() + ": " + error.getMessage(), error);
        }
    }

    static IntegrationDefaults loadIntegrationDefaults(YamlConfiguration yaml) {
        var section = yaml.getConfigurationSection("integration-defaults");
        if (section == null) return IntegrationDefaults.EMPTY;
        String mode = section.getString("mode", "").trim().toLowerCase(Locale.ROOT);
        if (!mode.isBlank() && !List.of("ask", "enabled", "disabled").contains(mode)) {
            throw new IllegalArgumentException("invalid integration-defaults.mode: " + mode);
        }
        Map<String, Object> options = new LinkedHashMap<>();
        Map<String, List<String>> comments = new LinkedHashMap<>();
        for (String key : section.getKeys(true)) {
            List<String> description = section.getComments(key);
            if (!description.isEmpty()) comments.put(key, description);
            if (key.equals("mode") || section.isConfigurationSection(key)) continue;
            Object value = section.get(key);
            if (!(value instanceof String || value instanceof Boolean)) {
                throw new IllegalArgumentException("integration-defaults." + key + " must be a string or boolean");
            }
            options.put(key, value);
        }
        return new IntegrationDefaults(mode, options, comments);
    }

    public WorkstationTitleStyle workstationTitleStyle(String stationId, String locale) {
        if (stationId == null || stationId.isBlank()) return WorkstationTitleStyle.DEFAULT;
        WorkstationPresentation best = null;
        int bestLength = -1;
        for (LoadedExtension extension : this.extensions.values()) {
            WorkstationPresentation presentation = extension.definition().presentation();
            for (String prefix : presentation.stationPrefixes()) {
                if (stationId.startsWith(prefix) && prefix.length() > bestLength) {
                    best = presentation;
                    bestLength = prefix.length();
                }
            }
        }
        return best == null ? WorkstationTitleStyle.DEFAULT : best.style(locale);
    }

    static WorkstationPresentation loadWorkstationPresets(URLClassLoader loader, Path jar) {
        try (var stream = loader.getResourceAsStream(WORKSTATION_PRESETS_RESOURCE)) {
            if (stream == null) return WorkstationPresentation.EMPTY;
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            int schema = yaml.getInt("schema");
            if (schema != 2) {
                throw new IllegalArgumentException("unsupported workstation-presets.yml schema " + schema);
            }
            List<String> navigation = yaml.getMapList("navigation").stream()
                    .map(value -> string(value.get("id")))
                    .filter(value -> !value.isBlank())
                    .distinct()
                    .toList();
            List<String> prefixes = yaml.getStringList("presentation.station-prefixes").stream()
                    .map(String::trim)
                    .filter(value -> !value.isBlank())
                    .distinct()
                    .toList();
            Map<String, WorkstationTitleStyle> styles = new LinkedHashMap<>();
            var section = yaml.getConfigurationSection("presentation.styles");
            if (section != null) {
                for (String key : section.getKeys(false)) {
                    String path = key + ".";
                    styles.put(key.toLowerCase(Locale.ROOT), new WorkstationTitleStyle(
                            section.getBoolean(path + "remove-spaces", false),
                            section.getBoolean(path + "bold", false)));
                }
            }
            var folder = yaml.getConfigurationSection("folder");
            if (yaml.contains("folder") && folder == null) {
                throw new IllegalArgumentException("folder must contain a folder.id");
            }
            String folderId = folder == null ? "" : folder.getString("id", "");
            List<String> folderIcons = folder == null ? List.of() : folder.getStringList("icons");
            if (folder != null && !folder.getString("icon", "").isBlank()) {
                var icons = new ArrayList<String>();
                icons.add(folder.getString("icon"));
                icons.addAll(folderIcons);
                folderIcons = icons.stream().distinct().toList();
            }
            return new WorkstationPresentation(navigation, prefixes, styles, folderId, folderIcons,
                    LocalizedCategoryText.text(folder == null ? null : localizedValue(folder, "name")),
                    LocalizedCategoryText.lines(folder == null ? null : localizedValue(folder, "lore")));
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            throw new IllegalArgumentException("Cannot read " + WORKSTATION_PRESETS_RESOURCE + " from "
                    + jar.getFileName() + ": " + error.getMessage(), error);
        }
    }

    private static Object localizedValue(org.bukkit.configuration.ConfigurationSection section, String key) {
        var localized = section.getConfigurationSection(key);
        return localized == null ? section.get(key) : localized.getValues(false);
    }

    private static List<Map<String, Object>> loadCategoryPresets(URLClassLoader loader, Path jar) {
        try (var stream = loader.getResourceAsStream(CATEGORY_PRESETS_RESOURCE)) {
            if (stream == null) return List.of();
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            int schema = yaml.getInt("schema", 1);
            if (schema != 1) {
                throw new IllegalArgumentException("unsupported category-presets.yml schema " + schema);
            }
            List<Map<String, Object>> presets = new ArrayList<>();
            for (Map<?, ?> raw : yaml.getMapList("presets")) {
                Map<String, Object> copied = new LinkedHashMap<>();
                raw.forEach((key, value) -> copied.put(String.valueOf(key), value));
                if (!string(copied.get("id")).isBlank()) presets.add(Map.copyOf(copied));
            }
            return List.copyOf(presets);
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            throw new IllegalArgumentException("Cannot read " + CATEGORY_PRESETS_RESOURCE + " from "
                    + jar.getFileName() + ": " + error.getMessage(), error);
        }
    }

    public String suggestedFolder(boolean workstation, String id) {
        String folder = "";
        int best = -1;
        for (LoadedExtension extension : this.extensions.values()) {
            if (workstation) {
                var presentation = extension.definition().presentation();
                if (presentation.navigation().contains(id)) return presentation.folder();
                for (String prefix : presentation.stationPrefixes()) {
                    if (id.startsWith(prefix) && prefix.length() > best) {
                        best = prefix.length();
                        folder = presentation.folder();
                    }
                }
            } else {
                for (var preset : extension.definition().categoryPresets()) {
                    if (id.equals(preset.get("id"))) return string(preset.get("folder"));
                }
            }
        }
        return folder;
    }

    public List<BundledCategoryPreset> bundledCategoryPresets() {
        List<BundledCategoryPreset> presets = new ArrayList<>();
        for (LoadedExtension extension : this.extensions.values()) {
            for (Map<String, Object> definition : extension.definition().categoryPresets()) {
                presets.add(new BundledCategoryPreset(extension.id(), canonicalJarName(
                        extension.jar().getFileName().toString()),
                        definition));
            }
        }
        return List.copyOf(presets);
    }

    public List<ManagedWorkstationPreset> workstationPresets() {
        List<ManagedWorkstationPreset> presets = new ArrayList<>();
        for (LoadedExtension extension : this.extensions.values()) {
            if (!this.isActive(extension)) continue;
            for (String id : extension.definition().presentation().navigation()) {
                presets.add(new ManagedWorkstationPreset(id, canonicalJarName(
                        extension.jar().getFileName().toString())));
            }
        }
        return List.copyOf(presets);
    }

    public java.util.Set<String> activeManagedJarNames() {
        java.util.LinkedHashSet<String> jars = new java.util.LinkedHashSet<>();
        for (LoadedExtension extension : this.extensions.values()) {
            if (this.isActive(extension)) {
                jars.add(canonicalJarName(extension.jar().getFileName().toString()));
            }
        }
        return java.util.Set.copyOf(jars);
    }

    /**
     * 查找拥有合成器的已启用扩展；显式导航条目优先于展示前缀，
     * 多个扩展之间以匹配前缀最长者优先。
     */
    public String managedByForWorkstation(String stationId) {
        return this.workstationOwner(stationId, true);
    }

    /** 查询包含已停用扩展在内的归属，避免重新加入这些扩展发现的合成器。 */
    public String configuredOwnerForWorkstation(String stationId) {
        if (CerAddress.WORLDGEN_STATION.equals(stationId)) {
            String active = this.managedByForWorkstation(stationId);
            if (!active.isBlank()) return active;
        }
        return this.workstationOwner(stationId, false);
    }

    private String workstationOwner(String stationId, boolean activeOnly) {
        if (stationId == null || stationId.isBlank()) return "";
        String explicit = "";
        Map<String, List<String>> prefixes = new LinkedHashMap<>();
        for (LoadedExtension extension : this.extensions.values()) {
            if (activeOnly && !this.isActive(extension)) continue;
            if (extension.definition().presentation().navigation().contains(stationId)) {
                if (CerAddress.WORLDGEN_STATION.equals(stationId) && extension.id().equals("minecraft_worldgen")) {
                    return canonicalJarName(extension.jar().getFileName().toString());
                }
                if (explicit.isBlank()) {
                    explicit = canonicalJarName(extension.jar().getFileName().toString());
                }
            }
            if (!extension.definition().presentation().stationPrefixes().isEmpty()) {
                prefixes.put(canonicalJarName(extension.jar().getFileName().toString()),
                        extension.definition().presentation().stationPrefixes());
            }
        }
        return !explicit.isBlank() ? explicit : longestMatchingPrefixOwner(stationId, prefixes);
    }

    static String longestMatchingPrefixOwner(String stationId,
                                             Map<String, ? extends Collection<String>> prefixesByJar) {
        if (stationId == null || prefixesByJar == null) return "";
        String owner = "";
        int longest = -1;
        for (var entry : prefixesByJar.entrySet()) {
            for (String prefix : entry.getValue()) {
                if (prefix != null && !prefix.isBlank() && stationId.startsWith(prefix)
                        && prefix.length() > longest) {
                    owner = entry.getKey();
                    longest = prefix.length();
                }
            }
        }
        return owner;
    }

    /**
     * 移除发布版本后缀，保留稳定的扩展文件名，
     * 供受管分类和合成器的归属标记使用。
     */
    static String canonicalJarName(String fileName) {
        if (fileName == null || fileName.isBlank()) return "";
        return fileName.trim().replaceFirst(
                "(?i)(?:_v\\d[0-9A-Za-z._+-]*)?\\.jar$", ".jar");
    }

    public String bundledCategoryOwner(String namespace) {
        for (LoadedExtension extension : this.extensions.values()) {
            for (Map<String, Object> definition : extension.definition().categoryPresets()) {
                if (namespace != null && namespace.equals(string(definition.get("id")))) {
                    return canonicalJarName(extension.jar().getFileName().toString());
                }
            }
        }
        return "";
    }

    private boolean isActive(LoadedExtension extension) {
        return effectiveMode(extension.id())
                == dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.ENABLED
                && this.installationProblem(extension.provider()) == null;
    }

    private static Map<String, String> localizedText(YamlConfiguration yaml, String path) {
        var section = yaml.getConfigurationSection(path);
        if (section == null) return Map.of();
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
        for (String locale : section.getKeys(false)) {
            String text = section.getString(locale);
            if (text != null && !text.isBlank()) values.put(locale, text.trim());
        }
        return Map.copyOf(values);
    }

    private static List<String> stringList(YamlConfiguration yaml, String path) {
        return yaml.getStringList(path).stream()
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
    }

    private static List<String> stringList(Object value) {
        if (value instanceof Collection<?> collection) {
            return collection.stream().map(ExtensionManager::string)
                    .filter(text -> !text.isBlank()).distinct().toList();
        }
        String text = string(value);
        return text.isBlank() ? List.of() : List.of(text);
    }

    private static String string(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static boolean bool(Object value) {
        return value instanceof Boolean bool ? bool : Boolean.parseBoolean(string(value));
    }

    public LoadedExtension extension(String id) {
        return this.extensions.get(id);
    }

    /**
     * 收集已安装来源扩展内置的语言回退值；扩展仅应提供来源资源包缺失的键，
     * 核心会在应用来源翻译后再补入这些值。
     */
    public Map<String, Map<String, String>> itemNameOverrides() {
        return this.readItemNameOverrides(this.itemNameOverrideJars());
    }

    /** 将翻译任务交给异步工作线程前，先在全局调度器上采集快照。 */
    public List<Path> itemNameOverrideJars() {
        return this.extensions.values().stream().map(LoadedExtension::jar).toList();
    }

    /** 仅独立打开并读取 JAR 文件，不访问可变的提供器或类加载器状态。 */
    public Map<String, Map<String, String>> readItemNameOverrides(List<Path> jars) {
        Map<String, Map<String, String>> merged = new LinkedHashMap<>();
        for (Path jar : List.copyOf(jars)) {
            try {
                Map<String, Map<String, String>> values = PackagedNameOverrides.readJar(
                        jar, "item-name-overrides/default.json");
                for (var locale : values.entrySet()) {
                    merged.computeIfAbsent(locale.getKey(), ignored -> new LinkedHashMap<>())
                            .putAll(locale.getValue());
                }
            } catch (IOException | RuntimeException error) {
                this.plugin.getLogger().warning("Cannot read item name overrides from "
                        + jar.getFileName() + ": " + error.getMessage());
            }
        }
        Map<String, Map<String, String>> immutable = new LinkedHashMap<>();
        merged.forEach((locale, values) -> immutable.put(locale, Map.copyOf(values)));
        return Map.copyOf(immutable);
    }

    public Plugin requiredPlugin(RecipeSourceProvider provider) {
        if (provider == null || this.installationProblem(provider.id()) != null) return null;
        LoadedExtension extension = this.extensions.get(provider.id());
        if (extension != null) {
            PluginDependency primary = extension.definition().pluginDependencies().stream()
                    .filter(PluginDependency::primary).findFirst().orElse(null);
            if (primary != null) return Bukkit.getPluginManager().getPlugin(primary.name());
        }
        String name = provider.requiredPluginName();
        if (name == null || name.isBlank()) return null;
        Plugin source = Bukkit.getPluginManager().getPlugin(name);
        if (source == null || !source.isEnabled() || source.getDescription() == null) return null;
        String expectedMain = provider.requiredPluginMainClass();
        if (expectedMain != null && !expectedMain.isBlank()
                && List.of(expectedMain.split("\\s*,\\s*")).stream()
                .noneMatch(value -> value.equals(source.getDescription().getMain()))) {
            return null;
        }
        return source;
    }

    public boolean isInstalled(RecipeSourceProvider provider) {
        return this.installationProblem(provider) == null;
    }

    public String installationProblem(RecipeSourceProvider provider) {
        return provider == null ? "Provider is unavailable" : this.installationProblem(provider.id());
    }

    public String installationProblem(String id) {
        LoadedExtension extension = this.extensions.get(id);
        if (extension == null) return "Extension is not loaded";
        for (PluginDependency dependency : extension.definition().pluginDependencies()) {
            String problem = this.dependencyProblem(dependency);
            if (problem != null) return problem;
        }
        RecipeSourceProvider provider = extension.provider();
        String name = provider.requiredPluginName();
        if (name == null || name.isBlank()) return null;
        Plugin source = Bukkit.getPluginManager().getPlugin(name);
        if (source == null || !source.isEnabled() || source.getDescription() == null) {
            return "Required plugin " + name + " is missing or disabled";
        }
        String expectedMain = provider.requiredPluginMainClass();
        if (expectedMain != null && !expectedMain.isBlank()
                && List.of(expectedMain.split("\\s*,\\s*")).stream()
                .noneMatch(value -> value.equals(source.getDescription().getMain()))) {
            return "Plugin " + name + " has main class " + source.getDescription().getMain()
                    + " instead of " + expectedMain;
        }
        return null;
    }

    private String dependencyProblem(PluginDependency dependency) {
        Plugin source = Bukkit.getPluginManager().getPlugin(dependency.name());
        if (source == null || !source.isEnabled() || source.getDescription() == null) {
            return "Required plugin " + dependency.name() + " is missing or disabled";
        }
        String main = source.getDescription().getMain();
        if (!dependency.mainClasses().isEmpty()
                && dependency.mainClasses().stream().noneMatch(main::equals)) {
            return "Plugin " + dependency.name() + " has main class " + main
                    + " instead of " + dependency.mainClasses();
        }
        if (!dependency.packagePrefixes().isEmpty()
                && dependency.packagePrefixes().stream().noneMatch(main::startsWith)) {
            return "Plugin " + dependency.name() + " main class " + main
                    + " is outside " + dependency.packagePrefixes();
        }
        if (!dependency.authors().isEmpty()
                && dependency.authors().stream().noneMatch(expected ->
                source.getDescription().getAuthors().stream().anyMatch(expected::equalsIgnoreCase))) {
            return "Plugin " + dependency.name() + " authors "
                    + source.getDescription().getAuthors() + " do not match "
                    + dependency.authors();
        }
        if (!dependency.actualNames().isEmpty()
                && dependency.actualNames().stream().noneMatch(source.getName()::equalsIgnoreCase)) {
            return "Plugin alias " + dependency.name() + " resolves to actual plugin "
                    + source.getName() + " instead of " + dependency.actualNames();
        }
        String actualVersion = source.getDescription().getVersion();
        if (!versionMatches(actualVersion, dependency.version())) {
            return "Plugin " + dependency.name() + " version " + actualVersion
                    + " does not satisfy " + dependency.version();
        }
        return null;
    }

    static boolean versionMatches(String actual, String constraint) {
        if (constraint == null || constraint.isBlank() || constraint.trim().equals("*")) return true;
        if (actual == null || actual.isBlank()) return false;
        for (String part : constraint.trim().split("\\s+")) {
            String operator = "=";
            String expected = part;
            for (String candidate : List.of(">=", "<=", ">", "<", "=")) {
                if (part.startsWith(candidate)) {
                    operator = candidate;
                    expected = part.substring(candidate.length());
                    break;
                }
            }
            int comparison = compareVersions(actual, expected);
            boolean matches = switch (operator) {
                case ">=" -> comparison >= 0;
                case "<=" -> comparison <= 0;
                case ">" -> comparison > 0;
                case "<" -> comparison < 0;
                default -> comparison == 0;
            };
            if (!matches) return false;
        }
        return true;
    }

    static int compareVersions(String left, String right) {
        String[] leftVersion = normalizedVersion(left).split("\\+", 2)[0].split("-", 2);
        String[] rightVersion = normalizedVersion(right).split("\\+", 2)[0].split("-", 2);
        String[] leftParts = leftVersion[0].split("\\.");
        String[] rightParts = rightVersion[0].split("\\.");
        int length = Math.max(leftParts.length, rightParts.length);
        for (int index = 0; index < length; index++) {
            int leftValue = index < leftParts.length ? leadingInteger(leftParts[index]) : 0;
            int rightValue = index < rightParts.length ? leadingInteger(rightParts[index]) : 0;
            int result = Integer.compare(leftValue, rightValue);
            if (result != 0) return result;
        }
        String leftQualifier = releaseEquivalentQualifier(
                leftVersion.length > 1 ? leftVersion[1] : "");
        String rightQualifier = releaseEquivalentQualifier(
                rightVersion.length > 1 ? rightVersion[1] : "");
        if (leftQualifier.isEmpty() && rightQualifier.isEmpty()) return 0;
        if (leftQualifier.isEmpty()) return 1;
        if (rightQualifier.isEmpty()) return -1;
        String[] leftIdentifiers = qualifierIdentifiers(leftQualifier);
        String[] rightIdentifiers = qualifierIdentifiers(rightQualifier);
        int qualifierLength = Math.max(leftIdentifiers.length, rightIdentifiers.length);
        for (int index = 0; index < qualifierLength; index++) {
            if (index >= leftIdentifiers.length) return -1;
            if (index >= rightIdentifiers.length) return 1;
            String leftIdentifier = leftIdentifiers[index];
            String rightIdentifier = rightIdentifiers[index];
            boolean leftNumeric = leftIdentifier.chars().allMatch(Character::isDigit);
            boolean rightNumeric = rightIdentifier.chars().allMatch(Character::isDigit);
            int result;
            if (leftNumeric && rightNumeric) {
                result = Integer.compare(
                        leadingInteger(leftIdentifier), leadingInteger(rightIdentifier));
            } else if (leftNumeric != rightNumeric) {
                result = leftNumeric ? -1 : 1;
            } else {
                result = leftIdentifier.compareTo(rightIdentifier);
            }
            if (result != 0) return result;
        }
        return 0;
    }

    private static String[] qualifierIdentifiers(String value) {
        return value.replaceAll("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)", ".").split("[.-]+");
    }

    private static String releaseEquivalentQualifier(String qualifier) {
        String normalized = qualifier == null ? "" : qualifier.trim().toLowerCase(Locale.ROOT);
        return List.of("stable", "release", "final", "snapshot").contains(normalized)
                ? "" : normalized;
    }

    private static String normalizedVersion(String version) {
        String value = version == null ? "" : version.trim().toLowerCase(Locale.ROOT);
        int start = 0;
        while (start < value.length() && !Character.isDigit(value.charAt(start))) start++;
        return start == value.length() ? "0" : value.substring(start);
    }

    private static int leadingInteger(String part) {
        int end = 0;
        while (end < part.length() && Character.isDigit(part.charAt(end))) end++;
        if (end == 0) return 0;
        try {
            return Integer.parseInt(part.substring(0, end));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public List<UnavailableExtension> unavailableExtensions() {
        List<UnavailableExtension> values = new ArrayList<>(this.unavailable);
        for (LoadedExtension extension : this.extensions.values()) {
            String problem = this.installationProblem(extension.provider());
            if (problem == null) continue;
            values.add(new UnavailableExtension(extension.id(), extension.provider().displayName(),
                    extension.jar(), extension.version(), problem));
        }
        return List.copyOf(values);
    }

    public SourceContext context(Plugin source) {
        return this.context(null, source);
    }

    public SourceContext context(String id, Plugin source) {
        LoadedExtension extension = this.extensions.get(id);
        if (extension == null) throw new IllegalArgumentException("Unknown extension: " + id);
        return new ExtensionSourceContext(this, this.plugin, extension, source);
    }

    public boolean isPromptable(String id) {
        LoadedExtension extension = this.extensions.get(id);
        if (extension == null) return false;
        String configured = extension.definition().integrationDefaults().mode();
        if (!configured.isBlank()) return configured.equals("ask");
        return extension.provider().promptable();
    }

    public boolean sourceEnabled(String sourceId) {
        RecipeSourceProvider provider = this.provider(sourceId);
        if (provider == null) return false;
        return this.effectiveMode(sourceId) == dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.ENABLED;
    }

    public dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode effectiveMode(String sourceId) {
        RecipeSourceProvider provider = this.provider(sourceId);
        if (provider == null) return dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.DISABLED;
        if (this.plugin.integrations().isConfigured(sourceId)) {
            return this.plugin.integrations().mode(sourceId);
        }
        return defaultMode(sourceId);
    }

    public dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode defaultMode(String sourceId) {
        LoadedExtension extension = this.extensions.get(sourceId);
        if (extension == null) {
            return dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.ASK;
        }
        String declared = extension.definition().integrationDefaults().mode();
        String mode = declared.isBlank() ? extension.provider().defaultMode() : declared;
        return switch (mode.toLowerCase(Locale.ROOT)) {
            case "enabled" -> dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.ENABLED;
            case "disabled" -> dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.DISABLED;
            default -> dev.che1s.craftenginerecipe.config.IntegrationSettings.Mode.ASK;
        };
    }

    public IntegrationDefaults integrationDefaults(String sourceId) {
        LoadedExtension extension = this.extensions.get(sourceId);
        return extension == null ? IntegrationDefaults.EMPTY
                : extension.definition().integrationDefaults();
    }

    public boolean integrationOption(String sourceId, String option, boolean fallback) {
        return this.integrationDefaults(sourceId).option(option, fallback);
    }

    public static String minecraftVersion() {
        String version = normalizeMinecraftVersion(Bukkit.getMinecraftVersion());
        return version == null ? java.util.Objects.requireNonNullElse(
                normalizeMinecraftVersion(Bukkit.getBukkitVersion()), "unknown") : version;
    }

    /** 旧Paper有时返回Bukkit版本后缀，扩展清单与资源文件只使用游戏版本。 */
    static String normalizeMinecraftVersion(String version) {
        if (version == null || version.isBlank()) return null;
        var match = java.util.regex.Pattern.compile("^(\\d+\\.\\d+(?:\\.\\d+)?)(?:[-+ ].*)?$")
                .matcher(version.trim());
        return match.matches() ? match.group(1) : null;
    }

    public void close() {
        List<LoadedExtension> loaded = new ArrayList<>(this.extensions.values());
        this.extensions = Map.of();
        this.unavailable = List.of();
        this.resourcePackOwners = Map.of();
        closeLoaders(loaded);
    }

    private void closeLoaders(Collection<LoadedExtension> extensions) {
        for (LoadedExtension extension : extensions) {
            try {
                extension.loader().close();
            } catch (IOException error) {
                this.plugin.getLogger().warning("Cannot close extension loader for "
                        + extension.jar().getFileName() + ": " + error.getMessage());
            }
        }
    }

    private void registerDefinition(String id, Path jar, ExtensionDefinition definition,
                                    Map<String, String> owners) throws IOException {
        String jarName = jar.getFileName().toString();
        for (String pack : definition.resourcePacks()) {
            String previous = owners.get(pack);
            if (previous != null && !previous.equals(jarName)) {
                Path previousJar = this.directory.resolve(previous);
                if (!sameResourcePackContents(previousJar, jar, pack)) {
                    throw new IllegalArgumentException("resource pack '" + pack + "' from extension " + id
                            + " differs from the copy in " + previous);
                }
            }
        }
        definition.resourcePacks().forEach(pack -> owners.putIfAbsent(pack, jarName));
    }

    static boolean sameResourcePackContents(Path firstJar, Path secondJar, String pack) throws IOException {
        Map<String, String> first = resourcePackContents(firstJar, pack);
        return !first.isEmpty() && first.equals(resourcePackContents(secondJar, pack));
    }

    private static Map<String, String> resourcePackContents(Path jarPath, String pack) throws IOException {
        String prefix = "resourcepack/" + pack + "/";
        Map<String, String> contents = new HashMap<>();
        try (JarFile jar = new JarFile(jarPath.toFile(), false)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) continue;
                try (var input = jar.getInputStream(entry)) {
                    contents.put(entry.getName().substring(prefix.length()),
                            java.util.HexFormat.of().formatHex(sha256(input.readAllBytes())));
                }
            }
        }
        return Map.copyOf(contents);
    }

    private static byte[] sha256(byte[] content) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(content);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    public record LoadedExtension(String id, Path jar, URLClassLoader loader,
                                  RecipeSourceProvider provider, String version,
                                  ExtensionDefinition definition) {
    }

    private record ExtensionDeclaration(String id, String version, String requiresCer) {
        private static final ExtensionDeclaration EMPTY =
                new ExtensionDeclaration("", "", "");
    }

    public record ExtensionDefinition(String id, Map<String, String> names,
                                      Map<String, String> descriptions, List<String> authors,
                                      List<String> supportedLanguages,
                                      String languageSource, List<String> resourcePacks,
                                      List<PluginDependency> pluginDependencies,
                                      List<String> buttonIcons,
                                      IntegrationDefaults integrationDefaults,
                                      WorkstationPresentation presentation,
                                      List<Map<String, Object>> categoryPresets) {
        public static final ExtensionDefinition EMPTY = new ExtensionDefinition(
                "", Map.of(), Map.of(), List.of(), List.of(), "",
                List.of(), List.of(), List.of(), IntegrationDefaults.EMPTY,
                WorkstationPresentation.EMPTY, List.of());

        public ExtensionDefinition {
            names = Map.copyOf(names);
            descriptions = Map.copyOf(descriptions);
            authors = List.copyOf(authors);
            supportedLanguages = List.copyOf(supportedLanguages);
            languageSource = languageSource == null ? "" : languageSource.trim();
            resourcePacks = List.copyOf(resourcePacks);
            pluginDependencies = List.copyOf(pluginDependencies);
            buttonIcons = List.copyOf(buttonIcons);
            integrationDefaults = integrationDefaults == null
                    ? IntegrationDefaults.EMPTY : integrationDefaults;
            presentation = presentation == null ? WorkstationPresentation.EMPTY : presentation;
            categoryPresets = List.copyOf(categoryPresets);
        }

        public String localizedName(String locale, String fallback) {
            return localized(names, locale, fallback);
        }

        public String localizedDescription(String locale, String fallback) {
            return localized(descriptions, locale, fallback);
        }

        private static String localized(Map<String, String> values, String locale, String fallback) {
            if (values.isEmpty()) return fallback;
            if (locale == null || locale.isBlank()) {
                return values.getOrDefault("en_US", fallback);
            }
            String exact = values.get(locale);
            if (exact != null) return exact;
            String language = locale.split("_", 2)[0].toLowerCase(Locale.ROOT);
            String matched = values.entrySet().stream()
                    .filter(entry -> entry.getKey().toLowerCase(Locale.ROOT).startsWith(language + "_"))
                    .map(Map.Entry::getValue)
                    .findFirst().orElse(null);
            return matched == null ? values.getOrDefault("en_US", fallback) : matched;
        }
    }

    public record IntegrationDefaults(String mode, Map<String, ?> options, Map<String, List<String>> comments) {
        public static final IntegrationDefaults EMPTY = new IntegrationDefaults("", Map.of());

        public IntegrationDefaults(String mode, Map<String, ?> options) {
            this(mode, options, Map.of());
        }

        public IntegrationDefaults {
            comments = Map.copyOf(comments);
            mode = mode == null ? "" : mode.trim().toLowerCase(Locale.ROOT);
            options = Map.copyOf(options);
        }

        public boolean option(String name, boolean fallback) {
            return name != null && this.options.get(name) instanceof Boolean value ? value : fallback;
        }

        public String option(String name, String fallback) {
            return name != null && this.options.get(name) instanceof String value ? value : fallback;
        }
    }

    public record WorkstationPresentation(List<String> navigation, List<String> stationPrefixes,
                                          Map<String, WorkstationTitleStyle> styles, String folder,
                                          List<String> folderIcons, LocalizedCategoryText folderName,
                                          LocalizedCategoryText folderLore) {
        public WorkstationPresentation(List<String> navigation, List<String> stationPrefixes,
                                      Map<String, WorkstationTitleStyle> styles, String folder,
                                      List<String> folderIcons) {
            this(navigation, stationPrefixes, styles, folder, folderIcons,
                    LocalizedCategoryText.emptyText(), LocalizedCategoryText.emptyLines());
        }

        public WorkstationPresentation(List<String> navigation, List<String> stationPrefixes,
                                      Map<String, WorkstationTitleStyle> styles, String folder) {
            this(navigation, stationPrefixes, styles, folder, List.of());
        }

        public WorkstationPresentation(List<String> navigation, List<String> stationPrefixes, Map<String, WorkstationTitleStyle> styles) {
            this(navigation, stationPrefixes, styles, "");
        }
        public static final WorkstationPresentation EMPTY =
                new WorkstationPresentation(List.of(), List.of(), Map.of());

        public WorkstationPresentation {
            navigation = List.copyOf(navigation);
            stationPrefixes = List.copyOf(stationPrefixes);
            styles = Map.copyOf(styles);
            folderIcons = List.copyOf(folderIcons);
            folderName = folderName == null ? LocalizedCategoryText.emptyText() : folderName;
            folderLore = folderLore == null ? LocalizedCategoryText.emptyLines() : folderLore;
        }

        public WorkstationTitleStyle style(String locale) {
            String normalized = locale == null ? "" : locale.toLowerCase(Locale.ROOT);
            WorkstationTitleStyle exact = styles.get(normalized);
            if (exact != null) return exact;
            int separator = normalized.indexOf('_');
            String language = separator < 0 ? normalized : normalized.substring(0, separator);
            WorkstationTitleStyle sameLanguage = styles.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(language + "_"))
                    .map(Map.Entry::getValue)
                    .findFirst().orElse(null);
            return sameLanguage == null
                    ? styles.getOrDefault("default", WorkstationTitleStyle.DEFAULT) : sameLanguage;
        }
    }

    public record WorkstationTitleStyle(boolean removeSpaces, boolean bold) {
        public static final WorkstationTitleStyle DEFAULT =
                new WorkstationTitleStyle(false, false);

        public String apply(String title) {
            return !this.removeSpaces || title == null
                    ? title : title.replaceAll("[\\s\\u00A0]+", "");
        }
    }

    public record BundledCategoryPreset(String sourceId, String jarName,
                                        Map<String, Object> definition) {
    }

    public record ManagedWorkstationPreset(String stationId, String jarName) {
    }

    public record PluginDependency(String name, List<String> mainClasses,
                                   List<String> packagePrefixes, List<String> authors,
                                   List<String> actualNames, String version, boolean primary) {
        public PluginDependency {
            mainClasses = List.copyOf(mainClasses);
            packagePrefixes = List.copyOf(packagePrefixes);
            authors = List.copyOf(authors);
            actualNames = List.copyOf(actualNames);
            version = version == null ? "" : version.trim();
        }
    }

    public record UnavailableExtension(String id, String displayName, Path jar, String version,
                                       String reason) {
    }

    private record ExtensionSourceContext(ExtensionManager manager, CraftEngineRecipePlugin core,
                                          LoadedExtension extension, Plugin source)
            implements SourceContext {
        @Override
        public Plugin sourcePlugin() {
            return this.source;
        }

        @Override
        public Path coreDataFolder() {
            return this.core.getDataFolder().toPath();
        }

        @Override
        public Path extensionJar() {
            return this.extension.jar();
        }

        @Override
        public Path extensionDataFolder() {
            Path folder = this.core.getDataFolder().toPath()
                    .resolve("extdata").resolve(this.extension.id());
            try {
                Files.createDirectories(folder);
            } catch (IOException error) {
                throw new IllegalStateException("Cannot create extension data folder " + folder, error);
            }
            return folder;
        }

        @Override
        public String extensionVersion() {
            return this.extension.version();
        }

        @Override
        public String minecraftVersion() {
            return ExtensionManager.minecraftVersion();
        }

        @Override
        public java.util.logging.Logger logger() {
            return this.core.getLogger();
        }

        @Override
        public SourceText text(String integrationId) {
            String source = this.extension.definition().languageSource().equals(integrationId)
                    ? this.extension.id() : integrationId;
            return IntegrationText.of(source, this.core.lang());
        }

        @Override
        public Function<String, String> resourcePackTranslation() {
            return this.core.data()::resourcePackTranslation;
        }

        @Override
        public Function<String, String> itemDisplayName() {
            return this.core.data()::itemDisplayName;
        }

        @Override
        public java.util.Map<String, String> localizedItemNames(String id) {
            return this.core.data().localizedItemNames(id);
        }

        @Override
        public long translationRevision() {
            return this.core.data().translationRevision();
        }

        @Override
        public boolean chinese() {
            return this.core.lang().locale().toLowerCase(Locale.ROOT).startsWith("zh");
        }

        @Override
        public boolean sourceEnabled(String sourceId) {
            return this.manager.sourceEnabled(sourceId);
        }

        @Override
        public boolean sourceOption(String sourceId, String option, boolean fallback) {
            return this.core.integrations().option(sourceId, option, fallback);
        }

        @Override
        public String sourceOption(String sourceId, String option, String fallback) {
            return this.core.integrations().option(sourceId, option, fallback);
        }

        @Override
        public boolean coreOption(String path, boolean fallback) {
            return this.core.getConfig().getBoolean(path, fallback);
        }

        @Override
        public boolean craftEngineDataReady() {
            return this.core.data().isReady();
        }

        @Override
        public long craftEngineDataGeneration() {
            return this.core.data().generation();
        }

        @Override
        public void runOnGlobalThread(Runnable action) {
            this.core.tasks().global(action);
        }

        @Override
        public List<DisplayRecipe> loadRecipes(Path dataFolder) throws IOException {
            return CustomRecipeLoader.allSources(dataFolder).load();
        }

        @Override
        public Function<String, String> coreText() {
            return this.core.lang()::text;
        }
    }
}
