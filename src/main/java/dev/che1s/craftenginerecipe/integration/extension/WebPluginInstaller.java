package dev.che1s.craftenginerecipe.integration.extension;

import dev.che1s.craftenginerecipe.update.ReleaseVersion;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import java.util.zip.ZipException;

/** Paper 会在 CER 启动前发现 CERWeb；此处为下次完整启动处理放错目录的插件。 */
final class WebPluginInstaller {
    private static final String MAIN = "dev.che1s.cerweb.WebPlugin";
    private static final String RESTART = " Restart the server to let Paper load CERWeb.";

    private WebPluginInstaller() { }

    static synchronized List<Path> separate(List<Path> extensions, Path plugins, Path updates, Logger log) {
        List<Path> providers = new ArrayList<>();
        List<PluginJar> misplaced = new ArrayList<>();
        for (Path path : extensions) {
            try {
                PluginJar jar = inspect(path);
                if (jar != null && jar.recognized()) {
                    misplaced.add(jar);
                    continue;
                }
            } catch (IOException error) {
                log.warning("Cannot inspect " + path + ": " + error.getMessage());
            }
            providers.add(path);
        }
        if (!misplaced.isEmpty()) {
            try {
                install(misplaced, plugins, updates, log);
            } catch (IOException error) {
                log.warning("CERWeb placement: " + error.getMessage());
            }
        }
        return List.copyOf(providers);
    }

    private static void install(List<PluginJar> misplaced, Path plugins, Path updates, Logger log) throws IOException {
        PluginJar latest = misplaced.getFirst();
        for (PluginJar jar : misplaced) {
            if (ReleaseVersion.isNewer(jar.version(), latest.version())) latest = jar;
        }
        for (PluginJar jar : misplaced) {
            if (!jar.equals(latest) && !ReleaseVersion.isNewer(latest.version(), jar.version())
                    && Files.mismatch(jar.path(), latest.path()) != -1) {
                throw new IOException("conflicting CERWeb builds in extensions: " + jar.path() + " and " + latest.path());
            }
        }

        if (updates != null && Files.isDirectory(updates) && (Files.isSameFile(plugins, updates)
                || Files.isSameFile(latest.path().getParent(), updates))) {
            throw new IOException("Paper's update folder must be separate from plugins and CER extensions.");
        }
        PluginJar installed = findInstalled(plugins);
        PluginJar pending = updates != null && Files.isDirectory(updates) ? findInstalled(updates) : null;
        Path destination;
        if (installed == null) {
            if (pending != null) throw new IOException("pending update " + pending.path() + " has no installed CERWeb. Check both files.");
            String fileName = latest.path().getFileName().toString();
            destination = plugins.resolve(fileName.substring(0, fileName.length() - 4) + ".jar");
            Files.move(latest.path(), destination);
        } else {
            if (pending != null) {
                // Paper 按描述文件中的名称匹配插件，然后将现用 JAR 改为更新文件名。
                Path futureName = plugins.resolve(pending.path().getFileName());
                if (Files.exists(futureName, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        && !Files.isSameFile(futureName, installed.path())) {
                    throw new IOException("pending update " + pending.path() + " would overwrite " + futureName
                            + " on restart. Resolve the filename collision before restarting.");
                }
            }
            if (pending != null && !ReleaseVersion.isNewer(latest.version(), pending.version())) {
                discardIdentical(misplaced, pending.path(), log);
                if (Files.exists(latest.path())) log.warning("Keeping scheduled CERWeb " + pending.version() + " at " + pending.path()
                        + ". Check the older, conflicting, or unversioned file " + latest.path() + "." + RESTART);
                return;
            }
            if (!ReleaseVersion.isNewer(latest.version(), installed.version())) {
                discardIdentical(misplaced, installed.path(), log);
                if (Files.exists(latest.path())) log.warning("Keeping installed CERWeb " + installed.version()
                        + " at " + installed.path() + ". Check the older, conflicting, or unversioned file " + latest.path());
                return;
            }
            if (updates == null) throw new IOException("Paper's update folder is disabled. Install " + latest.path() + " with the server stopped.");
            Files.createDirectories(updates);
            destination = pending == null ? updates.resolve(installed.path().getFileName()) : pending.path();
            if (pending == null) Files.move(latest.path(), destination);
            else Files.move(latest.path(), destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        log.info("Moved CERWeb " + latest.version() + " to " + destination + "." + RESTART);
        discardIdentical(misplaced, destination, log);
    }

    private static void discardIdentical(List<PluginJar> misplaced, Path destination, Logger log) throws IOException {
        for (PluginJar jar : misplaced) {
            if (Files.exists(jar.path()) && Files.mismatch(jar.path(), destination) == -1) {
                Files.delete(jar.path());
                log.info("Removed duplicate " + jar.path() + "; identical CERWeb is at " + destination);
            }
        }
    }

    private static PluginJar findInstalled(Path folder) throws IOException {
        PluginJar found = null;
        try (var paths = Files.list(folder)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(candidate -> candidate.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).toList()) {
                PluginJar jar = inspect(path);
                if (jar == null) continue;
                if (!jar.recognized() || found != null) throw new IOException("conflicting CERWeb installation in " + folder + ": " + path);
                found = jar;
            }
        }
        return found;
    }

    private static PluginJar inspect(Path path) throws IOException {
        try (JarFile jar = new JarFile(path.toFile(), false)) {
            var descriptor = jar.getJarEntry("paper-plugin.yml");
            if (descriptor == null) descriptor = jar.getJarEntry("plugin.yml");
            if (descriptor == null) return null;
            var yaml = new YamlConfiguration();
            try (var input = new InputStreamReader(jar.getInputStream(descriptor), StandardCharsets.UTF_8)) {
                yaml.load(input);
            }
            String name = yaml.getString("name");
            if (!"CERWeb".equalsIgnoreCase(name)) return null;
            return new PluginJar(path, yaml.getString("version", ""), "CERWeb".equals(name) && MAIN.equals(yaml.getString("main"))
                    && jar.getJarEntry(MAIN.replace('.', '/') + ".class") != null);
        } catch (ZipException | InvalidConfigurationException invalid) {
            return null;
        }
    }

    private record PluginJar(Path path, String version, boolean recognized) { }
}
