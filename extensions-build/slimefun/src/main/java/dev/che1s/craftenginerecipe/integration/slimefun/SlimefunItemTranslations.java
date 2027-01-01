package dev.che1s.craftenginerecipe.integration.slimefun;

import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** 在每次导出时按注册 ID 合并内置词典和服主译文，保留不同物品变体各自的原文。 */
final class SlimefunItemTranslations {
    private static final Pattern BUNDLED = Pattern.compile("translations/([a-z]{2}_[A-Z]{2})/[^/]+\\.yml");
    private static final Pattern UI = Pattern.compile("lang/([a-z]{2}_[A-Z]{2})\\.yml");
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private final Set<String> locales = new LinkedHashSet<>();
    private final Map<String, List<Entry>> byId = new LinkedHashMap<>();

    static SlimefunItemTranslations load(Path extensionJar, Path lang, Logger logger) {
        var result = new SlimefunItemTranslations();
        if (extensionJar != null) {
            try (var jar = new JarFile(extensionJar.toFile())) {
                for (var file : jar.stream().sorted(java.util.Comparator.comparing(java.util.jar.JarEntry::getName)).toList()) {
                    var ui = UI.matcher(file.getName());
                    if (ui.matches()) result.locales.add(ui.group(1));
                    var match = BUNDLED.matcher(file.getName());
                    if (!match.matches()) continue;
                    try (var reader = new InputStreamReader(jar.getInputStream(file), StandardCharsets.UTF_8)) {
                        result.read(reader, match.group(1));
                    } catch (InvalidConfigurationException error) {
                        logger.warning("物品词典格式错误：" + file.getName() + "：" + error.getMessage());
                    }
                }
            } catch (IOException error) {
                logger.warning("无法读取 Slimefun 内置物品词典：" + error.getMessage());
            }
        }
        if (lang != null) {
            try {
                installExample(lang);
                try (var paths = Files.find(lang, 2, (path, attr) -> attr.isRegularFile()
                        && path.getParent().getParent().equals(lang) && path.toString().endsWith(".yml"))) {
                    for (Path file : paths.sorted().toList()) {
                        String locale = file.getParent().getFileName().toString();
                        if (!locale.matches("[a-z]{2}_[A-Z]{2}")) continue;
                        try (var reader = Files.newBufferedReader(file)) {
                            result.read(reader, locale);
                        } catch (IOException | InvalidConfigurationException error) {
                            logger.warning("无法读取 Slimefun 物品词典 " + file + "：" + error.getMessage());
                        }
                    }
                }
            } catch (IOException error) {
                logger.warning("无法打开 Slimefun 物品词典目录：" + error.getMessage());
            }
        }
        return result;
    }

    private static void installExample(Path lang) throws IOException {
        Path file = lang.resolve("en_US/overrides.yml");
        if (Files.exists(file)) return;
        Files.createDirectories(file.getParent());
        try (var input = SlimefunItemTranslations.class.getResourceAsStream("/item-translations-example.yml")) {
            if (input != null) Files.copy(input, file);
        } catch (FileAlreadyExistsException ignored) {
            // 另一个导出任务已安装示例。
        }
    }

    private void read(Reader reader, String locale) throws IOException, InvalidConfigurationException {
        var yaml = new YamlConfiguration();
        yaml.options().pathSeparator('\0');
        yaml.load(reader);
        var items = yaml.getConfigurationSection("items");
        if (items == null) return;
        locales.add(locale);
        for (String key : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(key);
            if (item == null) continue;
            var entries = byId.computeIfAbsent(key.toUpperCase(Locale.ROOT), ignored -> new ArrayList<>());
            entries.add(new Entry(locale, item.getString("name"), item.getString("source-name"),
                    item.isList("lore") ? item.getStringList("lore") : null,
                    item.isList("source-lore") ? item.getStringList("source-lore") : null));
        }
    }

    private record Entry(String locale, String name, String sourceName, List<String> lore, List<String> sourceLore) {}

    RecipeItem guideHead(RecipeItem head, ItemMeta meta) {
        Component name = meta.displayName();
        if (name == null) name = meta.itemName();
        return guideHead(head, name, meta.lore());
    }

