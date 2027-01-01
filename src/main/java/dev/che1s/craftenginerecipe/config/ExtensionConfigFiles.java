package dev.che1s.craftenginerecipe.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** 只允许打开所选扩展的配置文件；每次保存都再次验证文件位置和原文。 */
public final class ExtensionConfigFiles {
    private final Path root;

    public ExtensionConfigFiles(Path extdata) { this.root = extdata.toAbsolutePath().normalize(); }

    public List<String> list(String id) throws IOException {
        Path dir = directory(id);
        List<String> files = new ArrayList<>();
        try (var entries = Files.list(dir)) {
            entries.filter(ExtensionConfigFiles::isConfig).forEach(p -> files.add(p.getFileName().toString()));
        }
        Path config = dir.resolve("config");
        if (Files.isDirectory(config, NOFOLLOW_LINKS)) {
            try (var entries = Files.walk(config)) {
                entries.filter(ExtensionConfigFiles::isConfig).forEach(p -> files.add(dir.relativize(p).toString()));
            }
        }
        return files.stream().sorted().toList();
    }

    public ExtensionConfigDocument open(String id, String name, boolean chat) throws IOException {
        Path file = resolve(id, name);
        return new ExtensionConfigDocument(file, Files.readString(file), chat);
    }

    public boolean save(String id, String name, ExtensionConfigDocument document) throws IOException {
        Path file = resolve(id, name);
        if (!file.equals(document.file)) throw new IOException();
        String result = document.submitted();
        synchronized (IntegrationSettings.class) {
            if (!Files.readString(file).equals(document.original)) throw new Conflict();
            if (result.equals(document.original)) return false;
            IntegrationSettings.writeIfUnchanged(file, document.original, result);
            return true;
        }
    }

    public static final class Conflict extends IOException {}

    private Path directory(String id) throws IOException {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_.-]*") || !Files.isDirectory(root, NOFOLLOW_LINKS)) throw new IOException();
        Path dir = root.resolve(id);
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw new IOException();
        return dir;
    }

    private Path resolve(String id, String name) throws IOException {
        Path dir = directory(id);
        if (name == null || !list(id).contains(name)) throw new IOException();
        Path target = dir.resolve(name);
        if (!target.toRealPath().equals(dir.toRealPath().resolve(name)) || !isConfig(target)) throw new IOException();
        return target;
    }

    private static boolean isConfig(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return Files.isRegularFile(file, NOFOLLOW_LINKS) && !name.startsWith(".") && !name.contains(".generated.")
                && (name.endsWith(".yml") || name.endsWith(".yaml"));
    }
}
