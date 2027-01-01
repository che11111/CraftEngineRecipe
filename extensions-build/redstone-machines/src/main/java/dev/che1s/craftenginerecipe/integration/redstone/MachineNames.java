package dev.che1s.craftenginerecipe.integration.redstone;

import dev.che1s.craftenginerecipe.api.LocalizedText;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Workstation and inventory text must both resolve in the viewer's selected language. */
final class MachineNames {
    private final Map<String, Map<String, String>> translations = new LinkedHashMap<>();
    private final Map<String, String> originalNames = new LinkedHashMap<>();

    static MachineNames fromJar(Path jar, Path overrides) {
        try (var zip = FileSystems.newFileSystem(jar)) {
            return load(zip.getPath("/lang"), overrides);
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot read machine languages from " + jar, error);
        }
    }

    static MachineNames load(Path bundled, Path overrides) throws IOException {
        var result = new MachineNames();
        try (var files = Files.newDirectoryStream(bundled, "*.yml")) {
            for (Path file : files) {
                String filename = file.getFileName().toString();
                String locale = filename.substring(0, filename.length() - ".yml".length());
                var names = read(file);
                if (locale.equals("zh_CN")) result.originalNames.putAll(names);
                Path local = overrides.resolve(filename);
                if (Files.isRegularFile(local)) names.putAll(read(local));
                names.forEach((slug, name) -> result.translations.computeIfAbsent(slug,
                        ignored -> new LinkedHashMap<>()).put(locale, name));
            }
        }
        return result;
    }

    private static Map<String, String> read(Path file) throws IOException {
        var yaml = new YamlConfiguration();
        try (var reader = Files.newBufferedReader(file)) {
            yaml.load(reader);
        } catch (InvalidConfigurationException error) {
            throw new IOException("Cannot read " + file, error);
        }
        var names = new LinkedHashMap<String, String>();
        var stations = yaml.getConfigurationSection("station");
        if (stations != null) stations.getValues(false).forEach((slug, value) -> {
            if (value instanceof String text && !text.isBlank()) names.put(slug, text);
        });
        return names;
    }

    LocalizedText resolve(String slug, Object configured) {
        var defaults = translations.getOrDefault(slug, Map.of());
        if (configured instanceof String text && !text.isBlank()) {
            String name = text.strip();
            // Existing installations store the original Simplified Chinese preset as a scalar.
            return name.equals(originalNames.get(slug)) ? LocalizedText.of(defaults) : LocalizedText.plain(name);
        }
        if (!(configured instanceof Map<?, ?> overrides) || overrides.isEmpty())
            throw new IllegalArgumentException("expected a name or a map of localized names");

        var names = new LinkedHashMap<>(defaults);
        overrides.forEach((locale, value) -> {
            if (!(locale instanceof String key) || key.isBlank() || !(value instanceof String text) || text.isBlank())
                throw new IllegalArgumentException("expected a nonempty locale and name");
            names.put(key, text.strip());
        });
        return LocalizedText.of(names);
    }
}
