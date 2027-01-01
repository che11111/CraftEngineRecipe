package dev.che1s.cerweb;

import com.google.gson.*;
import net.momirealms.craftengine.core.pack.mcmeta.Overlays;
import net.momirealms.craftengine.core.util.MinecraftVersion;

import java.awt.*;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

/** 按 Minecraft 资源包的加载顺序查询资源，后加载的包优先。只将实际引用的图片导出到网站。 */
final class PackAssets implements AutoCloseable {
    private record Pack(Path root, ZipFile zip, Map<String, byte[]> generated, List<String> layers) {}

    record TextureFrame(int index, int ticks) {}

    record TextureSequence(List<TextureFrame> frames, int frameWidth, int frameHeight) {
        TextureSequence {
            frames = List.copyOf(frames);
        }

        int totalTicks() {
            return this.frames.stream().mapToInt(TextureFrame::ticks).sum();
        }

        int indexAt(long tick) {
            int total = this.totalTicks();
            int offset = (int) Math.floorMod(tick, total);
            for (var frame : this.frames) {
                if (offset < frame.ticks()) return frame.index();
                offset -= frame.ticks();
            }
            return this.frames.getLast().index();
        }

        BufferedImage frame(BufferedImage sheet, long tick) {
            int y = indexAt(tick) * this.frameWidth;
            return sheet.getSubimage(0, y, this.frameWidth, this.frameHeight);
        }

        BufferedImage frame(BufferedImage sheet, int ordinal) {
            int y = this.frames.get(ordinal).index() * this.frameWidth;
            return sheet.getSubimage(0, y, this.frameWidth, this.frameHeight);
        }

        boolean animated() {
            return this.frames.size() > 1;
        }
    }

    record IconImage(List<BufferedImage> frames, List<Integer> frameTicks) {
        IconImage {
            frames = List.copyOf(frames);
            frameTicks = List.copyOf(frameTicks);
            if (frames.isEmpty() || frames.size() != frameTicks.size())
                throw new IllegalArgumentException("icon frames and durations must match");
        }

        static IconImage still(BufferedImage image) {
            return new IconImage(List.of(image), List.of(1));
        }

        BufferedImage still() {
            return this.frames.getFirst();
        }

        boolean animated() {
            return this.frames.size() > 1;
        }
    }

    private record Timeline(List<Long> ticks, List<Integer> durations) {}

    private final Path skins;

    PackAssets() {
        this(null);
    }

    PackAssets(Path skins) {
        this.skins = skins;
    }

    private final List<Pack> packs = new ArrayList<>();
    private final Map<String, Optional<JsonObject>> models = new HashMap<>();
    private final Map<String, Optional<BufferedImage>> textures = new HashMap<>();
    private final Map<String, Optional<TextureSequence>> textureSequences = new HashMap<>();
    private int generatedTextureSequence;

    void add(Path path) throws IOException {
        add(path, null);
    }

