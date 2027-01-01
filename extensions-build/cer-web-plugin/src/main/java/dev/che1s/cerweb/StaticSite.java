package dev.che1s.cerweb;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.stream.JsonWriter;

import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URISyntaxException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.List;

import javax.imageio.ImageIO;

/** 在同级临时目录中生成站点，导出失败时仍可使用上一版。 */
final class StaticSite {
    private static final Gson JSON = new Gson();
    static final int ITEM_DATA_SHARD_SIZE = 512;
    static int export(Path base, CatalogSnapshot catalog, Path vanilla, Map<String, byte[]> generated, List<Path> packs, SiteSounds.Settings sounds, SiteBranding branding, PublishedSite publication, WebProgress progress) throws IOException {
        Path stage = Files.createTempDirectory(base, ".site-");
        try (var assets = new PackAssets(base.resolve("skins"))) {
            if (vanilla != null) assets.add(vanilla);
            assets.add(generated);
            var version = net.momirealms.craftengine.core.util.MinecraftVersion.byName(sounds.version());
            for (Path pack : packs) assets.add(pack, version);
            copyBundledAssets(stage);
            branding.installImages(base, stage);
            Path fonts = base.resolve("fonts");
            Path exportedFonts = Files.createDirectories(stage.resolve("assets/fonts"));
            for (String notice : List.of("FONT-LICENSE.txt", "FONT-SOURCES.txt")) {
                if (Files.isRegularFile(fonts.resolve(notice)))
                    Files.copy(fonts.resolve(notice), exportedFonts.resolve(notice));
            }
            // 将可选的游戏字体嵌入 CSS，使本地打开的网页也能加载字体。
            if (Files.isRegularFile(fonts.resolve("fonts.css")))
                Files.copy(fonts.resolve("fonts.css"), exportedFonts.resolve("fonts.css"));
            else Files.createFile(exportedFonts.resolve("fonts.css"));
            int missing = write(stage, base, catalog, assets, sounds, branding, progress);
            if (Thread.currentThread().isInterrupted())
                throw new InterruptedIOException("Export cancelled");
            publication.publish(stage);
            return missing;
        } finally {
            delete(stage);
        }
    }

    private static int write(Path stage, Path base, CatalogSnapshot catalog, PackAssets assets, SiteSounds.Settings sounds, SiteBranding branding, WebProgress progress) throws IOException {
        Files.createDirectory(stage.resolve("textures"));
        Path dataDir = Files.createDirectories(stage.resolve("data"));
        var missing = new LinkedHashSet<String>();
        var soundFiles = SiteSounds.write(stage, base, assets, sounds, missing);
        Map<String, String> recipeParts =
                writeRecipeParts(stage, catalog, assets, missing, progress);
        // 逐条写入临时目录，避免在内存中同时保留整份目录、JSON 树和最终脚本文本。
        try (var out = Files.newBufferedWriter(dataDir.resolve("recipes.js"))) {
            out.write("window.CER=");
            var json = JSON.newJsonWriter(out);
            json.beginObject();
            json.name("serverName").value(branding.serverName());
            json.name("footerCopyright").value(branding.footerCopyright());
            JSON.toJson(JSON.toJsonTree(RecipePanel.chestInventoryFold()), json.name("inventoryFold"));
            JSON.toJson(JSON.toJsonTree(catalog.stations().values()), json.name("stations"));
            JSON.toJson(JSON.toJsonTree(catalog.locales()), json.name("locales"));
            JSON.toJson(JSON.toJsonTree(soundFiles), json.name("sounds"));
            JSON.toJson(JSON.toJsonTree(catalog.itemAliases()), json.name("itemAliases"));
            json.name("itemDataShardSize").value(ITEM_DATA_SHARD_SIZE);
            JSON.toJson(JSON.toJsonTree(recipeParts), json.name("recipeParts"));
            writeItems(json.name("items"), stage, catalog, assets, missing, progress);
            writeSearchIndex(json.name("search"), catalog);
            writeRecipeIndex(json.name("recipes"), catalog);
            json.endObject();
            out.write(';');
        }
        writeDecodedItemData(dataDir, catalog);
        progress.update("web-write", 0, 0);
        writeOfflineTextures(stage);
        SiteLanguages.write(base.resolve("lang"), stage.resolve("lang"), catalog);
        if (!missing.isEmpty()) Files.write(dataDir.resolve("missing-assets.txt"), missing);
        return missing.size();
    }

