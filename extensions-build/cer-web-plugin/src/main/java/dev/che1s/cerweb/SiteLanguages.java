package dev.che1s.cerweb;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 静态目录中可编辑的界面词条以及按语言分别导出的内容。 */
final class SiteLanguages {
    private static final Gson JSON = new Gson();

    // 旧版安装会将默认页脚写入 ui.json。按语言精确匹配两版默认文案的 UTF-8 SHA-256，
    // 使未改动的词条跟随新翻译，同时保留管理员编辑过的页脚。
    private static final Map<String, List<String>> LEGACY_FOOTERS = Map.of(
            "zh_CN", List.of("62e52965fd4dc984820d0385f2cba3584acd61452e6dd58e2d8e1770fe547a94",
                    "42091edaf6108149ca7893f0cab55282d50a778abb62cedf84f9bdfead97e22b"),
            "zh_TW", List.of("31968c8bb7f729250d32106161770f9fe5ca2a93f8cec67fec1672dfaf43b7e9",
                    "e69598698197c8036d38c95903e13e7a8b0fe786542b20774282f86881e6598c"),
            "en_US", List.of("6826315f98258a02f10a7177c354843a4496a5d3def45316c06484f3377613fe",
                    "5525252bc5483a7255eb999959ae0960b50706d8040fcf4b9abe3bc62bba305a"),
            "de_DE", List.of("b222782f10cba37070b726a3b368666cbe4e4b39ea594d2a5f340612ef825afc",
                    "35eb08b342b9bdc791abae8031c499ecbd14fac1d204a578d7f32d254c48b1fc"),
            "es_ES", List.of("1a68bc93c16ea4760be36ce4462eb45ef19b54c8c1d02e7d073e47bf274e9859",
                    "584bc7be3b552af550dc6f0145a779d2702f984e01fbcf47519137112cbe9cca"),
            "fr_FR", List.of("e80ca590170b7a355513b307337add00883b866f850aee9d0c4410234301835c",
                    "eb3121b0c639e97f401d66eade820fd0cde99d09411e0c3a6b0a80798017f834"),
            "ja_JP", List.of("184c0d375d465d5d82602bcf83acd36b00a2ebdf66c650f0dd6fba6604356631",
                    "1c70d3ced6e65d43fa752144af94a353aa318150fd92b206cb71ce8dcc829ce7"),
            "ko_KR", List.of("196ccc6532dd0e0391e3213c5a361b86609bd7ea21f6981e354f3ebb861fab48",
                    "731c77b879dcbd896a980c93b2d758d09e9acded04f144516a846d74c55eb75c"),
            "ru_RU", List.of("f0fbe3b635ff5f430120b06499d2e43861945a39f3a6cec39c5db979ce6c74fb",
                    "a95e0f767232cd3107ceff62f13740ec6c800de1c88f31944f42bf62bf166265"));

    private SiteLanguages() {}

    static void install(Path languages, Collection<String> locales) throws IOException {
        for (String locale : locales) {
            Path file = languages.resolve(locale).resolve("ui.json");
            if (Files.exists(file)) continue;
            Files.createDirectories(file.getParent());
            // 首次安装时将完整词典写到可编辑目录，已有文件则予以保留。
            Path temporary = Files.createTempFile(file.getParent(), ".ui-", ".tmp");
            try (InputStream in = defaults(locale)) {
                Files.copy(in, temporary, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temporary, file);
                } catch (FileAlreadyExistsException ignored) {
                    // 另一个安装进程或管理员已在此期间创建文件。
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private static InputStream defaults(String locale) throws IOException {
        InputStream stream = SiteLanguages.class.getResourceAsStream("/web-lang/" + locale + ".json");
        if (stream == null && !LanguageManager.DEFAULT_LOCALE.equals(locale)) return defaults(LanguageManager.DEFAULT_LOCALE);
        if (stream == null) throw new IOException("Missing bundled web interface dictionary for " + locale);
        return stream;
    }

    static JsonObject interfaceText(Path languages, String locale) throws IOException {
        JsonObject result;
        try (var reader = new InputStreamReader(defaults(locale), StandardCharsets.UTF_8)) {
            result = dictionary(reader, "bundled web language " + locale);
        }
        Path file = languages.resolve(locale).resolve("ui.json");
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                JsonObject edits = dictionary(reader, file.toString());
                JsonElement copyright = edits.get("copyright");
                if (copyright != null && copyright.isJsonPrimitive()
                        && isLegacyFooter(locale, copyright.getAsString())) {
                    edits.remove("copyright");
                }
                override(result, edits, file.toString());
            }
        }
        return result;
    }

    private static boolean isLegacyFooter(String locale, String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return LEGACY_FOOTERS.getOrDefault(locale, List.of()).contains(HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static JsonObject dictionary(Reader reader, String source) throws IOException {
        try {
            JsonElement json = JsonParser.parseReader(reader);
            if (json.isJsonObject()) return json.getAsJsonObject();
        } catch (JsonParseException ex) {
            throw new IOException("Invalid JSON in " + source, ex);
        }
        throw new IOException("Expected a translation object in " + source);
    }

    private static void override(JsonObject defaults, JsonObject edits, String path) throws IOException {
        for (var entry : defaults.entrySet()) {
            JsonElement edit = edits.get(entry.getKey());
            if (edit == null || edit.isJsonNull()) continue;
            if (entry.getValue().isJsonObject() && edit.isJsonObject()) {
                override(entry.getValue().getAsJsonObject(), edit.getAsJsonObject(), path + "." + entry.getKey());
            } else if (entry.getValue().isJsonPrimitive() && edit.isJsonPrimitive()
                    && edit.getAsJsonPrimitive().isString()) {
                entry.setValue(edit);
            } else {
                throw new IOException("Invalid translation value at " + path + "." + entry.getKey());
            }
        }
    }

    static void write(Path source, Path output, CatalogSnapshot catalog) throws IOException {
        for (String locale : catalog.locales()) {
            Path folder = Files.createDirectories(output.resolve(locale));
            writePart(folder.resolve("ui.js"), locale, Map.of("ui", interfaceText(source, locale)));
            var items = new LinkedHashMap<String, Object>();
            items.put("names", catalog.items().stream().map(item -> item.names().get(locale)).toList());
            items.put("lore", catalog.items().stream().map(item -> item.lore().getOrDefault(locale, List.of())).toList());
            writePart(folder.resolve("items.js"), locale, items);
            var recipes = new LinkedHashMap<String, Object>();
            recipes.put("titles", catalog.recipes().stream().map(recipe -> recipe.titles().get(locale)).toList());
            recipes.put("notes", catalog.recipes().stream().map(recipe -> recipe.notes().getOrDefault(locale, List.of())).toList());
            recipes.put("stations", catalog.stationLabels().getOrDefault(locale, Map.of()));
            recipes.put("folders", catalog.folderLabels().getOrDefault(locale, Map.of()));
            writePart(folder.resolve("recipes.js"), locale, recipes);
        }
    }

    private static void writePart(Path file, String locale, Map<String, ?> part) throws IOException {
        // 使用脚本标签加载语言文件，兼容本地打开和通过 FTP 发布的网站。
        String setup = "window.CER_LANG ??= {};\nObject.assign(window.CER_LANG["
                + JSON.toJson(locale) + "] ??= {}, ";
        try (var writer = Files.newBufferedWriter(file)) {
            writer.write(setup);
            JSON.toJson(part, writer);
            writer.write(");\n");
        }
    }
}
