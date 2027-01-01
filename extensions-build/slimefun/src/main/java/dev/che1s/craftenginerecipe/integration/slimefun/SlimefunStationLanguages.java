package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.jar.JarFile;
import java.util.logging.Logger;

/** 按配方类型、分类和研究的 NamespacedKey 读取当前 Slimefun 安装包中的语言。 */
final class SlimefunStationLanguages {
    private static final List<String> LOCALES = List.of("en_US", "zh_CN", "zh_TW", "de_DE", "es_ES",
            "fr_FR", "ja_JP", "ko_KR", "ru_RU");
    private final Map<String, Bundle> bundles = new LinkedHashMap<>();

    private record Bundle(YamlConfiguration ui, YamlConfiguration recipes,
                          YamlConfiguration categories, YamlConfiguration researches) {}

    static SlimefunStationLanguages load(Function<String, InputStream> source, Path extensionJar,
                                          Path lang, Logger logger) {
        var languages = new SlimefunStationLanguages();
        if (source == null) return languages;
        try (var jar = extensionJar == null ? null : new JarFile(extensionJar.toFile())) {
            for (String locale : LOCALES) {
                String folder = "languages/" + (locale.startsWith("zh_")
                        ? locale.replace('_', '-') : locale.substring(0, 2)) + "/";
                String relative = "lang/" + locale + ".yml";
                var entry = jar == null ? null : jar.getJarEntry(relative);
                var defaults = read(entry == null ? null : jar.getInputStream(entry), relative, logger);
                Path file = lang == null ? null : lang.resolve(locale + ".yml");
                var ui = file != null && Files.isRegularFile(file)
                        ? read(Files.newInputStream(file), file.toString(), logger) : new YamlConfiguration();
                ui.setDefaults(defaults);
                languages.bundles.put(locale, new Bundle(ui,
                        read(source.apply(folder + "recipes.yml"), folder + "recipes.yml", logger),
                        read(source.apply(folder + "categories.yml"), folder + "categories.yml", logger),
                        read(source.apply(folder + "researches.yml"), folder + "researches.yml", logger)));
            }
        } catch (IOException error) {
            logger.warning("无法读取 Slimefun 工作站语言文件：" + error.getMessage());
        }
        return languages;
    }

    private static YamlConfiguration read(InputStream input, String name, Logger logger) {
        var config = new YamlConfiguration();
        if (input == null) return config;
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            config.load(reader);
        } catch (IOException | InvalidConfigurationException error) {
            logger.warning("无法解析 Slimefun 语言文件 " + name + "：" + error.getMessage());
        }
        return config;
    }

    record StationNames(LocalizedText directory, String type, Map<String, String> names) {
        /** 只有配方类型专用的快照图标使用工作站名称，注册物品仍使用其物品译文。 */
        RecipeItem localizePlaceholder(RecipeItem icon) {
            if (icon == null || !icon.provider().equals("slimefun_item") || names.isEmpty()) return icon;
            return new RecipeItem(icon.provider(), icon.id(), icon.icon(), icon.name(), icon.lore(),
                    names, icon.localizedLore());
        }
    }

    StationNames station(String key, RecipeItem icon, String original, SourceText text) {
        if (bundles.isEmpty()) return new StationNames(null, original, Map.of());
        String path = key.replace(':', '.');
        var names = new LinkedHashMap<String, String>();
        var directory = new LinkedHashMap<String, String>();
        String english = bundles.get("en_US").recipes.getString(path + ".name");
        String englishStation = bundles.get("en_US").ui.getString("workstations." + path);
        bundles.forEach((locale, bundle) -> {
            String name = bundle.ui.getString("workstations." + path);
            if (name == null) {
                name = shortName(bundle.recipes.getString(path + ".name"), english);
                if (isChineseFallback(locale, name, path, english)) name = null;
            }
            if ((name == null || name.isBlank()) && !locale.startsWith("zh_")) name = englishStation;
            if ((name == null || name.isBlank()) && !locale.startsWith("zh_")) name = english;
            if (name == null && icon.provider().equals("slimefun") && !icon.localizedNames().isEmpty()) {
                String itemName = icon.localizedName(locale);
                if (itemName != null) name = MiniMessage.miniMessage().stripTags(itemName);
            }
            if (name == null || name.isBlank()) name = original;
            names.put(locale, name);
            String template = bundle.ui.getString("station.name");
            if (template == null) template = "Slimefun · {station}";
            directory.put(locale, template.replace("{station}", name));
        });
        return new StationNames(LocalizedText.of(directory), deferred(names, original, text),
                names.values().stream().allMatch(original::equals) ? Map.of() : Map.copyOf(names));
    }

    private boolean isChineseFallback(String locale, String name, String path, String english) {
        if (name == null || locale.startsWith("zh_")) return false;
        for (String chineseLocale : List.of("zh_CN", "zh_TW")) {
            var chineseBundle = bundles.get(chineseLocale);
            if (chineseBundle == null) continue;
            String chineseName = shortName(chineseBundle.recipes.getString(path + ".name"), english);
            if (name.equals(chineseName)) return true;
        }
        return false;
    }

    /** 部分语言包给本地名称附上英文括注；紧凑的箱子标题只显示当前语言。 */
    private static String shortName(String name, String english) {
        if (name == null || english == null || name.equals(english)) return name;
        for (String suffix : List.of("(" + english + ")", "（" + english + "）")) {
            if (name.endsWith(suffix) && name.length() > suffix.length()) {
                return name.substring(0, name.length() - suffix.length()).stripTrailing();
            }
        }
        return name;
    }

    String note(String key, String original, boolean research, SourceText text) {
        if (key == null || bundles.isEmpty()) return original;
        String kind = research ? "researches" : "groups";
        String path = key.replace(':', '.');
        String namespace = key.split(":", 2)[0];
        var names = new LinkedHashMap<String, String>();
        bundles.forEach((locale, bundle) -> {
            var yaml = research ? bundle.researches : bundle.categories;
            String name = yaml.getString(path);
            if (name == null || name.isBlank()) {
                // 同一研究 ID 可能用于多段剧情；同时匹配原文，避免覆盖服主定制的标签。
                name = bundle.ui.getString("supplemental-notes.by-id." + kind + "." + path + "." + original);
            }
            if (name == null || name.isBlank()) {
                name = bundle.ui.getString("supplemental-notes.by-source." + kind + "." + namespace + "." + original);
            }
            names.put(locale, name == null || name.isBlank() ? original : name);
        });
        return deferred(names, original, text);
    }

    /** CER 描述行支持嵌套延迟文本，由玩家或网页选择语言后再代入外层句子。 */
    private static String deferred(Map<String, String> names, String original, SourceText text) {
        if (names.values().stream().allMatch(original::equals)) return original;
        var arguments = new ArrayList<String>(names.size() * 2);
        names.forEach((locale, name) -> {
            arguments.add(locale);
            arguments.add(name);
        });
        return text.deferred("source-label", original, arguments.toArray());
    }
}