    private static void writeDecodedItemData(Path dataDir, CatalogSnapshot catalog) throws IOException {
        Path parts = Files.createDirectories(dataDir.resolve("item-data"));
        for (int start = 0; start < catalog.items().size(); start += ITEM_DATA_SHARD_SIZE) {
            int shard = start / ITEM_DATA_SHARD_SIZE;
            int end = Math.min(catalog.items().size(), start + ITEM_DATA_SHARD_SIZE);
            Path file = parts.resolve(String.format(Locale.ROOT, "part-%03d.js", shard));
            try (var out = Files.newBufferedWriter(file)) {
                out.write("window.CER_ITEM_DATA_PARTS ??= {};\n");
                out.write("window.CER_ITEM_DATA_PARTS[");
                out.write(Integer.toString(shard));
                out.write("]=");
                var json = JSON.newJsonWriter(out);
                json.beginArray();
                for (int index = start; index < end; index++) {
                    var data = catalog.items().get(index).decodedData();
                    if (data == null) json.nullValue();
                    else JSON.toJson(JSON.toJsonTree(data), json);
                }
                json.endArray();
                json.flush();
                out.write(";\n");
            }
        }
    }

    /** 预生成配方结果与全部槽位的物品索引；文本仍复用配方索引，避免重复存储标识符。 */
    private static void writeSearchIndex(JsonWriter json, CatalogSnapshot catalog) throws IOException {
        Map<String, Integer> itemIndexes = new HashMap<>();
        for (int index = 0; index < catalog.items().size(); index++) {
            itemIndexes.putIfAbsent(catalog.items().get(index).id(), index);
        }
        json.beginArray();
        for (var recipe : catalog.recipes()) {
            var resultIndexes = new java.util.TreeSet<Integer>();
            var allIndexes = new java.util.TreeSet<Integer>();
            for (var page : recipe.pages()) {
                for (var slot : page) {
                    allIndexes.addAll(slot.items());
                    if ("result".equals(slot.role())) resultIndexes.addAll(slot.items());
                }
            }
            for (String id : recipe.outputs()) {
                Integer index = itemIndexes.get(id);
                if (index != null) {
                    resultIndexes.add(index);
                    allIndexes.add(index);
                }
            }
            for (var input : recipe.inputs()) {
                for (String id : input.choices()) {
                    Integer index = itemIndexes.get(id);
                    if (index != null) allIndexes.add(index);
                }
            }
            json.beginArray();
            json.beginArray();
            for (Integer index : resultIndexes) json.value(index);
            json.endArray();
            json.beginArray();
            for (Integer index : allIndexes) json.value(index);
            json.endArray();
            json.endArray();
        }
        json.endArray();
    }

    private static void writeItems(JsonWriter json, Path stage, CatalogSnapshot catalog, PackAssets assets,
                                   Set<String> missing, WebProgress progress) throws IOException {
        var icons = new HashMap<Catalog.Icon, String>();
        int count = 0;
        progress.update("web-icons", count, catalog.items().size());
        json.beginArray();
        for (var item : catalog.items()) {
            String file = icons.get(item.icon());
            if (file == null) {
                PackAssets.IconImage image = assets.iconImage(item.icon());
                file = image == null ? "" : writeTexture(stage, image);
                icons.put(item.icon(), file);
            }
            if (file.isEmpty()) missing.add(item.id());
            json.beginObject();
            json.name("id").value(item.id());
            json.name("image").value(file);
            if (item.summaryLines() > 0) json.name("summaryLines").value(item.summaryLines());
            JSON.toJson(JSON.toJsonTree(item.details()), json.name("details"));
            json.endObject();
            progress.update("web-icons", ++count, catalog.items().size());
        }
        json.endArray();
    }

