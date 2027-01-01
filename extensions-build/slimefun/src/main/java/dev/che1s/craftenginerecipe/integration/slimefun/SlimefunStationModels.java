package dev.che1s.craftenginerecipe.integration.slimefun;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** 从 Slimefun 外部资源包生成可跨 2x2 GUI 区域显示的工作台模型。 */
final class SlimefunStationModels {
    static final String NAMESPACE = "cer_slimefun_gui";
    static final String MODEL_DIRECTORY = "workstation_2x2";

    private static final String SOURCE_FILE = "CraftEngine/merge/Slimefun.zip";
    private static final String SOURCE_ITEM_PREFIX = "assets/sf_rebuild/items/";
    private static final String RESOURCE_ROOT =
            "CraftEngineRecipe/resources/cer_slimefun_gui/resourcepack/assets/" + NAMESPACE;
    private static final String INSTALLED_RESOURCE_ROOT =
            "CraftEngine/resources/CraftEngineRecipe/subpacks/cer_slimefun_gui/"
                    + "resourcepack/assets/" + NAMESPACE;
    private static final String INSTALLED_STATE =
            "CraftEngine/resources/CraftEngineRecipe/subpacks/cer_slimefun_gui/"
                    + ".workstation-models.state";
    private static final String STATE_ROOT = "CraftEngineRecipe/extdata/slimefun";
    private static final String GENERATOR_VERSION = "17";
    // 工作台放在 2x2 区域的左上槽位。模型放大 2 倍后，向右、向下各补半个槽位，
    // 使 oversized 包围盒从当前槽位开始恰好覆盖 2x2；GUI 的 Y 轴正方向向上。
    private static final int GUI_TRANSLATION_X = 8;
    private static final int GUI_TRANSLATION_Y = -8;
    private static final int GUI_3D_ROTATION_X = 30;
    private static final int GUI_3D_ROTATION_Y = 225;
    private static final float GUI_2D_SCALE = 2.0f;
    private static final float GUI_3D_SCALE = 1.2f;
    private static final Pattern ITEM_FILE = Pattern.compile("(.+)_(\\d+)\\.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Set<String> itemModels;

    private SlimefunStationModels(Set<String> itemModels) {
        this.itemModels = Set.copyOf(itemModels);
    }

    static SlimefunStationModels empty() {
        return new SlimefunStationModels(Set.of());
    }

    static SlimefunStationModels install(Path pluginsFolder, Logger logger) {
        return install(pluginsFolder, logger, Set.of());
    }

    static SlimefunStationModels install(Path pluginsFolder, Logger logger,
                                         Set<StationModelRequest> requests) {
        if (pluginsFolder == null) return empty();
        Path source = pluginsFolder.resolve(SOURCE_FILE);
        if (!Files.isRegularFile(source)) return empty();
        Path resources = pluginsFolder.resolve(RESOURCE_ROOT);
        Path installedResources = pluginsFolder.resolve(INSTALLED_RESOURCE_ROOT);
        Path state = pluginsFolder.resolve(STATE_ROOT).resolve("station-models.state");
        Path installedState = pluginsFolder.resolve(INSTALLED_STATE);
        try {
            String requestStamp = requests.stream().map(StationModelRequest::serialized)
                    .sorted().reduce("", (left, right) -> left + "," + right);
            String stamp = GENERATOR_VERSION + ":" + Files.size(source) + ":"
                    + Files.getLastModifiedTime(source).toMillis() + ":"
                    + Integer.toHexString(requestStamp.hashCode());
            Path itemDirectory = resources.resolve("items").resolve(MODEL_DIRECTORY);
            Path modelDirectory = resources.resolve("models").resolve(MODEL_DIRECTORY);
            if (stamp.equals(readState(state)) && Files.isDirectory(itemDirectory)
                    && Files.isDirectory(modelDirectory)) {
                if (!stamp.equals(readState(installedState))) {
                    mirror(resources, installedResources);
                    writeState(installedState, stamp);
                }
                return new SlimefunStationModels(existingModels(itemDirectory));
            }
            Files.createDirectories(itemDirectory);
            Files.createDirectories(modelDirectory);
            Generated generated = generate(source, itemDirectory, modelDirectory, requests);
            normalizeModels(modelDirectory);
            mirror(resources, installedResources);
            writeState(state, stamp);
            writeState(installedState, stamp);
            if (logger != null) {
                logger.info("已生成 " + generated.itemModels().size()
                        + " 个 Slimefun 2x2 工作台 GUI 模型。");
            }
            return new SlimefunStationModels(existingModels(itemDirectory));
        } catch (IOException | RuntimeException error) {
            if (logger != null) {
                logger.warning("无法生成 Slimefun 2x2 工作台 GUI 模型：" + error.getMessage());
            }
            return empty();
        }
    }

    NamespacedKey itemModel(Material material, int customModelData) {
        if (material == null || material == Material.AIR
                || material == Material.CAVE_AIR || material == Material.VOID_AIR) return null;
        String materialId = material.getKey().getKey();
        String id = customModelData > 0 ? materialId + "_" + customModelData
                : "default_" + materialId;
        return this.itemModels.contains(id)
                ? new NamespacedKey(NAMESPACE, MODEL_DIRECTORY + "/" + id) : null;
    }

    private static Generated generate(Path source, Path itemDirectory, Path modelDirectory,
                                      Set<StationModelRequest> requests)
            throws IOException {
        Set<String> itemModels = new LinkedHashSet<>();
        Set<String> models = new LinkedHashSet<>();
        Map<String, Boolean> modelTypes = new HashMap<>();
        Set<String> requestedIds = new LinkedHashSet<>();
        Set<Material> defaultMaterials = new LinkedHashSet<>();
        for (StationModelRequest request : requests) {
            if (request.material() == null || request.material() == Material.AIR
                    || request.material() == Material.CAVE_AIR
                    || request.material() == Material.VOID_AIR) continue;
            if (request.customModelData() > 0) {
                requestedIds.add(request.material().getKey().getKey()
                        + "_" + request.customModelData());
            } else {
                defaultMaterials.add(request.material());
            }
        }
        try (ZipFile zip = new ZipFile(source.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(SOURCE_ITEM_PREFIX)
                        || !name.endsWith(".json")) continue;
                String fileName = name.substring(SOURCE_ITEM_PREFIX.length());
                Matcher matcher = ITEM_FILE.matcher(fileName);
                if (!matcher.matches()) continue;
                String itemId = matcher.group(1) + "_" + matcher.group(2);
                if (!requestedIds.contains(itemId)) continue;
                String sourceDefinition;
                try (var input = zip.getInputStream(entry)) {
                    sourceDefinition = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                }
                JsonObject definition = GSON.fromJson(sourceDefinition, JsonObject.class);
                if (definition == null || !definition.has("model")) continue;
                rewriteModelReferences(definition.get("model"), models);
                definition.addProperty("oversized_in_gui", true);
                write(itemDirectory.resolve(itemId + ".json"), GSON.toJson(definition));
                itemModels.add(itemId);
            }
            for (String model : models) {
                modelTypes.put(model, isThreeDimensional(zip, model, new LinkedHashSet<>()));
            }
        }
        // 资源包更新后，原来可用的机器外观可能被移除。
        for (String id : requestedIds) {
            if (!itemModels.contains(id)) Files.deleteIfExists(itemDirectory.resolve(id + ".json"));
        }
        for (String model : models) {
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("parent", model);
            applyGuiDisplay(wrapper, modelTypes.getOrDefault(model, false));
            write(modelDirectory.resolve(modelPath(model) + ".json"), GSON.toJson(wrapper));
        }
        generateDefaultMaterials(itemDirectory, modelDirectory, itemModels, defaultMaterials);
        return new Generated(Set.copyOf(itemModels));
    }

