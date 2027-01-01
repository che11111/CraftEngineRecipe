package dev.che1s.cerweb;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** 先上传不可变资源，再原子切换引用这些资源的入口页。 */
final class FtpSitePublisher {
    private static final String RELEASES = "cer-releases";
    private static final String OBJECTS = "cer-objects";
    private static final String MANIFEST = "cer-files.txt";
    private static final String OBJECT_LIST = "objects-v1.txt";
    private static final int INDEX_LIMIT = 512 * 1024;
    private static final Pattern MARKER = Pattern.compile("<!-- CER release ([a-f0-9]{64}) -->");
    private static final Pattern PREVIOUS = Pattern.compile("<!-- CER previous ([a-f0-9]{64}) -->");
    private static final Pattern OBJECT = Pattern.compile("cer-objects/[a-f0-9]{64}(?:\\.[a-zA-Z0-9_-]+)?");

    private FtpSitePublisher() { }

    static void publish(Path site, FtpSettings settings, Consumer<String> log) throws IOException, InterruptedException {
        publish(site, settings, log, () -> false, WebProgress.NONE);
    }

    static boolean publish(Path site, FtpSettings settings, Consumer<String> log, BooleanSupplier superseded, WebProgress progress)
            throws IOException, InterruptedException {
        return publish(FtpSitePlan.build(site), settings, log, superseded, progress);
    }

    static boolean publish(FtpSitePlan plan, FtpSettings settings, Consumer<String> log,
                           BooleanSupplier superseded, WebProgress progress)
            throws IOException, InterruptedException {
        progress.update("web-compare", 0, 0);
        List<FtpSitePlan.Asset> changed = new ArrayList<>();
        String current;
        try (var transfer = new FtpTransfers(settings, log)) {
            current = transfer.run("read homepage", ftp -> ftp.readText("index.html", INDEX_LIMIT));
            for (String folder : List.of("textures", OBJECTS)) {
                Map<String, Long> sizes = transfer.run("inventory " + folder, ftp -> {
                    ftp.mkdir(folder);
                    return ftp.sizes(folder);
                });
                String prefix = folder + "/";
                for (var asset : plan.assets()) {
                    if (asset.path().startsWith(prefix)
                            && !Objects.equals(sizes.get(asset.path().substring(prefix.length())), asset.size())) {
                        changed.add(asset);
                    }
                }
            }
        }
        if (superseded.getAsBoolean()) return false;
        long bytes = changed.stream().mapToLong(FtpSitePlan.Asset::size).sum();
        log.accept("FTP publishing " + changed.size() + " new or incomplete assets (" + bytes + " bytes); reusing "
                + (plan.assets().size() - changed.size()) + " unchanged assets");
        progress.update("web-upload", 0, changed.size());
        FtpTransfers.uploadAll(settings, changed, log, progress);
        progress.update("web-activate", 0, 0);

        String id = plan.id();
        String active = marker(MARKER, current);
        String keep = id.equals(active) ? marker(PREVIOUS, current) : active;
        String index = plan.index();
        if (!keep.isEmpty()) index += "<!-- CER previous " + keep + " -->\n";
        String release = RELEASES + "/" + id;
        Set<String> objects = new TreeSet<>();
        for (var asset : plan.assets()) {
            if (asset.path().startsWith(OBJECTS + "/")) objects.add(asset.path());
        }
        try (var transfer = new FtpTransfers(settings, log)) {
            if (superseded.getAsBoolean()) return false;
            transfer.run("prepare release", ftp -> {
                ftp.mkdir(RELEASES);
                ftp.mkdir(release);
                return null;
            });
            transfer.uploadText(release + "/" + OBJECT_LIST, "CER objects " + id + "\n" + String.join("\n", objects));
            transfer.uploadText(release + "/" + MANIFEST, manifest(id));
            if (superseded.getAsBoolean()) return false;
            transfer.replaceText("index.html", current, index, INDEX_LIMIT);
            log.accept("FTP published " + id.substring(0, 12) + "; transferred " + changed.size() + " assets (" + bytes + " bytes)");
            try {
                transfer.run("retire old releases", ftp -> {
                    if (indexIsActive(ftp, id)) retireOlder(ftp, id, keep, objects);
                    return null;
                });
            } catch (IOException ex) {
                log.accept("FTP published entry; older release cleanup will be retried");
            }
        }
        return true;
    }

    private static String marker(Pattern pattern, String text) {
        var match = pattern.matcher(text);
        return match.find() ? match.group(1) : "";
    }

    private static boolean indexIsActive(FtpSession ftp, String id) throws IOException {
        return marker(MARKER, ftp.readText("index.html", INDEX_LIMIT)).equals(id);
    }

    private static void retireOlder(FtpSession ftp, String id, String previous, Set<String> currentObjects) throws IOException {
        List<String> expired = new ArrayList<>();
        for (var entry : ftp.entries(RELEASES)) {
            String name = entry.getName();
            if (entry.isDirectory() && name.matches("[a-f0-9]{64}") && !name.equals(id) && !name.equals(previous)) {
                expired.add(name);
            }
        }
        if (expired.isEmpty()) return;
        Set<String> retained = new HashSet<>(currentObjects);
        if (!previous.isEmpty()) {
            if (!hasCurrentManifest(ftp, previous)) return;
            retained.addAll(readObjects(ftp, previous));
        }
        for (String old : expired) {
            if (!hasCurrentManifest(ftp, old)) continue;
            String directory = RELEASES + "/" + old;
            if (ftp.size(directory + "/" + OBJECT_LIST) >= 0) {
                for (String object : readObjects(ftp, old)) {
                    if (!retained.contains(object)) ftp.remove(object);
                }
            }
            ftp.remove(directory + "/" + OBJECT_LIST);
            ftp.remove(directory + "/" + MANIFEST);
            ftp.rmdir(directory);
        }
    }

    private static String manifest(String id) {
        return "CER files " + id + "\n" + OBJECT_LIST;
    }

    private static boolean hasCurrentManifest(FtpSession ftp, String id) throws IOException {
        String text = ftp.readText(RELEASES + "/" + id + "/" + MANIFEST, 128 * 1024);
        return text.equals(manifest(id));
    }

    private static Set<String> readObjects(FtpSession ftp, String id) throws IOException {
        String text = ftp.readText(RELEASES + "/" + id + "/" + OBJECT_LIST, 512 * 1024);
        String header = "CER objects " + id + "\n";
        if (!text.startsWith(header)) throw new IOException("Missing FTP asset manifest for " + id);
        var paths = text.substring(header.length()).lines().toList();
        if (paths.stream().anyMatch(path -> !OBJECT.matcher(path).matches())) throw new IOException("Invalid FTP asset path");
        return new HashSet<>(paths);
    }
}
