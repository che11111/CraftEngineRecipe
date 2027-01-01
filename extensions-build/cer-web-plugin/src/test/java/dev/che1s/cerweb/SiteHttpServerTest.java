package dev.che1s.cerweb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.*;

class SiteHttpServerTest {
    @TempDir Path base;

    @Test void servesTwoCompleteGenerationsAndRetiresTheOlderOne() throws Exception {
        var publication = new PublishedSite(base);
        try (var http = new SiteHttpServer(publication, Logger.getAnonymousLogger()); var client = HttpClient.newHttpClient()) {
            http.start(new InetSocketAddress("127.0.0.1", 0));
            URI root = URI.create("http://127.0.0.1:" + http.address().getPort() + "/");
            assertEquals(503, client.send(get(root), HttpResponse.BodyHandlers.discarding()).statusCode());
            publication.publish(stage("old", "js/app.js"));
            String old = script(client, root);
            URI oldLanguage = root.resolve(old).resolve("../lang/zh_CN/ui.js");
            publication.publish(stage("new"));
            String current = script(client, root);
            assertNotEquals(old, current);
            assertEquals("old", body(client, oldLanguage));
            assertEquals("new", body(client, root.resolve(current).resolve("../../lang/zh_CN/ui.js")));
            assertEquals("new", body(client, root.resolve("js/shared/locale.js")));
            publication.publish(stage("third"));
            assertEquals(404, client.send(get(oldLanguage), HttpResponse.BodyHandlers.discarding()).statusCode());
            assertEquals("new", body(client, root.resolve(current)));
        }
    }

    @Test void httpHeadersCompressionAndDocumentRoot() throws Exception {
        var publication = new PublishedSite(base);
        try (var http = new SiteHttpServer(publication, Logger.getAnonymousLogger()); var client = HttpClient.newHttpClient()) {
            http.start(new InetSocketAddress("127.0.0.1", 0));
            URI root = URI.create("http://127.0.0.1:" + http.address().getPort() + "/");
            String source = "a".repeat(8192);
            Path stage = stage(source);
            Files.createDirectories(stage.resolve("textures"));
            String animation = "textures/" + "0".repeat(64) + ".gif";
            Files.write(stage.resolve(animation), new byte[]{'G', 'I', 'F', '8', '9', 'a'});
            Files.writeString(base.resolve("config.yml"), "private");
            Files.createSymbolicLink(stage.resolve("settings.txt"), base.resolve("config.yml"));
            publication.publish(stage);
            URI app = root.resolve(script(client, root));
            var encoded = client.send(HttpRequest.newBuilder(app).header("Accept-Encoding", "br, gzip").build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals("gzip", encoded.headers().firstValue("Content-Encoding").orElseThrow());
            assertTrue(encoded.headers().firstValue("Cache-Control").orElseThrow().contains("immutable"));
            try (var gzip = new GZIPInputStream(new ByteArrayInputStream(encoded.body()))) {
                assertEquals(source, new String(gzip.readAllBytes(), StandardCharsets.UTF_8));
            }
            var head = client.send(HttpRequest.newBuilder(app).method("HEAD", HttpRequest.BodyPublishers.noBody())
                            .header("Accept-Encoding", "gzip;q=0").build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(source.length(), head.headers().firstValueAsLong("Content-Length").orElseThrow());
            assertEquals("text/javascript; charset=utf-8", head.headers().firstValue("Content-Type").orElseThrow());
            assertTrue(head.body().isEmpty());
            var animated = client.send(get(root.resolve(animation)), HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, animated.statusCode());
            assertEquals("image/gif", animated.headers().firstValue("Content-Type").orElseThrow());
            assertTrue(animated.headers().firstValue("Cache-Control").orElseThrow().contains("immutable"));
            assertEquals(405, client.send(HttpRequest.newBuilder(root).POST(HttpRequest.BodyPublishers.noBody())
                    .build(), HttpResponse.BodyHandlers.discarding()).statusCode());
            for (String name : new String[]{"config.yml", "settings.txt", "lang/", "%2e%2e/config.yml"}) {
                assertEquals(404, client.send(get(root.resolve(name)), HttpResponse.BodyHandlers.discarding()).statusCode(), name);
            }
        }
    }

    @Test void occupiedReplacementPortKeepsServingTheCurrentSite() throws Exception {
        var publication = new PublishedSite(base);
        try (var http = new SiteHttpServer(publication, Logger.getAnonymousLogger());
             var occupied = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress());
             var client = HttpClient.newHttpClient()) {
            http.start(new InetSocketAddress("127.0.0.1", 0));
            URI root = URI.create("http://127.0.0.1:" + http.address().getPort() + "/");
            publication.publish(stage("still-serving"));
            assertThrows(java.io.IOException.class, () -> http.start((InetSocketAddress) occupied.getLocalSocketAddress()));
            assertEquals("still-serving", body(client, root.resolve(script(client, root))));
        }
    }

    private Path stage(String label) throws Exception {
        return stage(label, "js/shared/locale.js");
    }

    private Path stage(String label, String script) throws Exception {
        Path path = Files.createTempDirectory(base, "export-");
        Files.createDirectories(path.resolve(script).getParent());
        Files.createDirectories(path.resolve("lang/zh_CN"));
        Files.writeString(path.resolve("index.html"), "<script src=\"" + script + "\"></script>");
        Files.writeString(path.resolve(script), label);
        Files.writeString(path.resolve("lang/zh_CN/ui.js"), label);
        return path;
    }

    private static String script(HttpClient client, URI root) throws Exception {
        var match = Pattern.compile("src=\"([^\"]+)\"").matcher(body(client, root));
        assertTrue(match.find());
        return match.group(1);
    }

    private static HttpRequest get(URI uri) { return HttpRequest.newBuilder(uri).GET().build(); }

    private static String body(HttpClient client, URI uri) throws Exception {
        var response = client.send(get(uri), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return response.body();
    }
}
