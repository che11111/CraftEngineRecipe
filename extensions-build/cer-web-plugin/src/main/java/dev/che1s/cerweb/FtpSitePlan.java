package dev.che1s.cerweb;

import com.google.gson.Gson;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 入口页按内容引用在线资源，可部署到不同的 FTP 主机或网站子目录。 */
record FtpSitePlan(String id, String index, List<Asset> assets) {
    private static final Pattern NAME = Pattern.compile("(?:[A-Za-z0-9_-]+/)*[A-Za-z0-9_.-]+");
    private static final Pattern TEXTURE = Pattern.compile("textures/([0-9a-f]{64})\\.(png|gif)");
    private static final Pattern HTML_URL = Pattern.compile("\\b(src|href)=(['\"])(.*?)\\2", Pattern.CASE_INSENSITIVE);
    // 匹配带引号的 @import 地址，以及 @font-face、@import 和背景声明中的 url()。
    private static final Pattern CSS_URL = Pattern.compile(
            "(?i)url\\(\\s*(['\"]?)([^)'\"\\s]+)\\1\\s*\\)|@import\\s+(['\"])([^'\"]+)\\3");
    private static final Gson JSON = new Gson();

    record Asset(String path, String sha256, long size, Path source, byte[] transformed) {
        InputStream open() throws IOException {
            return transformed == null ? Files.newInputStream(source) : new ByteArrayInputStream(transformed);
        }
    }

    static FtpSitePlan build(Path site) throws IOException {
        return new Builder(site).build();
    }

    private static final class Builder {
        private final Path site;
        private final Map<String, Path> sources = new TreeMap<>();
        private final Map<String, Asset> resolved = new TreeMap<>();
        private final Set<String> resolving = new HashSet<>();

        Builder(Path site) {
            this.site = site;
        }

        FtpSitePlan build() throws IOException {
            try (var walk = Files.walk(site)) {
                for (Path file : (Iterable<Path>) walk::iterator) {
                    if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                    String logical = site.relativize(file).toString().replace(File.separatorChar, '/');
                    // 仅从本地文件页面下载图片时，浏览器才需要这一份额外的 PNG 数据。
                    if (logical.equals("data/graph-icons.js")) continue;
                    if (!NAME.matcher(logical).matches()) throw new IOException("Unsupported site path: " + logical);
                    sources.put(logical, file);
                }
            }
            Path entry = sources.remove("index.html");
            if (entry == null) throw new IOException("Missing index.html in website export");

            Map<String, Asset> objects = new TreeMap<>();
            Map<String, String> lookup = new TreeMap<>();
            for (String logical : sources.keySet()) {
                Asset object = resolve(logical);
                objects.put(object.path(), object);
                if (logical.startsWith("lang/") || logical.startsWith("assets/sounds/")
                        || logical.startsWith("data/item-data/")
                        || logical.startsWith("data/recipe-parts/")) {
                    lookup.put(logical, object.path());
                }
            }

            String html = rewriteEntry(Files.readString(entry));
            String data = "<script type=\"application/json\" id=\"cer-published-resources\">" + JSON.toJson(lookup) + "</script>\n";
            int head = html.indexOf("</head>");
            html = head < 0 ? data + html : html.substring(0, head) + data + html.substring(head);
            MessageDigest digest = digest();
            digest.update(html.getBytes(StandardCharsets.UTF_8));
            for (String path : objects.keySet()) {
                digest.update((byte) 0);
                digest.update(path.getBytes(StandardCharsets.UTF_8));
            }
            String version = HexFormat.of().formatHex(digest.digest());
            return new FtpSitePlan(version, html + "\n<!-- CER release " + version + " -->\n", List.copyOf(objects.values()));
        }

        private Asset resolve(String logical) throws IOException {
            Asset known = resolved.get(logical);
            if (known != null) return known;
            Path file = sources.get(logical);
            if (file == null) throw new IOException("Referenced file missing from website export: " + logical);
            if (!resolving.add(logical)) throw new IOException("Circular stylesheet reference: " + logical);
            byte[] content = logical.endsWith(".css")
                    ? rewriteCss(logical, Files.readString(file)).getBytes(StandardCharsets.UTF_8) : null;
            MessageDigest digest = digest();
            long size;
            try (InputStream in = content == null ? Files.newInputStream(file) : new ByteArrayInputStream(content);
                 var hashing = new DigestInputStream(in, digest)) {
                size = hashing.transferTo(OutputStream.nullOutputStream());
            }
            String hash = HexFormat.of().formatHex(digest.digest());
            Matcher texture = TEXTURE.matcher(logical);
            int dot = file.getFileName().toString().lastIndexOf('.');
            String extension = dot < 0 ? "" : file.getFileName().toString().substring(dot);
            String path = "cer-objects/" + hash + extension;
            if (texture.matches()) {
                if (!hash.equals(texture.group(1))) throw new IOException("Texture hash mismatch: " + logical);
                path = logical;
            }
            Asset asset = new Asset(path, hash, size, file, content);
            resolved.put(logical, asset);
            resolving.remove(logical);
            return asset;
        }

        private String rewriteEntry(String html) throws IOException {
            Matcher matcher = HTML_URL.matcher(html);
            StringBuilder output = new StringBuilder();
            while (matcher.find()) {
                String value = reference("", matcher.group(3), false);
                if (value != null) matcher.appendReplacement(output, Matcher.quoteReplacement(
                        matcher.group(1) + "=" + matcher.group(2) + value + matcher.group(2)));
            }
            return matcher.appendTail(output).toString();
        }

        private String rewriteCss(String logical, String css) throws IOException {
            Matcher matcher = CSS_URL.matcher(css);
            StringBuilder output = new StringBuilder();
            while (matcher.find()) {
                boolean imported = matcher.group(4) != null;
                String value = reference(logical, imported ? matcher.group(4) : matcher.group(2), true);
                if (value != null) {
                    String replacement = imported ? "@import \"" + value + "\"" : "url(\"" + value + "\")";
                    matcher.appendReplacement(output, Matcher.quoteReplacement(replacement));
                }
            }
            return matcher.appendTail(output).toString();
        }

        private String reference(String owner, String value, boolean sibling) throws IOException {
            if (value.isEmpty() || value.startsWith("#") || value.startsWith("data:")) return null;
            URI uri;
            try { uri = URI.create(value); }
            catch (IllegalArgumentException ex) { throw new IOException("Invalid resource URL in " + owner, ex); }
            if (uri.isAbsolute() || uri.getRawAuthority() != null || value.startsWith("/") || uri.getPath().isEmpty()) return null;
            Path relative = Path.of(owner).resolveSibling(uri.getPath()).normalize();
            String object = resolve(relative.toString().replace(File.separatorChar, '/')).path();
            if (sibling) object = Path.of("cer-objects").relativize(Path.of(object)).toString().replace(File.separatorChar, '/');
            if (uri.getRawQuery() != null) object += "?" + uri.getRawQuery();
            if (uri.getRawFragment() != null) object += "#" + uri.getRawFragment();
            return object;
        }
    }

    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
    }
}
