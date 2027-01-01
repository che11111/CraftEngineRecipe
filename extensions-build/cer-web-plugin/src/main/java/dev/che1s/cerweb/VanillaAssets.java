package dev.che1s.cerweb;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.HexFormat;

final class VanillaAssets {
    private static final String MANIFEST =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    static Path resolve(Path base, String local, String version, boolean accept) throws Exception {
        if (!local.isBlank()) {
            Path supplied = WebDataDirectory.resolveAsset(base, local);
            if (!Files.isRegularFile(supplied))
                throw new IOException("Missing minecraft-client: " + supplied);
            return supplied;
        }
        if (!version.matches("[a-zA-Z0-9._-]+")) throw new IOException("Invalid Minecraft version");
        Path cache = base.resolve("cache").resolve(version + ".jar");
        if (Files.isRegularFile(cache)) return cache;
        if (!accept) return null;
        Files.createDirectories(cache.getParent());
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()) {
            var manifest = metadata(client, version);
            return download(client, manifest.getAsJsonObject("downloads").getAsJsonObject("client"), cache);
        }
    }

    static JsonObject metadata(HttpClient client, String version) throws IOException, InterruptedException {
        for (var entry : json(client, MANIFEST).getAsJsonArray("versions")) {
            var ref = entry.getAsJsonObject();
            if (version.equals(ref.get("id").getAsString())) return json(client, ref.get("url").getAsString());
        }
        throw new IOException("No official client found for " + version);
    }

    static Path download(HttpClient client, JsonObject metadata, Path file) throws IOException, InterruptedException {
        return download(client, metadata.get("url").getAsString(), metadata.get("sha1").getAsString(),
                metadata.get("size").getAsLong(), file);
    }

    static Path download(HttpClient client, String url, String hash, long size, Path file)
            throws IOException, InterruptedException {
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "asset-", ".part");
        try {
            MessageDigest sha1 = sha1();
            try (var input = new DigestInputStream(open(client, url), sha1)) {
                Files.copy(input, temp, StandardCopyOption.REPLACE_EXISTING);
            }
            if (Files.size(temp) != size || !HexFormat.of().formatHex(sha1.digest()).equals(hash))
                throw new IOException("Minecraft asset failed Mojang's size/digest check");
            return Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static MessageDigest sha1() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** 仅缓存已公开头颅物品实际引用的贴图哈希。 */
    static void headSkins(Path base, CatalogSnapshot catalog) throws IOException, InterruptedException {
        Path skins = base.resolve("skins");
        Files.createDirectories(skins);
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()) {
            var hashes = new java.util.HashSet<String>();
            for (var item : catalog.items()) {
                String id = item.icon().skin();
                if (id == null) continue;
                String hash = id.substring(id.lastIndexOf('/') + 1);
                if (!hash.matches("[0-9a-f]{32,64}") || !hashes.add(hash)) continue;
                Path file = skins.resolve(hash + ".png");
                if (Files.isRegularFile(file)) continue;
                Path temp = Files.createTempFile(skins, "skin-", ".part");
                try (var in = open(client, "https://textures.minecraft.net/texture/" + hash)) {
                    byte[] body = in.readNBytes(1_048_577);
                    if (body.length > 1_048_576) continue;
                    var image = javax.imageio.ImageIO.read(new ByteArrayInputStream(body));
                    if (image == null || image.getWidth() < 64 || image.getHeight() < 16) continue;
                    Files.write(temp, body);
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException unavailable) {
                    // 单个皮肤已被移除时，其他配方仍应正常发布。
                    if (Thread.currentThread().isInterrupted()) throw unavailable;
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
        }
    }

    private static JsonObject json(HttpClient client, String url)
            throws IOException, InterruptedException {
        try (var reader = new InputStreamReader(open(client, url), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static InputStream open(HttpClient client, String url)
            throws IOException, InterruptedException {
        var request =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofMinutes(3))
                        .GET()
                        .build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() == 200) return response.body();
        response.body().close();
        throw new IOException("HTTP " + response.statusCode() + " retrieving Minecraft assets");
    }
}
