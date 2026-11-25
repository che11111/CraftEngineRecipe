package dev.che1s.craftenginerecipe.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

/** 单次重载使用的只读菜单文档，由所有页面与语言共享。 */
public final class MenuConfigLoader {
    private final Path resources;
    private final Function<String, InputStream> bundled;
    private final Logger logger;
    private final Map<String, List<FileConfiguration>> layouts = new HashMap<>();
    private final Map<String, FileConfiguration> languages = new HashMap<>();

    public MenuConfigLoader(JavaPlugin plugin) {
        this(plugin.getDataFolder().toPath().resolve("resources"), plugin::getResource, plugin.getLogger());
    }

    MenuConfigLoader(Path resources, Function<String, InputStream> bundled, Logger logger) {
        this.resources = resources;
        this.bundled = bundled;
        this.logger = logger;
    }

    /** 文档交给全局线程前，可先完成文件 I/O 和 YAML 解析。 */
    public void prepare(Collection<String> packs, Collection<String> locales) {
        for (String pack : packs) {
            this.layouts(pack);
            for (String locale : locales) this.language(pack, locale);
        }
    }

    public FileConfiguration layout(String pack, MenuView view) {
        String expected = view.name().toLowerCase(Locale.ROOT);
        for (FileConfiguration candidate : this.layouts(pack)) {
            if (candidate.getStringList("pages").stream()
                    .anyMatch(page -> expected.equalsIgnoreCase(page.trim()))) return candidate;
        }
        throw new IllegalStateException("No menu file declares page " + expected);
    }

    public FileConfiguration language(String pack, String locale) {
        return this.languages.computeIfAbsent(pack + "\u0000" + locale,
                ignored -> this.read(pack, "lang/" + locale + ".yml", false));
    }

    private List<FileConfiguration> layouts(String pack) {
        return this.layouts.computeIfAbsent(pack, ignored -> {
            Path directory = this.resources.resolve(pack).resolve("menu");
            List<FileConfiguration> documents = new ArrayList<>();
            if (Files.isDirectory(directory)) {
                try (var paths = Files.list(directory)) {
                    for (Path file : paths.filter(Files::isRegularFile)
                            .filter(MenuConfigLoader::yamlFile).sorted().toList()) {
                        documents.add(this.read(pack, "menu/" + file.getFileName(), true));
                    }
                } catch (IOException error) {
                    throw new IllegalStateException("Cannot list menu files for " + pack, error);
                }
            }
            return List.copyOf(documents);
        });
    }

    private FileConfiguration read(String pack, String relative, boolean required) {
        Path file = this.resources.resolve(pack).resolve(relative);
        String resource = "resources/" + pack + "/" + relative;
        YamlConfiguration document = new YamlConfiguration();
        try {
            try (InputStream input = this.bundled.apply(resource)) {
                if (input != null) YamlDefaultsUpdater.update(file, input);
            }
            if (Files.isRegularFile(file)) {
                document.load(file.toFile());
            } else {
                try (InputStream input = this.bundled.apply(resource)) {
                    if (input == null) {
                        if (required) throw new IOException("Missing " + relative);
                    } else {
                        document.load(new InputStreamReader(input, StandardCharsets.UTF_8));
                    }
                }
            }
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            this.logger.warning("Cannot load menu pack " + pack + " " + relative + ": " + error.getMessage());
            throw new IllegalStateException("Cannot load menu pack " + pack + " " + relative, error);
        }
        return document;
    }

    private static boolean yamlFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yml") || name.endsWith(".yaml");
    }
}
