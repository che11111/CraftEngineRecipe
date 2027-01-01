package dev.che1s.cerweb;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.configuration.ConfigurationSection;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.NoSuchFileException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;
import java.util.zip.GZIPOutputStream;

/** 可选的独立 HTTP 服务，用于提供同一份也可离线打开的静态站点。 */
final class SiteHttpServer implements AutoCloseable {
    private final PublishedSite site;
    private final Logger log;
    private HttpServer server;
    private ExecutorService workers;
    private InetSocketAddress bound;

    SiteHttpServer(PublishedSite site, Logger log) {
        this.site = site;
        this.log = log;
    }

    synchronized boolean configure(ConfigurationSection config) {
        if (!config.getBoolean("web-server.enabled", true)) {
            close();
            return true;
        }
        String host = config.getString("web-server.bind", "0.0.0.0");
        int port = config.getInt("web-server.port", 2370);
        try {
            if (host.isBlank() || port < 1 || port > 65535)
                throw new IllegalArgumentException("Expected a bind address and a port between 1 and 65535");
            start(new InetSocketAddress(host, port));
            return true;
        } catch (IOException | IllegalArgumentException ex) {
            log.warning("Could not start recipe HTTP server at " + host + ":" + port + " (" + ex.getMessage() + ")");
            return false;
        }
    }

    synchronized void start(InetSocketAddress address) throws IOException {
        if (address.equals(bound)) return;
        InetSocketAddress old = bound;
        // 在同一端口上，通配地址的监听范围可能与具体地址重叠。
        boolean samePort = old != null && address.getPort() == old.getPort();
        if (samePort) close();
        HttpServer next;
        try {
            next = HttpServer.create(address, 64);
        } catch (IOException failure) {
            if (samePort) {
                try { start(old); }
                catch (IOException restore) { failure.addSuppressed(restore); }
            }
            throw failure;
        }
        if (server != null) close();
        workers = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("CER HTTP-", 0).factory());
        next.createContext("/", this::serve);
        next.setExecutor(workers);
        next.start();
        server = next;
        bound = next.getAddress();
        site.listening(true);
        log.info("Recipe HTTP server listening on " + bound);
    }

    synchronized InetSocketAddress address() { return bound; }

    private void serve(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        try (exchange) {
            var headers = exchange.getResponseHeaders();
            headers.set("X-Content-Type-Options", "nosniff");
            String method = exchange.getRequestMethod();
            if (!method.equals("GET") && !method.equals("HEAD")) {
                headers.set("Allow", "GET, HEAD");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            PublishedSite.Resource resource;
            try {
                resource = site.open(path);
            } catch (NoSuchFileException | java.nio.file.AccessDeniedException ex) {
                boolean homepage = path.equals("/") || path.equals("/index.html");
                if (homepage) headers.set("Retry-After", "5");
                headers.set("Cache-Control", "no-store");
                exchange.sendResponseHeaders(homepage ? 503 : 404, -1);
                return;
            }
            try (resource) {
                String type = contentType(path);
                boolean compressible = type.startsWith("text/") && resource.size() >= 1024;
                if (compressible) headers.set("Vary", "Accept-Encoding");
                boolean gzip = compressible && acceptsGzip(exchange.getRequestHeaders().getFirst("Accept-Encoding"));
                headers.set("Content-Type", type);
                headers.set("Cache-Control", resource.immutable() ? "public, max-age=31536000, immutable" : "no-cache");
                if (gzip) headers.set("Content-Encoding", "gzip");
                else headers.set("Content-Length", Long.toString(resource.size()));
                if (method.equals("HEAD") || resource.size() == 0) {
                    exchange.sendResponseHeaders(200, -1);
                    return;
                }
                exchange.sendResponseHeaders(200, gzip ? 0 : resource.size());
                try (OutputStream output = gzip ? new GZIPOutputStream(exchange.getResponseBody(), 32768) : exchange.getResponseBody()) {
                    resource.body().transferTo(output);
                }
            }
        }
    }

    private static boolean acceptsGzip(String header) {
        if (header == null) return false;
        for (String entry : header.split(",")) {
            String[] fields = entry.trim().split(";", 2);
            if (!fields[0].trim().equalsIgnoreCase("gzip")) continue;
            if (fields.length == 1) return true;
            String parameter = fields[1].trim();
            if (!parameter.startsWith("q=")) return false;
            try { return Double.parseDouble(parameter.substring(2)) > 0; }
            catch (NumberFormatException ignored) { return false; }
        }
        return false;
    }

    private static String contentType(String path) {
        if (path.equals("/")) return "text/html; charset=utf-8";
        return switch (path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)) {
            case "html" -> "text/html; charset=utf-8";
            case "css" -> "text/css; charset=utf-8";
            case "js" -> "text/javascript; charset=utf-8";
            case "txt" -> "text/plain; charset=utf-8";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            case "ico" -> "image/x-icon";
            case "ogg" -> "audio/ogg";
            case "woff2" -> "font/woff2";
            default -> "application/octet-stream";
        };
    }

    @Override public synchronized void close() {
        site.listening(false);
        if (server != null) server.stop(0);
        if (workers != null) workers.shutdownNow();
        bound = null;
        server = null;
        workers = null;
    }
}
