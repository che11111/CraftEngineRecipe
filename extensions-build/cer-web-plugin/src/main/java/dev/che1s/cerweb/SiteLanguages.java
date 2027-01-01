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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 静态目录中可编辑的界面词条以及按语言分别导出的内容。 */
final class SiteLanguages {
    private static final Gson JSON = new Gson();

    // 首次安装时写入的 1.2.0.7 默认页脚也会出现在磁盘词典中。
    private static final Map<String, String> PREVIOUS_COPYRIGHT = Map.of(
            "zh_CN", "部分物品图标来自第三方插件，版权归各自权利人所有。部分页面贴图由 CraftEngineRecipe（CER）提供，版权归原作者所有。请在相应许可范围内使用或转载 CER 资源，其他用途请先取得权利人授权。",
            "zh_TW", "部分物品圖示來自第三方外掛，著作權歸各自權利人所有。部分頁面材質由 CraftEngineRecipe（CER）提供，著作權歸原作者所有。請依相關授權使用或轉載 CER 資源，其他用途請先取得權利人同意。",
            "en_US", "Some item icons come from third-party plugins and belong to their respective rights holders. CraftEngineRecipe (CER) provides some page textures, whose copyright belongs to their creators. Use or redistribute CER assets under the applicable license. Ask the rights holder for permission for any other use.",
            "de_DE", "Einige Gegenstandssymbole stammen aus Drittanbieter-Plugins. Die Rechte liegen bei den jeweiligen Rechteinhabern. Einige Seitentexturen werden von CraftEngineRecipe (CER) bereitgestellt und sind urheberrechtlich durch ihre Urheber geschützt. Für die Nutzung und Weitergabe von CER-Ressourcen gilt die jeweilige Lizenz. Für andere Nutzungen ist die Zustimmung der Rechteinhaber erforderlich.",
            "es_ES", "Algunos iconos de objetos proceden de plugins de terceros y pertenecen a sus respectivos titulares. CraftEngineRecipe (CER) proporciona algunas texturas de las páginas, cuyos derechos pertenecen a sus autores. Utiliza y redistribuye los recursos de CER conforme a la licencia correspondiente. Para otros usos, solicita permiso al titular.",
            "fr_FR", "Certaines icônes d’objets proviennent de plugins tiers et appartiennent à leurs ayants droit respectifs. CraftEngineRecipe (CER) fournit certaines textures des pages, dont les droits appartiennent à leurs auteurs. Utilisez et redistribuez les ressources de CER dans les limites de leur licence. Pour tout autre usage, demandez l’autorisation des ayants droit.",
            "ja_JP", "一部のアイテムアイコンは外部プラグインに由来し、著作権は各権利者に帰属します。ページの一部のテクスチャは CraftEngineRecipe（CER）が提供し、著作権は各作者に帰属します。CER の素材はライセンスの範囲内で使用・再配布してください。それ以外の用途には権利者の許可が必要です。",
            "ko_KR", "일부 아이템 아이콘은 타사 플러그인에서 제공하며 저작권은 각 권리자에게 있습니다. 일부 페이지 텍스처는 CraftEngineRecipe(CER)에서 제공하며 저작권은 원작자에게 있습니다. CER 리소스는 해당 라이선스 범위 안에서 사용하거나 재배포하세요. 그 밖의 용도로 사용하려면 권리자의 허락을 받으세요.",
            "ru_RU", "Часть значков предметов взята из сторонних плагинов. Права на них принадлежат соответствующим правообладателям. Некоторые текстуры страниц предоставлены CraftEngineRecipe (CER), авторские права принадлежат их создателям. Используйте и распространяйте ресурсы CER в рамках соответствующей лицензии. Для других целей получите разрешение правообладателя.");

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
                        && copyright.getAsString().equals(PREVIOUS_COPYRIGHT.get(locale))) {
                    edits.remove("copyright");
                }
                override(result, edits, file.toString());
            }
        }
        return result;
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
