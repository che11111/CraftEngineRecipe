package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeItem;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 读取全部启用的 YAML 文件后，关联布局与物品语言文档。 */
final class SplitRecipeDocuments {
    private ItemAliasMappings aliases = ItemAliasMappings.empty();
    private final Map<String, Map<String, Object>> layouts = new LinkedHashMap<>();
    private final Map<String, Map<String, Translations>> scopes = new LinkedHashMap<>();

    static CustomRecipeLoader.PreparedDocuments prepare(List<CustomRecipeLoader.ReadDocument> files) throws IOException {
        SplitRecipeDocuments shared = new SplitRecipeDocuments();
        ItemAliasMappings.Builder aliases = ItemAliasMappings.builder();
        RecipeDocumentParser aliasSource = null;
        List<CustomRecipeLoader.ReadDocument> recipes = new ArrayList<>();
        for (var file : files) {
            var source = new RecipeDocumentParser(file.file());
            Map<String, Object> root = file.root();
            if (root.containsKey("item-aliases")) {
                aliasSource = source;
                source.keys(root, "", Set.of("item-aliases"));
                for (var alias : source.map(root.get("item-aliases"), "item-aliases").entrySet()) {
                    try {
                        if (!(alias.getValue() instanceof String target))
                            throw source.error("item-aliases." + alias.getKey(), "expected an item address string");
                        aliases.add(alias.getKey(), target);
                    } catch (IllegalArgumentException error) {
                        throw source.error("item-aliases." + alias.getKey(), error.getMessage());
                    }
                }
            } else if (root.containsKey("recipe-layouts")) {
                source.keys(root, "", Set.of("recipe-layouts"));
                for (var layout : source.map(root.get("recipe-layouts"), "recipe-layouts").entrySet()) {
                    Map<String, Object> definition = source.map(layout.getValue(), layout.getKey());
                    source.keys(definition, layout.getKey(), Set.of("layout", "title", "title-data", "icons", "options"));
                    try {
                        String key = CerAddress.canonicalLayoutReference(layout.getKey());
                        if (shared.layouts.putIfAbsent(key, definition) != null)
                            throw source.error(key, "duplicate shared recipe layout");
                    } catch (IllegalArgumentException error) {
                        throw source.error(layout.getKey(), error.getMessage());
                    }
                }
            } else if (root.containsKey("item-language")) {
                source.keys(root, "", Set.of("item-language", "items", "scope"));
                if (!(root.get("item-language") instanceof String locale) || locale.isBlank())
                    throw source.error("item-language", "expected a language code");
                var items = shared.scopes.computeIfAbsent(String.valueOf(root.getOrDefault("scope", "")), ignored -> new LinkedHashMap<>());
                for (var item : source.map(root.get("items"), "items").entrySet()) {
                    String path = "items." + item.getKey();
                    String id;
                    try { id = CerItemId.format(CerItemId.parse(item.getKey())); }
                    catch (IllegalArgumentException error) { throw source.error(path, error.getMessage()); }
                    var text = source.map(item.getValue(), path);
                    source.keys(text, path, Set.of("name", "lore"));
                    var translations = items.computeIfAbsent(id, ignored -> new Translations());
                    translations.add(locale.replace('-', '_').toLowerCase(Locale.ROOT), text, source, path);
                }
            } else recipes.add(file);
        }
        if (aliasSource != null) {
            try {
                shared.aliases = aliases.build();
            } catch (IllegalArgumentException error) {
                throw aliasSource.error("item-aliases", error.getMessage());
            }
        }
        for (int i = 0; i < recipes.size(); i++) {
            var file = recipes.get(i);
            if (!file.root().containsKey("layout-ref") && !file.root().containsKey("language-scope")) continue;
            var source = new RecipeDocumentParser(file.file());
            Map<String, Object> root = new LinkedHashMap<>(file.root());
            Object commonLayout = root.remove("layout-ref");
            String languageScope = String.valueOf(root.getOrDefault("language-scope", ""));
            root.remove("language-scope");
            Map<String, Object> definitions = new LinkedHashMap<>();
            for (var entry : source.map(root.get("recipes"), "recipes").entrySet()) {
                String path = "recipes." + entry.getKey();
                Map<String, Object> recipe = source.map(entry.getValue(), path);
                Object reference = recipe.getOrDefault("layout-ref", commonLayout);
                String layoutId;
                try {
                    layoutId = CerAddress.canonicalLayoutReference(String.valueOf(reference));
                } catch (IllegalArgumentException error) {
                    throw source.error(path + ".layout-ref", error.getMessage());
                }
                Map<String, Object> layout = shared.layouts.get(layoutId);
                if (layout == null) throw source.error(path + ".layout-ref", "unknown recipe layout: " + reference);
                recipe.remove("layout-ref");
                Map<String, Object> layoutIcons = source.map(layout.getOrDefault("icons", Map.of()), "icons");
                Map<String, Object> icons = new LinkedHashMap<>(layoutIcons);
                for (var binding : source.map(recipe.getOrDefault("icons", Map.of()), path + ".icons").entrySet()) {
                    if (!layoutIcons.containsKey(binding.getKey())) throw source.error(path + ".icons." + binding.getKey(),
                            "symbol has no role in the referenced layout");
                    Map<String, Object> icon = source.map(layoutIcons.get(binding.getKey()), "icons." + binding.getKey());
                    if (binding.getValue() instanceof String display) icon.put("display", display);
                    else icon.putAll(source.map(binding.getValue(), path + ".icons." + binding.getKey()));
                    icons.put(binding.getKey(), icon);
                }
                layout.forEach(recipe::putIfAbsent);
                recipe.put("icons", icons);
                definitions.put(entry.getKey(), recipe);
            }
            root.put("icons", Map.of());
            root.put("recipes", definitions);
            recipes.set(i, new CustomRecipeLoader.ReadDocument(file.file(), root, languageScope));
        }
        return new CustomRecipeLoader.PreparedDocuments(recipes, files, shared);
    }