    void add(Path path, MinecraftVersion version) throws IOException {
        var layers = new ArrayList<String>();
        var pack = Files.isDirectory(path)
                ? new Pack(path.toRealPath(), null, null, layers)
                : new Pack(null, new ZipFile(path.toFile()), null, layers);
        packs.add(pack);
        if (version == null) return;
        try (var in = openFile(pack, "pack.mcmeta")) {
            if (in == null) return;
            var meta = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var layer : new Overlays(meta).overlays()) {
                String dir = layer.directory();
                if (layer.test(version) && dir.matches("[a-zA-Z0-9_.-]+") && !dir.equals(".") && !dir.equals(".."))
                    layers.add(dir + "/");
            }
        }
    }

    void add(Map<String, byte[]> generated) {
        packs.add(new Pack(null, null, generated, List.of()));
    }

    InputStream open(String path) throws IOException {
        for (var pack : packs.reversed()) {
            var stream = open(pack, path);
            if (stream != null) return stream;
        }
        return null;
    }

    List<JsonObject> soundDefinitions(String namespace) throws IOException {
        var manifests = new ArrayList<JsonObject>();
        for (var pack : packs) {
            try (var in = open(pack, "assets/" + namespace + "/sounds.json")) {
                if (in != null) manifests.add(JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            }
        }
        return manifests;
    }

    private static InputStream open(Pack pack, String path) throws IOException {
        for (String layer : pack.layers().reversed()) {
            var in = openFile(pack, layer + path);
            if (in != null) return in;
        }
        return openFile(pack, path);
    }

    private static InputStream openFile(Pack pack, String path) throws IOException {
        if (pack.generated() != null) {
            byte[] bytes = pack.generated().get(path);
            return bytes == null ? null : new ByteArrayInputStream(bytes);
        }
        if (pack.zip() != null) {
            var entry = pack.zip().getEntry(path);
            return entry == null || entry.isDirectory() ? null : pack.zip().getInputStream(entry);
        }
        Path file = pack.root().resolve(path);
        return Files.isRegularFile(file) && file.toRealPath().startsWith(pack.root())
                ? Files.newInputStream(file) : null;
    }

    private static String path(String id, String type, String extension) {
        if (id == null) return null;
        int colon = id.indexOf(':');
        String ns = colon < 0 ? "minecraft" : id.substring(0, colon);
        String name = colon < 0 ? id : id.substring(colon + 1);
        if (!ns.matches("[a-z0-9_.-]+")
                || ns.equals(".")
                || ns.equals("..")
                || !name.matches("[a-z0-9_./-]+")
                || Arrays.stream(name.split("/", -1))
                        .anyMatch(p -> p.isEmpty() || p.equals(".") || p.equals(".."))) return null;
        return "assets/"
                + ns
                + "/"
                + type
                + "/"
                + name
                + (name.endsWith(extension) ? "" : extension);
    }

    private JsonObject json(String type, String id) throws IOException {
        String path = path(id, type, ".json");
        if (path == null) return null;
        var hit = models.get(path);
        if (hit != null) return hit.orElse(null);
        try (var in = open(path)) {
            var value =
                    in == null
                            ? null
                            : JsonParser.parseReader(
                                            new InputStreamReader(in, StandardCharsets.UTF_8))
                                    .getAsJsonObject();
            models.put(path, Optional.ofNullable(value));
            return value;
        }
    }

    BufferedImage texture(String id) throws IOException {
        String path = path(id, "textures", ".png");
        if (path == null) return null;
        var hit = textures.get(path);
        if (hit != null) return hit.orElse(null);
        try (var in = open(path)) {
            var image = in == null ? null : rawGrayPixels(ImageIO.read(in));
            textures.put(path, Optional.ofNullable(image));
            return image;
        }
    }

    private TextureSequence textureSequence(String id) throws IOException {
        String path = path(id, "textures", ".png");
        if (path == null) return null;
        var hit = textureSequences.get(path);
        if (hit != null) return hit.orElse(null);
        BufferedImage sheet = texture(id);
        if (sheet == null) {
            textureSequences.put(path, Optional.empty());
            return null;
        }
        var frames = new ArrayList<TextureFrame>();
        int frameWidth = sheet.getWidth();
        int frameHeight = frameWidth > 0 && sheet.getHeight() >= frameWidth
                && sheet.getHeight() % frameWidth == 0 ? frameWidth : sheet.getHeight();
        int sheetFrames = frameHeight > 0 && sheet.getHeight() % frameHeight == 0
                ? sheet.getHeight() / frameHeight : 1;
        try (var in = open(path + ".mcmeta")) {
            if (in != null) {
                var root = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                var animation = root.getAsJsonObject("animation");
                if (animation != null) {
                    int defaultTicks = Math.max(1,
                            animation.has("frametime") ? animation.get("frametime").getAsInt() : 1);
                    if (animation.has("frames")) {
                        for (var value : animation.getAsJsonArray("frames")) {
                            int index;
                            int ticks = defaultTicks;
                            if (value.isJsonObject()) {
                                var entry = value.getAsJsonObject();
                                index = entry.get("index").getAsInt();
                                if (entry.has("time")) ticks = Math.max(1, entry.get("time").getAsInt());
                            } else {
                                index = value.getAsInt();
                            }
                            if (index >= 0 && index < sheetFrames)
                                frames.add(new TextureFrame(index, ticks));
                        }
                    }
                    if (frames.isEmpty()) {
                        for (int index = 0; index < sheetFrames; index++)
                            frames.add(new TextureFrame(index, defaultTicks));
                    }
                }
            }
        }
        if (frames.isEmpty()) frames.add(new TextureFrame(0, 1));
        var sequence = new TextureSequence(frames, frameWidth, frameHeight);
        textureSequences.put(path, Optional.of(sequence));
        return sequence;
    }

    String generatedTexture(BufferedImage image) {
        String id = "cer_web:banner/generated_" + ++generatedTextureSequence;
        textures.put(path(id, "textures", ".png"), Optional.of(image));
        return id;
    }

    // 客户端直接上传 PNG 的采样值。Java 的线性灰度色彩空间则可能在着色前
    // 提亮灰度通道的 PNG，藤蔓和睡莲贴图都会受到影响。
    private static BufferedImage rawGrayPixels(BufferedImage image) {
        if (image == null || image.getColorModel().getColorSpace().getType() != ColorSpace.TYPE_GRAY)
            return image;
        var raster = image.getRaster();
        int maxGray = (1 << raster.getSampleModel().getSampleSize(0)) - 1;
        var alpha = image.getAlphaRaster();
        int maxAlpha = alpha == null ? 1 : (1 << alpha.getSampleModel().getSampleSize(0)) - 1;
        var result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int gray = raster.getSample(x, y, 0) * 255 / maxGray;
                int opacity = alpha == null ? 255 : alpha.getSample(x, y, 0) * 255 / maxAlpha;
                result.setRGB(x, y, (opacity << 24) | (gray * 0x010101));
            }
        }
        return result;
    }

    private record SelectedModel(String id, JsonObject special, JsonArray tints) {
        SelectedModel(String id, JsonObject special) { this(id, special, null); }
        static final SelectedModel EMPTY = new SelectedModel(null, null);
    }

    private static BufferedImage transparent(int canvas) {
        return new BufferedImage(canvas, canvas, BufferedImage.TYPE_INT_ARGB);
    }

    BufferedImage icon(Catalog.Icon icon) throws IOException {
        var image = iconImage(icon);
        return image == null ? null : image.still();
    }

    IconImage iconImage(Catalog.Icon icon) throws IOException {
        var candidates = new LinkedHashSet<String>();
        // 显式指定的模型缺失时，应保留这个缺失状态，避免误显示底层载体材质（通常是下界砖）。
        if (icon.model() != null && !icon.model().equals(icon.material())) candidates.add(icon.model());
        candidates.add(icon.sourceId());
        if (icon.model() == null || icon.model().equals(icon.material())) candidates.add(icon.material());
        for (String id : candidates) {
            if (id == null || !id.contains(":")) continue;
            JsonObject item = json("items", id);
            var selected = new ArrayList<SelectedModel>();
            if (item != null) select(item.getAsJsonObject("model"), icon, selected);
            int colon = id.indexOf(':');
            String prefix = id.substring(0, colon + 1), name = id.substring(colon + 1);
            if (selected.isEmpty() && item == null) {
                selected.add(new SelectedModel(prefix + "item/" + name, null));
                if (json("models", selected.getFirst().id()) == null) {
                    selected.clear();
                    selected.add(new SelectedModel(prefix + "block/" + name, null));
                }
            }
            if (!selected.isEmpty() && selected.stream().allMatch(SelectedModel.EMPTY::equals))
                return IconImage.still(transparent(icon.canvas()));
            IconImage rendered = null;
            for (var chosen : selected) {
                if (chosen.equals(SelectedModel.EMPTY)) continue;
                var model = merged(chosen.id(), icon.modelData(), new HashSet<>());
                if (model == null) continue;
                if (chosen.special() != null) {
                    String skin = string(chosen.special(), "type", "").endsWith("player_head")
                            ? profileTexture(icon.skin()) : null;
                    model = SpecialItemModels.resolve(
                            model, chosen.special(), skin, icon.bannerPatterns(), this);
                    if (model == null) continue;
                }
                var tints = ItemTints.resolve(chosen.tints(), this, icon.potionColour());
                // 1.21.3 及更早的原版药水模型没有物品定义，客户端直接给药液所在的第零层着色。
                if (item == null && (chosen.id().equals("minecraft:item/potion")
                        || chosen.id().equals("minecraft:item/splash_potion")
                        || chosen.id().equals("minecraft:item/lingering_potion")
                        || chosen.id().equals("minecraft:item/tipped_arrow"))) {
                    tints = new ItemTints(new int[]{icon.potionColour() == null ? 0x385dc6 : icon.potionColour()});
                }
                IconImage layer = renderAnimation(model, icon.canvas(), tints);
                if (layer == null && ("minecraft:item/air".equals(chosen.id()) || "item/air".equals(chosen.id())))
                    layer = IconImage.still(transparent(icon.canvas()));
                if (layer == null) continue;
                if (rendered == null) rendered = layer;
                else rendered = overlay(rendered, layer);
            }
            if (rendered != null) return rendered;
            if (id.equals("minecraft:air")) return IconImage.still(transparent(icon.canvas()));
            for (String folder : List.of("item/", "block/", "")) {
                String textureId = prefix + folder + name;
                var sequence = textureSequence(textureId);
                if (sequence != null) {
                    var png = texture(textureId);
                    var frames = new ArrayList<BufferedImage>();
                    var ticks = new ArrayList<Integer>();
                    for (int index = 0; index < sequence.frames().size(); index++) {
                        var textureFrame = sequence.frames().get(index);
                        frames.add(ModelRenderer.sprite(new JsonObject(),
                                sequence.frame(png, index), icon.canvas()));
                        ticks.add(textureFrame.ticks());
                    }
                    return new IconImage(frames, ticks);
                }
            }
        }
        return null;
    }

    private String profileTexture(String id) throws IOException {
        if (id == null) return null;
        String hash = id.substring(id.lastIndexOf('/') + 1);
        if (!hash.matches("[0-9a-f]{32,64}")) return null;
        String ref = "cer_web:profile/" + hash;
        String key = path(ref, "textures", ".png");
        if (!textures.containsKey(key)) {
            BufferedImage skin = null;
            if (skins != null && Files.isRegularFile(skins.resolve(hash + ".png")))
                skin = ImageIO.read(skins.resolve(hash + ".png").toFile());
            if (skin != null && skin.getWidth() == 2 * skin.getHeight()) {
                var square = new BufferedImage(skin.getWidth(), skin.getWidth(), BufferedImage.TYPE_INT_ARGB);
                var g = square.createGraphics();
                g.drawImage(skin, 0, 0, null);
                g.dispose();
                skin = square;
            }
            textures.put(key, Optional.ofNullable(skin));
        }
        return ref;
    }

    private void select(JsonObject node, Catalog.Icon icon, List<SelectedModel> selected) {
        if (node == null) return;
        String type = string(node, "type", "").replace("minecraft:", "");
        switch (type) {
            case "empty" -> selected.add(SelectedModel.EMPTY);
            case "model" -> selected.add(new SelectedModel(
                    node.get("model").getAsString(), null, node.getAsJsonArray("tints")));
            case "special" -> selected.add(new SelectedModel(node.get("base").getAsString(), node.getAsJsonObject("model")));
            case "composite" ->
                    node.getAsJsonArray("models")
                            .forEach(n -> select(n.getAsJsonObject(), icon, selected));
            case "range_dispatch" -> {
                var chosen = node.getAsJsonObject("fallback");
                {
                    double value =
                            string(node, "property", "").endsWith("custom_model_data")
                                    ? icon.modelData()
                                            * (node.has("scale")
                                                    ? node.get("scale").getAsDouble()
                                                    : 1)
                                    : 0;
                    double last = Double.NEGATIVE_INFINITY;
                    for (var branch : node.getAsJsonArray("entries")) {
                        var b = branch.getAsJsonObject();
                        double threshold = b.get("threshold").getAsDouble();
                        if (value >= threshold && threshold >= last) {
                            chosen = b.getAsJsonObject("model");
                            last = threshold;
                        }
                    }
                }
                select(chosen, icon, selected);
            }
            case "condition" -> select(node.getAsJsonObject("on_false"), icon, selected);
            case "select" -> {
                var chosen = node.getAsJsonObject("fallback");
                String value = switch (string(node, "property", "").replace("minecraft:", "")) {
                    case "display_context" -> "gui";
                    case "custom_model_data" -> {
                        int index = node.has("index") ? node.get("index").getAsInt() : 0;
                        yield index >= 0 && index < icon.modelStrings().size() ? icon.modelStrings().get(index) : null;
                    }
                    default -> null;
                };
                if (value != null) {
                    for (var entry : node.getAsJsonArray("cases")) {
                        var branch = entry.getAsJsonObject();
                        var match = branch.get("when");
                        if (match.isJsonPrimitive() && match.getAsString().equals(value)
                                || match.isJsonArray()
                                        && match.getAsJsonArray()
                                                .contains(new JsonPrimitive(value)))
                            chosen = branch.getAsJsonObject("model");
                    }
                }
                select(chosen, icon, selected);
            }
        }
    }

    private JsonObject merged(String id, int cmd, Set<String> seen) throws IOException {
        if (!seen.add(id)) return null;
        var child = json("models", id);
        if (child == null) return null;
        if (cmd != 0 && child.has("overrides")) {
            for (var override : child.getAsJsonArray("overrides").asList().reversed()) {
                var b = override.getAsJsonObject();
                var p = b.getAsJsonObject("predicate");
                if (p.size() == 1
                        && p.has("custom_model_data")
                        && cmd >= p.get("custom_model_data").getAsDouble())
                    return merged(b.get("model").getAsString(), cmd, seen);
            }
        }
        String parent = string(child, "parent", "");
        var merged = parent.isEmpty() ? null : merged(parent, cmd, seen);
        if (merged == null) merged = new JsonObject();
        for (var entry : child.entrySet()) {
            if (entry.getValue().isJsonObject()
                    && merged.has(entry.getKey())
                    && merged.get(entry.getKey()).isJsonObject()) {
                var object = merged.getAsJsonObject(entry.getKey());
                entry.getValue()
                        .getAsJsonObject()
                        .entrySet()
                        .forEach(e -> object.add(e.getKey(), e.getValue()));
            } else merged.add(entry.getKey(), entry.getValue().deepCopy());
        }
        return merged;
    }

    static String string(JsonObject o, String key, String fallback) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive()
                ? o.get(key).getAsString()
                : fallback;
    }

    BufferedImage ref(JsonObject model, String ref) throws IOException {
        return ref(model, ref, 0);
    }

    BufferedImage ref(JsonObject model, String ref, long tick) throws IOException {
        ref = resolveTextureRef(model, ref);
        if (ref == null) return null;
        var sequence = textureSequence(ref);
        var texture = texture(ref);
        return texture == null ? null : sequence.frame(texture, tick);
    }

    private static String resolveTextureRef(JsonObject model, String ref) {
        var dict = model.getAsJsonObject("textures");
        for (int n = 0; ref != null && ref.startsWith("#") && n < 32; n++) {
            JsonElement binding = dict == null ? null : dict.get(ref.substring(1));
            if (binding == null) return null;
            ref = binding.isJsonObject() ? string(binding.getAsJsonObject(), "sprite", null)
                    : binding.isJsonPrimitive() ? binding.getAsString() : null;
        }
        return ref;
    }

    private IconImage renderAnimation(JsonObject model, int canvas, ItemTints tints) throws IOException {
        var sequences = new LinkedHashSet<TextureSequence>();
        var references = new LinkedHashSet<String>();
        if (model.has("elements")) {
            for (var element : model.getAsJsonArray("elements")) {
                var faces = element.getAsJsonObject().getAsJsonObject("faces");
                if (faces == null) continue;
                for (var face : faces.entrySet()) {
                    String reference = resolveTextureRef(model,
                            string(face.getValue().getAsJsonObject(), "texture", null));
                    if (reference != null) references.add(reference);
                }
            }
        }
        for (int i = 0; i < 16; i++) {
            String reference = resolveTextureRef(model, "#layer" + i);
            if (reference == null) break;
            references.add(reference);
        }
        String particle = resolveTextureRef(model, "#particle");
        if (particle != null) references.add(particle);
        for (String reference : references) {
            var sequence = textureSequence(reference);
            if (sequence != null && sequence.animated()) sequences.add(sequence);
        }
        var timeline = timeline(sequences.stream().map(sequence -> sequence.frames().stream()
                .map(TextureFrame::ticks).toList()).toList());
        var frames = new ArrayList<BufferedImage>();
        for (long tick : timeline.ticks()) {
            var frame = renderAtTick(model, canvas, tints, tick);
            if (frame == null) return null;
            frames.add(frame);
        }
        return new IconImage(frames, timeline.durations());
    }

    private BufferedImage renderAtTick(JsonObject model, int canvas, ItemTints tints, long tick)
            throws IOException {
        if (model.has("elements")) {
            var icon = ModelRenderer.draw(model, this, canvas, tints, tick);
            if (icon != null) return icon;
        }
        BufferedImage icon = null;
        for (int i = 0; i < 16; i++) {
            var layer = ref(model, "#layer" + i, tick);
            if (layer == null) break;
            layer = tints.apply(layer, i);
            icon = icon == null ? layer : overlay(icon, layer);
        }
        if (icon != null) return ModelRenderer.sprite(model, icon, canvas);
        var particle = ref(model, "#particle", tick);
        return particle == null ? null : ModelRenderer.sprite(model, particle, canvas);
    }

    private static Timeline timeline(List<List<Integer>> cycles) {
        long loop = 1;
        for (var durations : cycles) {
            long period = durations.stream().mapToLong(Integer::longValue).sum();
            if (period > 0) loop = lcm(loop, period);
        }
        var ticks = new TreeSet<Long>();
        ticks.add(0L);
        for (var durations : cycles) {
            long period = durations.stream().mapToLong(Integer::longValue).sum();
            if (period <= 0) continue;
            for (long start = 0; start < loop; start += period) {
                long at = start;
                for (int duration : durations) {
                    if (at > 0 && at < loop) ticks.add(at);
                    at += duration;
                }
            }
        }
        var ordered = List.copyOf(ticks);
        var frameTicks = new ArrayList<Integer>();
        for (int i = 0; i < ordered.size(); i++) {
            long next = i + 1 < ordered.size() ? ordered.get(i + 1) : loop;
            frameTicks.add((int) Math.max(1, next - ordered.get(i)));
        }
        return new Timeline(ordered, frameTicks);
    }

    private static long lcm(long left, long right) {
        return left / gcd(left, right) * right;
    }

    private static long gcd(long left, long right) {
        while (right != 0) {
            long next = left % right;
            left = right;
            right = next;
        }
        return left;
    }

    private static BufferedImage frameAt(IconImage image, long tick) {
        int total = image.frameTicks().stream().mapToInt(Integer::intValue).sum();
        int offset = (int) Math.floorMod(tick, total);
        for (int i = 0; i < image.frameTicks().size(); i++) {
            int duration = image.frameTicks().get(i);
            if (offset < duration) return image.frames().get(i);
            offset -= duration;
        }
        return image.frames().getLast();
    }

    private static IconImage overlay(IconImage base, IconImage layer) {
        if (!base.animated() && !layer.animated())
            return IconImage.still(overlay(base.still(), layer.still()));
        var timeline = timeline(List.of(base.frameTicks(), layer.frameTicks()));
        var frames = new ArrayList<BufferedImage>();
        for (long tick : timeline.ticks())
            frames.add(overlay(frameAt(base, tick), frameAt(layer, tick)));
        return new IconImage(frames, timeline.durations());
    }

    private static BufferedImage overlay(BufferedImage base, BufferedImage layer) {
        var out = new BufferedImage(Math.max(base.getWidth(), layer.getWidth()),
                Math.max(base.getHeight(), layer.getHeight()), BufferedImage.TYPE_INT_ARGB);
        var g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(base, 0, 0, out.getWidth(), out.getHeight(), null);
        g.drawImage(layer, 0, 0, out.getWidth(), out.getHeight(), null);
        g.dispose();
        return out;
    }

    public void close() throws IOException {
        for (var pack : packs) if (pack.zip() != null) pack.zip().close();
    }
}