    private static boolean isThreeDimensional(ZipFile zip, String model, Set<String> visiting) {
        String normalized = model.contains(":") ? model : "minecraft:" + model;
        if (!visiting.add(normalized)) return false;
        int separator = normalized.indexOf(':');
        String namespace = normalized.substring(0, separator);
        String path = normalized.substring(separator + 1);
        ZipEntry entry = zip.getEntry("assets/" + namespace + "/models/" + path + ".json");
        if (entry == null) {
            return namespace.equals("minecraft") && path.startsWith("block/");
        }
        JsonObject definition;
        try (var input = zip.getInputStream(entry)) {
            definition = GSON.fromJson(new String(input.readAllBytes(), StandardCharsets.UTF_8),
                    JsonObject.class);
        } catch (IOException error) {
            return false;
        }
        if (definition == null) return false;
        JsonElement elements = definition.get("elements");
        if (elements != null && elements.isJsonArray()
                && !elements.getAsJsonArray().isEmpty()) return true;
        JsonElement parent = definition.get("parent");
        if (parent == null || !parent.isJsonPrimitive()) return false;
        String parentKey = parent.getAsString();
        if (!parentKey.contains(":")) parentKey = "minecraft:" + parentKey;
        if (parentKey.equals("minecraft:item/generated")
                || parentKey.equals("minecraft:item/handheld")
                || parentKey.equals("minecraft:builtin/generated")) return false;
        if (parentKey.startsWith("minecraft:block/")) return true;
        return isThreeDimensional(zip, parentKey, visiting);
    }