    RecipeItem guideHead(RecipeItem head, Component name, List<Component> lore) {
        // 原版头颅按纹理 ID 写入配方；单独保存来源名称和说明才能在重新读取时还原。
        if (name != null) head = head.withName(MM.serialize(name));
        if (lore != null) head = head.withLore(lore.stream().map(MM::serialize).toList());
        return apply(head.id(), head, name, lore);
    }

    RecipeItem apply(String id, RecipeItem item) {
        if (!byId.containsKey(id.toUpperCase(Locale.ROOT))) return item;
        var icon = item.icon();
        var meta = icon == null ? null : icon.getItemMeta();
        if (meta == null) return item;
        Component originalName = meta.displayName();
        if (originalName == null) originalName = meta.itemName();
        if (originalName == null) originalName = Component.translatable(icon.getType().translationKey());
        return apply(id, item, originalName, meta.lore());
    }

    RecipeItem apply(String id, RecipeItem item, Component name, List<Component> lore) {
        var entries = byId.get(id.toUpperCase(Locale.ROOT));
        if (entries == null) return item;
        if (lore == null) lore = List.of();
        String plainName = name == null ? null : PLAIN.serialize(name);
        List<String> plainLore = lore.stream().map(PLAIN::serialize).toList();
        var names = new LinkedHashMap<String, String>();
        var translatedLore = new LinkedHashMap<String, List<String>>();
        // 后读入的匹配字段优先；相同注册 ID 的机器、指南图标和不同数据的芯片可共存。
        for (Entry entry : entries) {
            if (entry.name != null && !entry.name.isBlank() && (entry.sourceName == null || entry.sourceName.equals(plainName))) {
                names.put(entry.locale, styled(entry.name, name));
            }
            if (entry.lore != null && (entry.sourceLore == null || entry.sourceLore.equals(plainLore))) {
                var formatted = new ArrayList<String>(entry.lore.size());
                for (int i = 0; i < entry.lore.size(); i++) {
                    formatted.add(styled(entry.lore.get(i), i < lore.size() ? lore.get(i) : null));
                }
                translatedLore.put(entry.locale, formatted);
            }
        }
        if (names.isEmpty() && translatedLore.isEmpty()) return item;
        if (!names.isEmpty() && name != null) {
            String original = MM.serialize(name);
            for (String locale : locales) names.putIfAbsent(locale, original);
        }
        List<LocalizedText> lines = List.of();
        if (!translatedLore.isEmpty()) {
            var original = lore.stream().map(MM::serialize).toList();
            for (String locale : locales) translatedLore.putIfAbsent(locale, original);
            lines = lines(translatedLore);
        }
        return new RecipeItem(item.provider(), item.id(), item.icon(), item.name(), item.lore(), names, lines);
    }

    /** 普通文本沿用来源首段的颜色和字体；写了 MiniMessage 的译文自行控制样式。 */
    private static String styled(String translation, Component source) {
        if (source == null || translation.isEmpty() || translation.contains("<")) return translation;
        Style inherited = source.style();
        Component first = source;
        while (first instanceof TextComponent text && text.content().isEmpty() && !first.children().isEmpty()) {
            first = first.children().getFirst();
            inherited = inherited.merge(first.style());
        }
        return inherited.isEmpty() ? translation : MM.serialize(Component.text(translation, inherited));
    }

    private static List<LocalizedText> lines(Map<String, List<String>> translations) {
        List<LocalizedText> result = new ArrayList<>();
        // 长短不同的翻译逐行对齐。空串省略该行，格式标签保留来源中的真实空行。
        int count = translations.values().stream().mapToInt(List::size).max().orElse(0);
        for (int row = 0; row < count; row++) {
            var values = new LinkedHashMap<String, String>();
            for (var entry : translations.entrySet()) {
                var lines = entry.getValue();
                String line = row >= lines.size() ? "" : lines.get(row);
                values.put(entry.getKey(), row < lines.size() && line.isEmpty() ? "<reset>" : line);
            }
            result.add(LocalizedText.of(values));
        }
        return result;
    }
}
