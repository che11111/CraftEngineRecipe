package dev.che1s.cerweb;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/** 同步切换离线站点和内置 HTTP 服务使用的版本。 */
final class PublishedSite {
    private static final Pattern ASSET_ATTRIBUTE =
            Pattern.compile("((?:src|href)=\")(?=(?:js|css|data|lang|assets|textures)/)");
    private static final Pattern FILE_PATH = Pattern.compile("(?:[A-Za-z0-9_-][A-Za-z0-9_.-]*/)*[A-Za-z0-9_-][A-Za-z0-9_.-]*");
    private static final Pattern TEXTURE = Pattern.compile("textures/[0-9a-f]{64}\\.(png|gif)");
    private final Path site;
    private final Path previous;
    private String version = UUID.randomUUID().toString();
    private String previousVersion;
    private volatile boolean listening;

    record Resource(InputStream body, long size, boolean immutable) implements AutoCloseable {
        @Override public void close() throws IOException { body.close(); }
    }

    PublishedSite(Path base) throws IOException {
        Path directory = base.toRealPath();
        site = directory.resolve("site");
        previous = directory.resolve(".previous-site");
        if (Files.notExists(site) && Files.exists(previous)) Files.move(previous, site);
    }

    void listening(boolean value) { listening = value; }

    synchronized void publish(Path stage) throws IOException {
        StaticSite.delete(previous);
        previousVersion = null;
        boolean hadSite = Files.exists(site);
        if (hadSite) Files.move(site, previous);
        try {
            Files.move(stage, site);
        } catch (IOException failure) {
            if (hadSite) Files.move(previous, site);
            throw failure;
        }
        if (hadSite && listening) previousVersion = version;
        else StaticSite.delete(previous);
        version = UUID.randomUUID().toString();
    }

    // 在切换版本使用的同一把锁内打开文件描述符，再于锁外传输，
    // 避免慢速下载阻塞导出任务或其他客户端。
    synchronized Resource open(String path) throws IOException {
        if (path.equals("/") || path.equals("/index.html")) {
            byte[] bytes = Files.readAllBytes(publicFile(site, "index.html"));
            String html = ASSET_ATTRIBUTE.matcher(new String(bytes, StandardCharsets.UTF_8))
                    .replaceAll("$1v/" + version + "/");
            bytes = html.getBytes(StandardCharsets.UTF_8);
            return new Resource(new ByteArrayInputStream(bytes), bytes.length, false);
        }
        if (!path.startsWith("/") || !FILE_PATH.matcher(path.substring(1)).matches())
            throw new NoSuchFileException(path);
        String name = path.substring(1);
        if (name.startsWith("v/")) {
            int slash = name.indexOf('/', 2);
            if (slash < 0) throw new NoSuchFileException(path);
            String wanted = name.substring(2, slash);
            Path root = wanted.equals(version) ? site : wanted.equals(previousVersion) ? previous : null;
            if (root == null) throw new NoSuchFileException(path);
            return openFile(root, name.substring(slash + 1), true);
        }
        boolean hashed = TEXTURE.matcher(name).matches();
        try {
            return openFile(site, name, hashed);
        } catch (NoSuchFileException ex) {
            if (hashed && previousVersion != null) return openFile(previous, name, true);
            throw ex;
        }
    }

    private static Path publicFile(Path root, String name) throws IOException {
        Path file = root.resolve(name).toRealPath();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) throw new NoSuchFileException(name);
        return file;
    }

    private static Resource openFile(Path root, String name, boolean immutable) throws IOException {
        FileChannel channel = FileChannel.open(publicFile(root, name));
        try {
            return new Resource(Channels.newInputStream(channel), channel.size(), immutable);
        } catch (IOException ex) {
            channel.close();
            throw ex;
        }
    }
}
