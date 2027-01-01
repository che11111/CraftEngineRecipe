package dev.che1s.cerweb;

import com.google.gson.*;
import dev.che1s.craftenginerecipe.config.SoundSettings;
import dev.che1s.craftenginerecipe.gui.Sounds;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** 使用与配方贴图相同的资源包，解析 CER 菜单配置的音效。 */
final class SiteSounds {
    record Settings(String version, String launcher, boolean acceptDownload, SoundSettings menu) {}
    record Clip(String file, double weight, float volume, float pitch) {}

    private static final String NUMBER = "[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?";
    private static final Pattern SPEC = Pattern.compile("^(.*?)(?:-\\s*(" + NUMBER + ")\\s*(?:-\\s*(" + NUMBER + ")\\s*)?)?$");
    private static final Pattern KEY = Pattern.compile("([a-z0-9_-][a-z0-9_.-]*):([a-z0-9_.-]+(?:/[a-z0-9_.-]+)*)");

    private final Path directory;
    private final PackAssets packs;
    private final LauncherAssets launcher;
    private final Properties aliases = new Properties();
    private final Map<String,List<JsonObject>> manifests = new HashMap<>();
    private final Map<String,String> files = new HashMap<>();

    private SiteSounds(Path directory, PackAssets packs, LauncherAssets launcher) throws IOException {
        this.directory = directory;
        this.packs = packs;
        this.launcher = launcher;
        try (var in = Sounds.class.getResourceAsStream("/internal/bukkit-sound-aliases.properties")) {
            if (in != null) aliases.load(in);
        }
    }

    static Map<String,List<Clip>> write(Path stage, Path base, PackAssets packs, Settings settings, Set<String> missing)
            throws IOException {
        LauncherAssets launcher = null;
        try {
            try {
                launcher = new LauncherAssets(base, settings.launcher, settings.version, settings.acceptDownload);
            } catch (IOException | RuntimeException ex) {
                missing.add("minecraft:sounds.json (" + ex.getMessage() + ")");
            }
            var sounds = new SiteSounds(stage.resolve("assets/sounds"), packs, launcher);
            var result = new LinkedHashMap<String,List<Clip>>();
            SoundSettings menu = settings.menu;
            for (var pair : new String[][]{{"click",menu.click()}, {"page",menu.changePage()},
                    {"category",menu.changeCategory()}, {"back",menu.back()}, {"search",menu.search()},
                    {"success",menu.querySuccess()}, {"failure",menu.queryFailure()}}) {
                if (pair[1] == null || pair[1].isBlank()) continue;
                try {
                    var clips = sounds.forSpec(pair[1]);
                    if (!clips.isEmpty()) result.put(pair[0], clips);
                    else missing.add("sound: " + pair[1]);
                } catch (IOException | RuntimeException ex) {
                    missing.add("sound: " + pair[1] + " (" + ex.getMessage() + ")");
                }
            }
            return result;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Sound export cancelled");
        } finally {
            if (launcher != null) launcher.close();
        }
    }

    private List<Clip> forSpec(String spec) throws IOException, InterruptedException {
        var match = SPEC.matcher(spec.trim());
        if (!match.matches()) return List.of();
        String key = match.group(1).trim();
        String name = aliases.getProperty(key.toUpperCase(Locale.ROOT), key.toLowerCase(Locale.ROOT));
        float volume = parameter(match.group(2), .7f);
        float pitch = parameter(match.group(3), 1f);
        return clips(name, volume, pitch, new HashSet<>());
    }

    private static float parameter(String value, float fallback) {
        if (value == null) return fallback;
        float parsed = Float.parseFloat(value);
        return Float.isFinite(parsed) ? Math.max(0, parsed) : fallback;
    }

    private List<Clip> clips(String event, float volume, float pitch, Set<String> active)
            throws IOException, InterruptedException {
        String key = qualified(event);
        if (key == null || !active.add(key)) return List.of();
        try {
            int colon = key.indexOf(':');
            String namespace = key.substring(0, colon), name = key.substring(colon + 1);
            var entries = new ArrayList<JsonElement>();
            for (JsonObject manifest : manifests(namespace)) {
                var definition = manifest.getAsJsonObject(name);
                if (definition == null) continue;
                if (definition.has("replace") && definition.get("replace").getAsBoolean()) entries.clear();
                if (definition.has("sounds")) entries.addAll(definition.getAsJsonArray("sounds").asList());
            }
            var result = new ArrayList<Clip>();
            for (JsonElement entry : entries) {
                JsonObject options = entry.isJsonObject() ? entry.getAsJsonObject() : new JsonObject();
                String id = qualified(entry.isJsonPrimitive() ? entry.getAsString() : options.get("name").getAsString());
                if (id == null) continue;
                float gain = volume * number(options, "volume"), rate = pitch * number(options, "pitch");
                if (options.has("type") && options.get("type").getAsString().equals("event")) {
                    result.addAll(clips(id, gain, rate, active));
                } else {
                    String file = file(id);
                    if (file != null) result.add(new Clip(file, number(options,"weight"), gain, rate));
                }
            }
            return result;
        } finally {
            active.remove(key);
        }
    }

    private List<JsonObject> manifests(String namespace) throws IOException, InterruptedException {
        if (manifests.containsKey(namespace)) return manifests.get(namespace);
        var sources = new ArrayList<JsonObject>();
        if (launcher != null) {
            try (var in = launcher.open(namespace + "/sounds.json")) {
                if (in != null) sources.add(JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            }
        }
        sources.addAll(packs.soundDefinitions(namespace));
        manifests.put(namespace, sources);
        return sources;
    }

    private String file(String id) throws IOException, InterruptedException {
        if (files.containsKey(id)) return files.get(id);
        String path = id.replace(":", "/sounds/") + ".ogg";
        InputStream input = packs.open("assets/" + path);
        if (input == null && launcher != null) input = launcher.open(path);
        if (input == null) { files.put(id, null); return null; }
        try (var in = input) {
            byte[] bytes = in.readAllBytes();
            String name = HexFormat.of().formatHex(VanillaAssets.sha1().digest(bytes)) + ".ogg";
            Files.createDirectories(directory);
            if (!Files.exists(directory.resolve(name))) Files.write(directory.resolve(name), bytes);
            files.put(id, name);
            return name;
        }
    }

    private static String qualified(String id) {
        String key = id.contains(":") ? id : "minecraft:" + id;
        if (!KEY.matcher(key).matches()) return null;
        for (String segment : key.substring(key.indexOf(':') + 1).split("/"))
            if (segment.equals(".") || segment.equals("..")) return null;
        return key;
    }

    private static float number(JsonObject object, String name) {
        return object.has(name) && object.get(name).isJsonPrimitive() ? object.get(name).getAsFloat() : 1;
    }
}