    Map<String, RecipeItem> itemAliases() { return this.aliases.exactAliases(); }

    ItemAliasMappings itemAliasMappings() { return this.aliases; }

    RecipeItem translate(RecipeItem item, String scope) {
        if (scopes.isEmpty()) return this.aliases.resolve(item);
        String originalAddress = CerItemId.format(item);
        item = this.aliases.resolve(item);
        String id = CerItemId.format(item);
        Translations text = scopes.getOrDefault(scope, Map.of()).get(id);
        if (text == null) text = scopes.getOrDefault(scope, Map.of()).get(originalAddress);
        if (text == null && !scope.isEmpty()) {
            var defaults = scopes.getOrDefault("", Map.of());
            text = defaults.getOrDefault(id, defaults.get(originalAddress));
        }
        if (text == null) return item;
        Map<String,String> names = new LinkedHashMap<>(item.localizedNames());
        names.putAll(text.names);
        return new RecipeItem(item.provider(), item.id(), item.icon(), item.name(), item.lore(), names,
                text.lore.isEmpty() ? item.localizedLore() : text.lines());
    }

    private static final class Translations {
        private final Map<String,String> names = new LinkedHashMap<>();
        private final Map<String,List<String>> lore = new LinkedHashMap<>();

        void add(String locale, Map<String,Object> text, RecipeDocumentParser source, String path) throws IOException {
            if (text.containsKey("name")) {
                if (!(text.get("name") instanceof String name)) throw source.error(path + ".name", "expected text");
                if (names.putIfAbsent(locale, name) != null) throw source.error(path, "duplicate name for " + locale);
            }
            if (text.containsKey("lore")) {
                if (!(text.get("lore") instanceof List<?> lines) || !lines.stream().allMatch(String.class::isInstance))
                    throw source.error(path + ".lore", "expected a list of strings");
                if (lore.putIfAbsent(locale, lines.stream().map(String.class::cast).toList()) != null)
                    throw source.error(path, "duplicate lore for " + locale);
            }
        }

        List<LocalizedText> lines() {
            int count = Math.max(1, lore.values().stream().mapToInt(List::size).max().orElse(0));
            List<LocalizedText> result = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Map<String,String> translations = new LinkedHashMap<>();
                for (var entry : lore.entrySet()) translations.put(entry.getKey(),
                        i < entry.getValue().size() ? entry.getValue().get(i) : "");
                result.add(new LocalizedText(translations));
            }
            return result;
        }
    }
}