    private static void rewriteModelReferences(JsonElement element, Set<String> models) {
        if (element == null || element.isJsonNull()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                rewriteModelReferences(child, models);
            }
            return;
        }
        if (!element.isJsonObject()) return;
        JsonObject object = element.getAsJsonObject();
        JsonElement type = object.get("type");
        JsonElement model = object.get("model");
        if (type != null && type.isJsonPrimitive()
                && type.getAsString().toLowerCase(Locale.ROOT).endsWith(":model")
                && model != null && model.isJsonPrimitive()) {
            String sourceModel = model.getAsString();
            models.add(sourceModel);
            object.addProperty("model", NAMESPACE + ":" + MODEL_DIRECTORY + "/"
                    + modelPath(sourceModel));
            return;
        }
        for (var entry : new ArrayList<>(object.entrySet())) {
            rewriteModelReferences(entry.getValue(), models);
        }
    }

    private static String modelPath(String model) {
        String normalized = model.toLowerCase(Locale.ROOT).replace(':', '/')
                .replaceAll("[^a-z0-9_./-]+", "_")
                .replaceAll("^/+|/+$", "");
        return normalized.isBlank() ? "unknown" : normalized;
    }

    private static Set<String> existingModels(Path itemDirectory) throws IOException {
        Set<String> models = new LinkedHashSet<>();
        try (Stream<Path> files = Files.walk(itemDirectory)) {
            files.filter(Files::isRegularFile)
                    .map(path -> itemDirectory.relativize(path).toString().replace('\\', '/'))
                    .filter(name -> name.endsWith(".json"))
                    .map(name -> name.substring(0, name.length() - ".json".length()))
                    .forEach(models::add);
        }
        return models;
    }

    private static void generateDefaultMaterials(Path itemDirectory, Path modelDirectory,
                                                  Set<String> itemModels,
                                                  Set<Material> materials) throws IOException {
        for (Material material : materials) {
            if (material == null || material == Material.AIR
                    || material == Material.CAVE_AIR || material == Material.VOID_AIR) continue;
            String materialId = material.getKey().getKey();
            if (!supportsDefaultGuiModel(materialId)) continue;
            String itemId = "default_" + materialId;
            String parent = (material.isBlock() ? "minecraft:block/" : "minecraft:item/") + materialId;
            boolean threeDimensional = material.isBlock();
            if (material == Material.PLAYER_HEAD) {
                parent = "minecraft:item/template_skull";
                threeDimensional = false;
            } else if (materialId.endsWith("_head") || materialId.endsWith("_skull")) {
                parent = "minecraft:item/" + materialId;
                threeDimensional = false;
            } else if (material == Material.BEEHIVE) {
                parent = "minecraft:block/beehive_empty";
            } else if (material == Material.RESPAWN_ANCHOR) {
                parent = "minecraft:block/respawn_anchor_0";
            }
            JsonObject item = new JsonObject();
            JsonObject model = new JsonObject();
            model.addProperty("type", "minecraft:model");
            model.addProperty("model", NAMESPACE + ":" + MODEL_DIRECTORY + "/default/" + materialId);
            item.add("model", model);
            item.addProperty("oversized_in_gui", true);
            write(itemDirectory.resolve(itemId + ".json"), GSON.toJson(item));

            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("parent", parent);
            applyGuiDisplay(wrapper, threeDimensional);
            write(modelDirectory.resolve("default/" + materialId + ".json"), GSON.toJson(wrapper));
            itemModels.add(itemId);
        }
        removeUnsupportedDefaultModels(itemDirectory, modelDirectory);
    }

    private static boolean supportsDefaultGuiModel(String materialId) {
        return !materialId.endsWith("_head")
                && !materialId.endsWith("_skull")
                && !materialId.endsWith("_leaves")
                && !Set.of("short_grass", "tall_grass", "fern", "large_fern",
                        "vine", "lily_pad", "sugar_cane", "cobweb").contains(materialId);
    }

    private static void removeUnsupportedDefaultModels(Path itemDirectory, Path modelDirectory)
            throws IOException {
        try (Stream<Path> items = Files.list(itemDirectory)) {
            for (Path item : items.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        if (!name.startsWith("default_") || !name.endsWith(".json")) return false;
                        String material = name.substring("default_".length(),
                                name.length() - ".json".length());
                        return !supportsDefaultGuiModel(material);
                    }).toList()) {
                Files.deleteIfExists(item);
            }
        }
        Path defaults = modelDirectory.resolve("default");
        if (!Files.isDirectory(defaults)) return;
        try (Stream<Path> models = Files.list(defaults)) {
            for (Path model : models.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString();
                        if (!name.endsWith(".json")) return false;
                        return !supportsDefaultGuiModel(
                                name.substring(0, name.length() - ".json".length()));
                    }).toList()) {
                Files.deleteIfExists(model);
            }
        }
    }

    private static void applyGuiDisplay(JsonObject wrapper, boolean threeDimensional) {
        wrapper.addProperty("gui_light", threeDimensional ? "side" : "front");
        JsonObject display = wrapper.has("display") && wrapper.get("display").isJsonObject()
                ? wrapper.getAsJsonObject("display") : new JsonObject();
        JsonObject gui = display.has("gui") && display.get("gui").isJsonObject()
                ? display.getAsJsonObject("gui") : new JsonObject();
        if (threeDimensional) {
            JsonArray rotation = new JsonArray();
            rotation.add(GUI_3D_ROTATION_X);
            rotation.add(GUI_3D_ROTATION_Y);
            rotation.add(0);
            gui.add("rotation", rotation);
        } else {
            gui.remove("rotation");
        }
        JsonArray translation = new JsonArray();
        translation.add(GUI_TRANSLATION_X);
        translation.add(GUI_TRANSLATION_Y);
        translation.add(0);
        gui.add("translation", translation);
        JsonArray scale = new JsonArray();
        float value = threeDimensional ? GUI_3D_SCALE : GUI_2D_SCALE;
        scale.add(value);
        scale.add(value);
        scale.add(value);
        gui.add("scale", scale);
        display.add("gui", gui);
        wrapper.add("display", display);
    }

    private static void normalizeModels(Path modelDirectory) throws IOException {
        try (Stream<Path> files = Files.walk(modelDirectory)) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonObject wrapper = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
                        JsonObject.class);
                if (wrapper == null) continue;
                if (!wrapper.has("gui_light")) wrapper.addProperty("gui_light", "front");
                JsonObject display = wrapper.has("display")
                        && wrapper.get("display").isJsonObject()
                        ? wrapper.getAsJsonObject("display") : new JsonObject();
                JsonObject gui = display.has("gui") && display.get("gui").isJsonObject()
                        ? display.getAsJsonObject("gui") : new JsonObject();
                JsonArray translation = new JsonArray();
                translation.add(GUI_TRANSLATION_X);
                translation.add(GUI_TRANSLATION_Y);
                translation.add(0);
                gui.add("translation", translation);
                JsonArray scale = new JsonArray();
                float value = "side".equals(wrapper.get("gui_light").getAsString())
                        ? GUI_3D_SCALE : GUI_2D_SCALE;
                scale.add(value);
                scale.add(value);
                scale.add(value);
                gui.add("scale", scale);
                display.add("gui", gui);
                wrapper.add("display", display);
                write(file, GSON.toJson(wrapper));
            }
        }
    }

    private static void mirror(Path source, Path target) throws IOException {
        try (Stream<Path> files = Files.walk(source)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String path = source.relativize(file).toString().replace('\\', '/');
                if (!path.startsWith("items/" + MODEL_DIRECTORY + "/")
                        && !path.startsWith("models/" + MODEL_DIRECTORY + "/")) continue;
                Path destination = target.resolve(path);
                Files.createDirectories(destination.getParent());
                byte[] bytes = Files.readAllBytes(file);
                if (!Files.isRegularFile(destination)
                        || !java.util.Arrays.equals(bytes, Files.readAllBytes(destination))) {
                    Files.write(destination, bytes);
                }
            }
        }
    }

    private static void writeState(Path state, String value) throws IOException {
        Files.createDirectories(state.getParent());
        Files.writeString(state, value, StandardCharsets.UTF_8);
    }

    private static String readState(Path state) {
        try {
            return Files.isRegularFile(state) ? Files.readString(state, StandardCharsets.UTF_8) : "";
        } catch (IOException ignored) {
            return "";
        }
    }

    private static void write(Path target, String value) throws IOException {
        Files.createDirectories(target.getParent());
        if (!Files.isRegularFile(target) || !Files.readString(target, StandardCharsets.UTF_8).equals(value)) {
            Files.writeString(target, value, StandardCharsets.UTF_8);
        }
    }

    private record Generated(Set<String> itemModels) {
    }

    record StationModelRequest(Material material, int customModelData) {
        String serialized() {
            return (this.material == null ? "air" : this.material.getKey().toString())
                    + ":" + this.customModelData;
        }
    }
}