    private static Map<String, String> writeRecipeParts(
            Path stage, CatalogSnapshot catalog, PackAssets assets,
            Set<String> missing, WebProgress progress) throws IOException {
        var panels = new HashMap<RecipePanel, JsonElement>();
        var groups = new LinkedHashMap<String, List<Integer>>();
        for (int index = 0; index < catalog.recipes().size(); index++) {
            groups.computeIfAbsent(catalog.recipes().get(index).station(), ignored -> new ArrayList<>())
                    .add(index);
        }
        Path directory = Files.createDirectories(stage.resolve("data/recipe-parts"));
        var files = new LinkedHashMap<String, String>();
        int count = 0;
        progress.update("web-pages", count, catalog.recipes().size());
        int part = 0;
        for (var group : groups.entrySet()) {
            var recipes = new LinkedHashMap<String, Object>();
            for (Integer index : group.getValue()) {
                var recipe = catalog.recipes().get(index);
                var key = new RecipePanel(recipe.gui(), recipe.rows(), recipe.background());
                var panel = panels.get(key);
                if (panel == null) {
                    panel = JSON.toJsonTree(key.render(assets, stage, missing));
                    panels.put(key, panel);
                }
                recipes.put(Integer.toString(index), Map.of(
                        "pages", recipe.pages(),
                        "gui", panel));
                progress.update("web-pages", ++count, catalog.recipes().size());
            }
            String file = "data/recipe-parts/part-" + String.format(Locale.ROOT, "%03d", part++) + ".js";
            try (var out = Files.newBufferedWriter(stage.resolve(file))) {
                out.write("window.CER_RECIPE_PARTS ??= {};\n");
                out.write("window.CER_RECIPE_PARTS[");
                out.write(JSON.toJson(group.getKey()));
                out.write("]=");
                JSON.toJson(new LinkedHashMap<>(recipes), out);
                out.write(";\n");
            }
            files.put(group.getKey(), file);
        }
        return Map.copyOf(files);
    }

    private static void writeRecipeIndex(JsonWriter json, CatalogSnapshot catalog) throws IOException {
        json.beginArray();
        for (var recipe : catalog.recipes()) {
            json.beginObject();
            json.name("id").value(recipe.id());
            json.name("address").value(recipe.address());
            json.name("station").value(recipe.station());
            JSON.toJson(JSON.toJsonTree(recipe.outputs()), json.name("outputs"));
            JSON.toJson(JSON.toJsonTree(recipe.inputs()), json.name("inputs"));
            JSON.toJson(JSON.toJsonTree(recipe.yields()), json.name("yields"));
            JSON.toJson(JSON.toJsonTree(recipe.uses()), json.name("uses"));
            json.endObject();
        }
        json.endArray();
    }

    static void copyBundledAssets(Path stage) throws IOException {
        Path bundle;
        try {
            bundle = Path.of(StaticSite.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException ex) {
            throw new IOException("Cannot locate CERWeb resources", ex);
        }
        if (Files.isDirectory(bundle)) {
            copySiteTree(bundle.resolve("site"), stage);
        } else {
            try (var jar = FileSystems.newFileSystem(bundle)) {
                copySiteTree(jar.getPath("/site"), stage);
            }
        }
    }

    private static void copySiteTree(Path root, Path stage) throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path source : paths.filter(Files::isRegularFile).toList()) {
                Path target = stage.resolve(root.relativize(source).toString());
                Files.createDirectories(target.getParent());
                Files.copy(source, target);
            }
        }
    }

    // 浏览器会限制画布读取相邻的本地图片文件，
    // 因此仅在从本地站点导出图片时加载这份配套脚本。
    private static void writeOfflineTextures(Path stage) throws IOException {
        try (var textures = Files.list(stage.resolve("textures"));
             var writer = Files.newBufferedWriter(stage.resolve("data/graph-icons.js"))) {
            writer.write("window.CER_GRAPH_ICONS={\n");
            for (Path texture : textures.sorted().toList()) {
                String path = "textures/" + texture.getFileName();
                String png = Base64.getEncoder().encodeToString(Files.readAllBytes(texture));
                writer.write(JSON.toJson(path));
                writer.write(":\"");
                writer.write(png);
                writer.write("\",\n");
            }
            writer.write("};\n");
        }
    }

    static String writeTexture(Path stage, BufferedImage image) throws IOException {
        var encoded = new ByteArrayOutputStream();
        ImageIO.write(image, "png", encoded);
        byte[] png = encoded.toByteArray();
        return writeTextureBytes(stage, "png", png);
    }

    static String writeTexture(Path stage, PackAssets.IconImage image) throws IOException {
        if (!image.animated()) return writeTexture(stage, image.still());
        return writeTextureBytes(stage, "png", ApngWriter.encode(image));
    }

    private static String writeTextureBytes(Path stage, String extension, byte[] bytes)
            throws IOException {
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        String file = "textures/" + HexFormat.of().formatHex(digest) + "." + extension;
        if (Files.notExists(stage.resolve(file))) Files.write(stage.resolve(file), bytes);
        return file;
    }

    static void delete(Path directory) throws IOException {
        if (!Files.exists(directory)) return;
        try (var walk = Files.walk(directory)) {
            for (Path file : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
        }
    }
}
