package dev.che1s.cerweb;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.net.http.HttpClient;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/** 由启动器管理的资源对象，存储在原版客户端 JAR 之外。 */
final class LauncherAssets implements AutoCloseable {
    private final Path cache;
    private final Path launcher;
    private final HttpClient http;
    private final JsonObject objects;
    private final String version;

    LauncherAssets(Path base, String directory, String version, boolean accept) throws IOException, InterruptedException {
        if (!version.matches("[a-zA-Z0-9._-]+")) throw new IOException("Invalid Minecraft version");
        this.version = version;
        cache = base.resolve("cache/assets");
        launcher = directory.isBlank() ? defaultLauncher() : WebDataDirectory.resolveAsset(base, directory);
        http = accept ? HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build() : null;
        try {
            objects = index();
        } catch (IOException | InterruptedException | RuntimeException ex) {
            close();
            throw ex;
        }
    }

    private static Path defaultLauncher() {
        Path home = Path.of(System.getProperty("user.home"));
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("mac")) return home.resolve("Library/Application Support/minecraft");
        String appData = System.getenv("APPDATA");
        if (os.contains("windows") && appData != null) return Path.of(appData, ".minecraft");
        return home.resolve(".minecraft");
    }

    private JsonObject index() throws IOException, InterruptedException {
        // Some launchers store a merged Fabric profile without a separate vanilla directory.
        for (String profile : List.of(version, version + "-Fabric")) {
            Path installed = launcher.resolve("versions").resolve(profile).resolve(profile + ".json");
            if (!Files.isRegularFile(installed)) continue;
            JsonObject index = read(installed).getAsJsonObject("assetIndex");
            if (index != null) {
                String id = index.get("id").getAsString();
                if (id.matches("[a-zA-Z0-9._-]+")) {
                    Path file = launcher.resolve("assets/indexes").resolve(id + ".json");
                    if (Files.isRegularFile(file)) return read(file).getAsJsonObject("objects");
                }
            }
        }
        Path indexFile = cache.resolve("indexes").resolve(version + ".json");
        if (!Files.isRegularFile(indexFile)) {
            if (http == null) return new JsonObject();
            JsonObject index = VanillaAssets.metadata(http, version).getAsJsonObject("assetIndex");
            VanillaAssets.download(http, index, indexFile);
        }
        return read(indexFile).getAsJsonObject("objects");
    }

    private static JsonObject read(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    InputStream open(String key) throws IOException, InterruptedException {
        JsonObject entry = objects.getAsJsonObject(key);
        if (entry == null) return null;
        String hash = entry.get("hash").getAsString();
        if (!hash.matches("[a-f0-9]{40}")) throw new IOException("Invalid Mojang asset hash");
        String object = hash.substring(0, 2) + "/" + hash;
        Path local = launcher.resolve("assets/objects").resolve(object);
        if (Files.isRegularFile(local)) return Files.newInputStream(local);
        Path cached = cache.resolve("objects").resolve(object);
        if (!Files.isRegularFile(cached)) {
            if (http == null) return null;
            VanillaAssets.download(http, "https://resources.download.minecraft.net/" + object,
                    hash, entry.get("size").getAsLong(), cached);
        }
        return Files.newInputStream(cached);
    }

    public void close() {
        if (http != null) http.close();
    }
}
