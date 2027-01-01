package dev.che1s.craftenginerecipe.integration.pylon;

import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.TranslationArgumentLike;
import net.kyori.adventure.text.VirtualComponent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.configuration.file.YamlConfiguration;

import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

/** Chinese display fallbacks for CER. Rebar's own language files stay server-owned. */
final class PylonLocalization {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final Map<String, String> dictionary = new HashMap<>();
    private final Set<String> chineseKeys = new HashSet<>();
    private final Set<Locale> locales = new LinkedHashSet<>(List.of(Locale.US, Locale.SIMPLIFIED_CHINESE));
    private final Map<Component, Map<String, String>> cache = new HashMap<>();

    private Method fromStack;
    private Method getPlaceholders;

    static PylonLocalization load(SourceContext context) {
        var translations = new PylonLocalization();
        try (var zip = new ZipFile(context.extensionJar().toFile());
             var input = zip.getInputStream(zip.getEntry("pylon-translations/zh_CN.yml"));
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            translations.loadDictionary(reader);
            Class<?> rebarItem = context.sourcePlugin().getClass().getClassLoader()
                    .loadClass("io.github.pylonmc.rebar.item.RebarItem");
            translations.fromStack = rebarItem.getMethod("fromStack", ItemStack.class);
            translations.getPlaceholders = rebarItem.getMethod("getPlaceholders");
            Path lang = context.sourcePlugin().getDataFolder().toPath().resolveSibling("Rebar").resolve("lang");
            for (String namespace : List.of("pylon", "rebar")) {
                var directory = lang.resolve(namespace);
                if (!Files.isDirectory(directory)) continue;
                try (var files = Files.newDirectoryStream(directory, "*.yml")) {
                    for (Path file : files) {
                        String stem = file.getFileName().toString().replaceFirst("[.]yml$", "");
                        Locale locale = Locale.forLanguageTag(stem.replace('_', '-'));
                        if (locale.getLanguage().isEmpty()) continue;
                        translations.locales.add(locale);
                        if (stem.equalsIgnoreCase("zh_CN") || stem.equalsIgnoreCase("zh")) {
                            var existing = YamlConfiguration.loadConfiguration(file.toFile());
                            for (String key : existing.getKeys(true)) {
                                if (existing.isString(key)) translations.chineseKeys.add(namespace + "." + key);
                            }
                        }
                    }
                }
            }
        } catch (IOException | ReflectiveOperationException error) {
            context.logger().warning("Could not load Pylon display translations: " + error.getMessage());
        }
        return translations;
    }

    void loadDictionary(Reader reader) {
        var yaml = YamlConfiguration.loadConfiguration(reader);
        for (String key : yaml.getKeys(true)) {
            if (yaml.isString(key)) dictionary.put(key, yaml.getString(key));
        }
    }

    RecipeItem apply(RecipeItem item) {
        var icon = item.icon();
        if (icon == null || dictionary.isEmpty()) return item;
        var meta = icon.getItemMeta();
        Component name = meta.hasDisplayName() ? meta.displayName() : meta.itemName();
        Map<String, String> names = name == null ? Map.of() : translations(name);
        var lore = meta.lore();
        List<LocalizedText> localizedLore = new ArrayList<>();
        if (lore != null && lore.stream().anyMatch(this::knownKey)) {
            var placeholders = itemArguments(icon);
            for (Component line : lore) {
                var enriched = withArguments(line, placeholders);
                var translated = translations(enriched);
                localizedLore.add(LocalizedText.of(translated.isEmpty() ? sourceTranslations(enriched) : translated));
            }
        }
        if (names.isEmpty() && localizedLore.isEmpty()) return item;
        return new RecipeItem(item.provider(), item.id(), icon, item.name(), item.lore(), names, localizedLore);
    }

    private List<TranslationArgumentLike> itemArguments(ItemStack stack) {
        if (fromStack == null || getPlaceholders == null) return List.of();
        try {
            Object item = fromStack.invoke(null, stack);
            if (item == null) return List.of();
            return ((List<?>) getPlaceholders.invoke(item)).stream()
                    .filter(TranslationArgumentLike.class::isInstance).map(TranslationArgumentLike.class::cast).toList();
        } catch (ReflectiveOperationException error) {
            // Context-dependent placeholders may require a placed machine. Keep any arguments carried by the stack.
            return List.of();
        }
    }

    private static Component withArguments(Component component, List<TranslationArgumentLike> placeholders) {
        if (placeholders.isEmpty() || !(component instanceof TranslatableComponent key)) return component;
        var arguments = new ArrayList<TranslationArgumentLike>(placeholders);
        arguments.addAll(key.arguments());
        return key.arguments(arguments);
    }

    private boolean knownKey(Component component) {
        return component instanceof TranslatableComponent key && dictionary.containsKey(key.key())
                || component.children().stream().anyMatch(this::knownKey);
    }

    private Map<String, String> translations(Component original) {
        return cache.computeIfAbsent(original, component -> {
            if (!knownKey(component)) return Map.of();
            var values = sourceTranslations(original);
            values.put("zh_CN", MM.serialize(chinese(component)));
            return values;
        });
    }

    private Map<String, String> sourceTranslations(Component component) {
        var values = new LinkedHashMap<String, String>();
        for (Locale locale : locales) {
            values.put(locale.toString(), MM.serialize(GlobalTranslator.render(component, locale)));
        }
        return values;
    }

    Component chinese(Component component) {
        if (!(component instanceof TranslatableComponent key))
            return component.children(component.children().stream().map(this::chinese).toList());
        String template = dictionary.get(key.key());
        boolean useFallback = template != null && !chineseKeys.contains(key.key());
        Component result;
        if (useFallback) {
            Map<String, Component> parameters = new LinkedHashMap<>();
            for (var argument : key.arguments()) {
                Component value = argument.asComponent();
                // Rebar serializes a named argument as "rebar:<name>" with its value as the first child.
                String marker = value instanceof VirtualComponent virtual ? virtual.renderer().fallbackString()
                        : value instanceof TextComponent text ? text.content() : "";
                if (marker != null && marker.startsWith("rebar:") && !value.children().isEmpty()) {
                    parameters.putIfAbsent(marker.substring(6), value.children().getFirst());
                }
            }
            // 0.47 changed both the ingredients and the placeholders for these machines.
            // Pick the tooltip that matches the live item's arguments, including older releases.
            String required = switch (key.key()) {
                case "pylon.item.fermenter.lore" -> "ethanol-per-sugar";
                case "pylon.item.biorefinery.lore" -> "diesel-per-second";
                case "pylon.item.hydraulic_fracturing_drill.lore" -> "oil-fracture-usage-range";
                default -> null;
            };
            if (required != null && !parameters.containsKey(required)) {
                template = dictionary.getOrDefault(key.key().replace(".lore", ".legacy-lore"), template);
            }
            result = MM.deserialize(template);
            for (var entry : parameters.entrySet()) {
                String token = "%" + entry.getKey() + "%";
                if (!template.contains(token)) continue;
                Component translated = chinese(entry.getValue());
                result = result.replaceText(builder -> builder.matchLiteral(token).replacement(translated));
            }
        } else {
            result = GlobalTranslator.render(key.children(List.of()), Locale.SIMPLIFIED_CHINESE);
        }
        for (Component child : key.children()) result = result.append(chinese(child));
        return result.applyFallbackStyle(key.style());
    }
}
