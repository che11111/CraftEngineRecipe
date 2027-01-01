package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.api.LocalizedText;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 拆分已准备好的工作站文档。随上下文变化的物品文字保存在各自的图标上。 */
final class SplitRecipeExporter {
    private final String scope;
    private final Map<String, Map<String,Object>> commonText = new LinkedHashMap<>();
    private final Set<String> differentText = new LinkedHashSet<>();
    private final Map<String,Map<String,Object>> languages = new LinkedHashMap<>();

    SplitRecipeExporter(String scope) { this.scope = scope; }

    Map<String,Map<String,Object>> documents(String filename, Map<String,Object> menu) {
        Map<String,Map<String,Object>> files = new LinkedHashMap<>();
        scan(menu);
        Map<Map<String,Object>,String> layoutIds = new LinkedHashMap<>();
        Map<String,Object> layouts = new LinkedHashMap<>();
        Map<String,Object> recipes = new LinkedHashMap<>();
        for (var entry : mapping(menu.get("Recipes")).entrySet()) {
            Map<String,Object> original = mapping(entry.getValue());
            Map<String,Object> layout = new LinkedHashMap<>();
            Map<String,Object> data = new LinkedHashMap<>();
            for (String key : List.of("Title","Title-Data","Layout","Options")) {
                Object value = original.getOrDefault(key, menu.get(key));
                if (value != null) layout.put(key.toLowerCase(Locale.ROOT), value);
            }
            Map<String,Object> roles = new LinkedHashMap<>(), bindings = new LinkedHashMap<>();
            for (var icon : mapping(original.get("Icons")).entrySet()) {
                Map<String,Object> role = new LinkedHashMap<>(), binding = new LinkedHashMap<>();
                mapping(icon.getValue()).forEach((key,value) -> {
                    if (key.equals("Usage") || key.equals("Button")) role.put(key.toLowerCase(Locale.ROOT), value);
                    else binding.put(key.toLowerCase(Locale.ROOT), strip(value));
                });
                roles.put(icon.getKey(), role);
                bindings.put(icon.getKey(), binding);
            }
            layout.put("icons", roles);
            String id = layoutIds.computeIfAbsent(layout, ignored -> layoutAddress(layoutIds.size() + 1));
            layouts.putIfAbsent(id, layout);
            data.put("layout-ref", id);
            data.put("icons", bindings);
            for (String key : List.of("Permission","Description","Results"))
                if (original.containsKey(key)) data.put(key.toLowerCase(Locale.ROOT), strip(original.get(key)));
            recipes.put(entry.getKey(), data);
        }
        Map<String,Object> root = new LinkedHashMap<>();
        root.put("language-scope", scope);
        root.put("workstation", strip(menu.get("Workstation")));
        root.put("recipes", recipes);
        files.put("data/" + filename, root);
        files.put("layouts/" + filename, Map.of("recipe-layouts", layouts));
        languages.forEach((locale,items) -> {
            // 语言名称是数据，不要求符合文件命名规则。
            String basename = locale.equals("*") ? "default" : java.util.HexFormat.of()
                    .formatHex(locale.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (locale.matches("[a-zA-Z]{2,3}([_-][a-zA-Z0-9]{2,8})*")) basename = locale;
            files.put("lang/" + basename + "/" + filename, Map.of("item-language", locale, "scope", scope, "items", items));
        });
        return files;
    }

    private void scan(Object value) {
        if (value instanceof List<?> list) { list.forEach(this::scan); return; }
        if (!(value instanceof Map<?,?>)) return;
        Map<String,Object> map = mapping(value);
        if (!map.containsKey("Material")) { map.values().forEach(this::scan); return; }
        String key = (String) map.get("Material");
        Map<String,Object> text = new LinkedHashMap<>();
        for (String field : List.of("Name","Lore","Lore-Translations"))
            if (map.containsKey(field)) text.put(field, map.get(field));
        var previous = commonText.putIfAbsent(key, text);
        if (previous != null && !previous.equals(text)) differentText.add(key);
    }

    private Object strip(Object value) {
        if (value instanceof List<?> list) return list.stream().map(this::strip).toList();
        if (!(value instanceof Map<?,?>)) return value;
        Map<String,Object> map = mapping(value);
        Map<String,Object> result = new LinkedHashMap<>();
        if (!map.containsKey("Material")) {
            map.forEach((key,child) -> result.put(key, strip(child)));
            return result;
        }
        result.putAll(map);
        String address = (String) map.get("Material");
        if (!differentText.contains(address) && !commonText.get(address).isEmpty()) {
            collectText(address, result.remove("Name"), result.remove("Lore"), result.remove("Lore-Translations"));
        }
        return result;
    }

    private void collectText(String address, Object name, Object lore, Object translations) {
        Map<String,Object> names = new LinkedHashMap<>();
        if (name instanceof Map<?,?>) mapping(name).forEach((key,value) -> names.put(localeKey(key), value));
        else if (name != null) names.put("*", name);
        Set<String> locales = new LinkedHashSet<>(names.keySet());
        List<LocalizedText> lines = new ArrayList<>();
        if (translations instanceof List<?> list) for (Object value : list) {
            Map<String,String> strings = new LinkedHashMap<>();
            mapping(value).forEach((locale,line) -> strings.put(localeKey(locale), String.valueOf(line)));
            locales.addAll(strings.keySet());
            lines.add(LocalizedText.of(strings));
        }
        if (lore instanceof List<?> && lines.isEmpty()) locales.add("*");
        for (String locale : locales) {
            Map<String,Object> items = languages.computeIfAbsent(locale, ignored -> new LinkedHashMap<>());
            if (items.containsKey(address)) continue;
            Map<String,Object> text = new LinkedHashMap<>();
            if (names.containsKey(locale)) text.put("name", names.get(locale));
            if (!lines.isEmpty()) text.put("lore", lines.stream().map(line -> line.resolve(locale))
                    .filter(line -> line != null && !line.isBlank()).toList());
            else if (locale.equals("*") && lore != null) text.put("lore", lore);
            items.put(address, text);
        }
    }

    private static String localeKey(String locale) {
        String[] parts = locale.replace('-', '_').split("_", 2);
        String language = parts[0].toLowerCase(Locale.ROOT);
        return parts.length == 1 ? language : language + "_" + parts[1].toUpperCase(Locale.ROOT);
    }

    private String layoutAddress(int index) {
        int slash = this.scope.indexOf('/');
        if (slash <= 0 || slash == this.scope.length() - 1) {
            throw new IllegalArgumentException("invalid split recipe layout scope: " + this.scope);
        }
        return CerAddress.layout(this.scope.substring(0, slash),
                this.scope.substring(slash + 1) + "/" + index).toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Object> mapping(Object value) { return (Map<String,Object>) value; }
}
