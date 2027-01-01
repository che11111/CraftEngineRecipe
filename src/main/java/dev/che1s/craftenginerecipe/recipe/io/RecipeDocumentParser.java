package dev.che1s.craftenginerecipe.recipe.io;

import dev.che1s.craftenginerecipe.platform.Platform;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.CerAddress;
import dev.che1s.craftenginerecipe.recipe.io.CustomRecipeLoader.LoadedRecipe;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.QueryPolicy;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 解析单个配方 YAML 文档。 */
final class RecipeDocumentParser {
    private final Path file;
    private final SplitRecipeDocuments shared;
    private final String languageScope;
    private final String directoryOwner;

    RecipeDocumentParser(Path file) { this(file, new SplitRecipeDocuments(), "", null); }

    RecipeDocumentParser(Path file, SplitRecipeDocuments shared, String languageScope, String directoryOwner) {
        this.file = file;
        this.shared = shared;
        this.languageScope = languageScope;
        this.directoryOwner = directoryOwner;
    }

    private RecipeItem translate(RecipeItem item) { return shared.translate(item, languageScope); }

    Map<String, Object> read() throws IOException {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        // 自动生成的原版合成文件可能正常超过 SnakeYAML 默认的 3 MiB 限制。
        options.setCodePointLimit(64 * 1024 * 1024);
        try (var reader = Files.newBufferedReader(this.file, StandardCharsets.UTF_8)) {
            Object root = new Yaml(new SafeConstructor(options)).load(reader);
            return root == null ? Map.of() : this.map(root, "root");
        } catch (RuntimeException error) {
            throw this.error("root", "invalid YAML: " + error.getMessage(), error);
        }
    }

    boolean isMenuDocument(Map<String, Object> root) {
        Map<String, Object> values = lowerKeys(root);
        if (values.containsKey("icons") || values.containsKey("layout")
                && (values.containsKey("title") || values.containsKey("recipes"))) return true;
        if (!(values.get("recipes") instanceof Map<?, ?> menus)) return false;
        if (values.containsKey("workstation")) return true;
        return menus.values().stream().anyMatch(value -> value instanceof Map<?, ?> menu
                && menu.keySet().stream().anyMatch(key -> "icons".equalsIgnoreCase(String.valueOf(key))));
    }

    /** 读取生成的配方文件所使用的 TrMenu 风格 Title/Layout/Icons 文档。 */
    List<LoadedRecipe> menuRecipes(Map<String, Object> root) throws IOException {
        Map<String, Object> document = lowerKeys(root);
        this.keys(document, "", Set.of("enabled", "title", "title-data", "layout", "icons", "recipes",
                "options", "workstation"));
        if (!this.bool(document, "enabled", true, "enabled")) return List.of();
        Object configured = document.get("recipes");
        if (configured == null) {
            throw this.error("recipes", "expected at least one recipe menu");
        }
        Map<String, Object> menus = this.preserveKeyMap(configured, "recipes");
        if (menus.isEmpty()) throw this.error("recipes", "expected at least one recipe menu");
        Map<String, Object> commonIcons = this.iconMap(document.get("icons"), "icons");
        List<LoadedRecipe> recipes = new ArrayList<>();
        for (var entry : menus.entrySet()) {
            String path = "recipes." + entry.getKey();
            Map<String, Object> definition = this.lowerKeys(this.map(entry.getValue(), path));
            this.keys(definition, path, Set.of("enabled", "title", "layout", "icons", "recipes",
                    "title-data", "options", "workstation", "permission", "description", "results"));
            if (!this.bool(definition, "enabled", true, path + ".enabled")) continue;
            Map<String, Object> merged = new LinkedHashMap<>(document);
            if (definition.containsKey("title") || definition.containsKey("title-data")) {
                merged.remove("title");
                merged.remove("title-data");
            }
            // 顶层 Workstation 配置段由当前文件中的所有页面共享。
            definition.forEach((key, value) -> {
                if (!key.equals("icons")) merged.put(key, value);
            });
            Map<String, Object> icons = new LinkedHashMap<>(commonIcons);
            icons.putAll(this.iconMap(definition.get("icons"), path + ".icons"));
            recipes.add(this.menuRecipe(this.recipeAddress(entry.getKey(), path), merged, icons, path));
        }
        return recipes;
    }

    private LoadedRecipe menuRecipe(CerAddress address, Map<String, Object> definition,
                                     Map<String, Object> icons, String path) throws IOException {
        String id = address.id();
        List<String> rows = this.layoutRows(definition.get("layout"), icons, path + ".layout");
        Map<String, Integer> positions = new HashMap<>();
        for (int slot = 0; slot < rows.size() * 9; slot++) {
            char symbol = rows.get(slot / 9).charAt(slot % 9);
            if (symbol != ' ' && (symbol != '#' || icons.containsKey("#"))
                    && positions.putIfAbsent(String.valueOf(symbol), slot) != null) {
                throw this.error(path + ".layout", "content symbol '" + symbol + "' may appear only once");
            }
        }

        LocalizedText titleTranslations = definition.get("title") instanceof Map<?, ?>
                ? this.localizedText(definition.get("title"), path + ".title") : null;
        String title = titleTranslations == null ? this.title(definition.get("title"), path + ".title")
                : titleTranslations.resolve("en_US");
        if (definition.get("title-data") instanceof String encoded) {
            try {
                title = RecipeLayout.JSON_TITLE_PREFIX + new String(
                        java.util.Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException error) {
                throw this.error(path + ".title-data", "invalid base64 title component", error);
            }
        }
        int stationSlot = -1;
        int informationSlot = -1;
        int previousSlot = -1;
        int backSlot = -1;
        int nextSlot = -1;
        boolean nativeUi = this.nativeUi(definition.get("options"), path + ".options");
        String page = this.page(definition.get("options"), path + ".options");
        if (page != null) nativeUi = true;

        ParsedStation parsedStation = this.workstation(definition.get("workstation"),
                path + ".workstation", address.source());
        RecipeWorkstation workstation = parsedStation.station();
        List<RecipeIngredient> ingredients = new ArrayList<>();
        List<RecipeResult> results = new ArrayList<>();
        Set<String> descriptions = new LinkedHashSet<>(this.strings(definition.get("description"),
                path + ".description"));
        for (var iconEntry : icons.entrySet()) {
            String symbol = iconEntry.getKey();
            Map<String, Object> icon = this.lowerKeys(this.map(iconEntry.getValue(), path + ".icons." + symbol));
            String iconPath = path + ".icons." + symbol;
            if (icon.containsKey("information")) {
                descriptions.addAll(this.textLines(icon.get("information"), iconPath + ".information"));
            }
            int slot = positions.getOrDefault(symbol, this.iconSlot(icon, iconPath));
            IconRole role = this.iconRole(icon, iconPath);
            switch (role.kind()) {
                case INGREDIENT -> ingredients.add(this.roleIngredient(icon, slot, false, iconPath));
                case RESULT -> results.add(this.roleResult(icon, slot, iconPath));
                case DECORATION -> {
                    ingredients.add(this.roleIngredient(icon, slot, true, iconPath));
                    descriptions.addAll(this.textLines(this.roleInformation(icon),
                            iconPath + ".information"));
                }
                case BUTTON -> {
                    Object configuredButton = icon.containsKey("button") ? icon.get("button") : icon.get("按钮");
                    String button = this.string(configuredButton, iconPath + ".button", true)
                            .trim().toLowerCase(Locale.ROOT);
                    switch (button) {
                        case "合成器", "工作站", "workstation" -> {
                            stationSlot = slot;
                            workstation = workstation.withQuery(this.query(icon, workstation.query(), iconPath));
                        }
                        case "说明", "information", "info" -> {
                            informationSlot = slot;
                            descriptions.addAll(this.textLines(this.roleInformation(icon),
                                    iconPath + ".information"));
                        }
                        case "上一页", "上一配方", "previous", "prev" -> previousSlot = slot;
                        case "返回", "back" -> backSlot = slot;
                        case "下一页", "下一配方", "next" -> nextSlot = slot;
                        default -> throw this.error(iconPath + ".button",
                                "expected workstation, information, previous, back or next");
                    }
                }
            }
        }
        if (definition.containsKey("results")) {
            List<?> declared = this.list(definition.get("results"), path + ".results");
            results.clear();
            for (int index = 0; index < declared.size(); index++) {
                results.add(this.declaredResult(declared.get(index), path + ".results[" + index + "]"));
            }
        }
        if (results.isEmpty()) throw this.error(path + ".icons", "at least one result is required");

        var options = definition.get("options") == null ? Map.<String, Object>of()
                : this.lowerKeys(this.map(definition.get("options"), path + ".options"));
        List<String> pattern = definition.containsKey("layout") ? rows : List.of();
        if (options.containsKey("content-slots")) {
            pattern = this.strings(options.get("content-slots"), path + ".options.content-slots");
        }
        RecipeLayout layout;
        try {
            layout = new RecipeLayout(rows.size(), title, stationSlot, informationSlot,
                    previousSlot, backSlot, nextSlot, pattern, nativeUi, page, titleTranslations);
        } catch (IllegalArgumentException error) {
            throw this.error(path + ".layout", error.getMessage(), error);
        }
        this.validateSlots(layout, ingredients, ingredients.size(), results, path);
        try {
            DisplayRecipe recipe = new DisplayRecipe(id, workstation, layout, ingredients, results,
                    List.copyOf(descriptions), this.string(definition.get("permission"), path + ".permission", false), null);
            String requested = this.string(options.get("default-layout"), path + ".options.default-layout", false);
            if (requested != null) {
                if (nativeUi || options.containsKey("content-slots")) throw this.error(path + ".options.default-layout",
                        "cannot combine a default chest layout with native UI, another page or content-slots");
                boolean automatic = "auto".equalsIgnoreCase(requested);
                DefaultRecipePage preset = automatic ? DefaultRecipePage.select(recipe) : DefaultRecipePage.byId(requested);
                if (preset == null) throw this.error(path + ".options.default-layout", "unknown default layout " + requested);
                boolean showInformation = definition.containsKey("layout") ? informationSlot >= 0 : !descriptions.isEmpty();
                // 保留来源声明的物品槽位，供工作站主题与后续编辑使用。
                if (presetConvertible(recipe)) {
                    var projected = preset.apply(recipe);
                    layout = preset.layout(title, titleTranslations, showInformation);
                    if (automatic) layout = layout.asAutomatic();
                    recipe = new DisplayRecipe(id, projected.workstation(), layout, projected.ingredients(), projected.results(),
                            recipe.description(), recipe.permission(), null);
                } else if (automatic) {
                    recipe = withLayout(recipe, layout.asAutomatic());
                } else {
                    recipe = withLayout(recipe, preset.layout(title, titleTranslations, showInformation));
                }
            } else if (!nativeUi && !options.containsKey("content-slots")
                    && simpleTitle(title, titleTranslations) && !definition.containsKey("layout") && positions.isEmpty()
                    && ingredients.stream().allMatch(i -> i.slot() < 0) && results.stream().allMatch(r -> r.slot() < 0)) {
                recipe = withLayout(recipe, layout.asAutomatic());
            }
            return new LoadedRecipe(address.source(), parsedStation.owner(), recipe);
        } catch (IllegalArgumentException | NullPointerException error) {
            throw this.error(path, error.getMessage(), error);
        }
    }

    private static DisplayRecipe withLayout(DisplayRecipe recipe, RecipeLayout layout) {
        return new DisplayRecipe(recipe.id(), recipe.workstation(), layout, recipe.ingredients(), recipe.results(),
                recipe.description(), recipe.permission(), recipe.visibility());
    }

    private static boolean simpleTitle(String title, LocalizedText translations) {
        return (title == null || !title.startsWith(RecipeLayout.JSON_TITLE_PREFIX)
                && !title.contains("<image:") && !title.contains("<shift:"))
                && (translations == null || translations.translations().values().stream().allMatch(t -> simpleTitle(t, null)));
    }

    private static boolean apiNote(RecipeIngredient item) {
        return item.role() == RecipeIngredient.Role.INFO && item.choices().size() == 1
                && item.choices().getFirst().provider().equals("cer_api") && item.choices().getFirst().id().equals("note");
    }

    private static boolean presetConvertible(DisplayRecipe recipe) {
        return recipe.ingredients().stream().allMatch(i -> i.slot() < 0 || apiNote(i))
                && recipe.results().stream().allMatch(r -> r.slot() < 0);
    }

    private IconRole iconRole(Map<String, Object> icon, String path) throws IOException {
        Object configured = icon.containsKey("usage") ? icon.get("usage")
                : icon.containsKey("用途") ? icon.get("用途") : icon.get("use");
        String role = this.string(configured, path + ".usage", true).trim().toLowerCase(Locale.ROOT);
        return switch (role) {
            case "原料", "材料", "ingredient" -> new IconRole(RoleKind.INGREDIENT);
            case "产物", "结果", "result" -> new IconRole(RoleKind.RESULT);
            case "装饰", "decoration", "decoration-only" -> new IconRole(RoleKind.DECORATION);
            case "按钮", "button" -> new IconRole(RoleKind.BUTTON);
            default -> throw this.error(path + ".usage",
                    "expected ingredient, result, decoration or button");
        };
    }

    private RecipeIngredient roleIngredient(Map<String, Object> icon, int slot, boolean decoration, String path) throws IOException {
        Object configuredRole = icon.getOrDefault("role", icon.get("角色"));
        RecipeIngredient.Role role = decoration ? RecipeIngredient.Role.INFO : configuredRole == null
                ? RecipeIngredient.Role.INGREDIENT : this.recipeRole(configuredRole, path + ".role");
        List<RecipeItem> choices = new ArrayList<>();
        Object configuredChoices = icon.getOrDefault("choices", icon.get("候选"));
        if (configuredChoices != null) {
            List<?> values = this.list(configuredChoices, path + ".choices");
            for (int i = 0; i < values.size(); i++) {
                choices.add(this.choiceItem(values.get(i), path + ".choices[" + i + "]"));
            }
        }
        if (choices.isEmpty()) choices.add(this.displayItem(icon, path));
        return new RecipeIngredient(choices, this.roleAmount(icon, path), slot, role,
                this.query(icon, role == RecipeIngredient.Role.INFO ? QueryPolicy.NONE : QueryPolicy.BOTH, path));
    }

    private RecipeIngredient.Role recipeRole(Object configured, String path) throws IOException {
        String role = this.string(configured, path, true).trim().toUpperCase(Locale.ROOT);
        role = switch (role) {
            case "工具" -> "TOOL";
            case "容器" -> "CONTAINER";
            case "燃料" -> "FUEL";
            case "信息", "装饰" -> "INFO";
            case "原料" -> "INGREDIENT";
            default -> role;
        };
        try {
            return RecipeIngredient.Role.valueOf(role);
        } catch (IllegalArgumentException error) {
            throw this.error(path, "expected INGREDIENT, TOOL, CONTAINER, FUEL or INFO", error);
        }
    }

    private int roleAmount(Map<String, Object> icon, String path) throws IOException {
        Object configured = icon.getOrDefault("amount", icon.get("数量"));
        int amount = configured == null ? this.displayAmount(icon, path) : this.integer(configured, path + ".amount");
        if (amount < 1) throw this.error(path + ".amount", "must be positive");
        return amount;
    }

    private Object roleInformation(Map<String, Object> icon) {
        if (icon.containsKey("information")) return icon.get("information");
        if (icon.containsKey("description")) return icon.get("description");
        return icon.get("说明");
    }

    private RecipeResult roleResult(Map<String, Object> icon, int slot, String path) throws IOException {
        Object note = icon.getOrDefault("note", icon.get("备注"));
        return new RecipeResult(this.displayItem(icon, path), this.roleAmount(icon, path), slot,
                this.string(note, path + ".note", false), null, this.query(icon, QueryPolicy.BOTH, path));
    }

    private enum RoleKind { INGREDIENT, RESULT, DECORATION, BUTTON }
    private record IconRole(RoleKind kind) {}

    private List<String> layoutRows(Object configured, Map<String, Object> icons, String path) throws IOException {
        List<String> rows = new ArrayList<>();
        if (configured != null) {
            List<?> layout = this.list(configured, path);
            if (!layout.isEmpty() && layout.getFirst() instanceof List<?>) {
                layout = this.list(layout.getFirst(), path + "[0]");
            }
            for (int i = 0; i < layout.size(); i++) {
                if (!(layout.get(i) instanceof String row) || row.length() != 9) {
                    throw this.error(path + "[" + i + "]", "each row must contain exactly 9 characters");
                }
                rows.add(row);
            }
            if (rows.isEmpty()) throw this.error(path, "expected at least one row");
        } else {
            for (int i = 0; i < 6; i++) rows.add("         ");
        }
        if (rows.size() > 6) throw this.error(path, "at most 6 rows are supported");

        // TrMenu 通过布局放置图标。省略布局时，图标上的 slot 可作为简写；
        // 仍保留为 '#' 的占位符只用于装饰。
        for (var entry : icons.entrySet()) {
            String symbol = entry.getKey();
            if (symbol.length() != 1 || symbol.isBlank()) continue;
            Map<String, Object> icon = this.lowerKeys(this.map(entry.getValue(), path + ".icons." + symbol));
            int slot = this.iconSlot(icon, path + ".icons." + symbol);
            if (slot < 0 || this.containsSymbol(rows, symbol.charAt(0))) continue;
            int row = slot / 9;
            while (rows.size() <= row) rows.add("         ");
            char[] chars = rows.get(row).toCharArray();
            chars[slot % 9] = symbol.charAt(0);
            rows.set(row, new String(chars));
        }
        return List.copyOf(rows);
    }

    private boolean containsSymbol(List<String> rows, char symbol) {
        return rows.stream().anyMatch(row -> row.indexOf(symbol) >= 0);
    }

    private Map<String, Object> iconMap(Object configured, String path) throws IOException {
        if (configured == null) return Map.of();
        Map<String, Object> input = this.map(configured, path);
        Map<String, Object> icons = new LinkedHashMap<>();
        for (var entry : input.entrySet()) {
            if (entry.getKey().length() != 1 && !entry.getKey().matches("item-[0-9]+")) {
                throw this.error(path + "." + entry.getKey(), "icon keys must be one character or item-<number>");
            }
            icons.put(entry.getKey(), entry.getValue());
        }
        return icons;
    }

    private boolean nativeUi(Object configured, String path) throws IOException {
        if (configured == null) return false;
        Map<String, Object> options = this.lowerKeys(this.map(configured, path));
        this.keys(options, path, Set.of("native-ui", "nativeui", "hide-controls", "page", "type", "ui",
                "content-slots", "default-layout"));
        return Boolean.TRUE.equals(options.get("native-ui")) || Boolean.TRUE.equals(options.get("nativeui"))
                || Boolean.TRUE.equals(options.get("hide-controls"));
    }

    private String page(Object configured, String path) throws IOException {
        if (configured == null) return null;
        Map<String, Object> options = this.lowerKeys(this.map(configured, path));
        Object raw = options.containsKey("page") ? options.get("page")
                : options.containsKey("type") ? options.get("type") : options.get("ui");
        if (raw == null) return null;
        String value = this.string(raw, path + ".page", true).toLowerCase(Locale.ROOT);
        value = switch (value) {
            case "workbench", "workbench_table" -> "crafting";
            case "furnace" -> "smelting";
            case "blast_furnace" -> "blasting";
            case "smoker" -> "smoking";
            case "campfire" -> "campfire";
            case "stonecutter" -> "stonecutting";
            case "smithing_table" -> "smithing";
            case "brewing_stand" -> "brewing";
            default -> value;
        };
        if (value.equals("chest")) return null;
        if (!Set.of("crafting", "smelting", "blasting", "smoking", "campfire",
                "stonecutting", "smithing", "brewing", "anvil", "tree").contains(value)) {
            throw this.error(path + ".page", "expected chest, crafting, smelting, blasting, smoking, campfire, stonecutting, smithing, brewing, anvil or tree");
        }
        return value;
    }

    private record ParsedStation(String owner, RecipeWorkstation station) {}

    private CerAddress recipeAddress(String key, String path) throws IOException {
        try {
            if (key.startsWith("cer-recipe:")) {
                CerAddress address = CerAddress.parse(key, CerAddress.Kind.RECIPE);
                if (directoryOwner != null && !directoryOwner.equals(address.source()))
                    throw this.error(path, "recipe source " + address.source() + " differs from directory owner " + directoryOwner);
                return address;
            }
            return CerAddress.recipe(directoryOwner == null ? "recipes" : directoryOwner, key);
        } catch (IllegalArgumentException error) {
            throw this.error(path, error.getMessage(), error);
        }
    }

    private CerAddress stationAddress(Object configured, String path, String recipeOwner) throws IOException {
        String id = this.string(configured, path, true);
        try {
            if (id.startsWith("cer-station:")) return CerAddress.parse(id, CerAddress.Kind.STATION);
            return CerAddress.station(CerAddress.stationOwner(recipeOwner, id), id);
        } catch (IllegalArgumentException error) {
            throw this.error(path, error.getMessage(), error);
        }
    }

    private ParsedStation workstation(Object configured, String path,
                                      String recipeOwner) throws IOException {
        Map<String, Object> station = configured == null ? Map.of()
                : this.lowerKeys(this.map(configured, path));
        Object stationIcon = station.getOrDefault("icon", station.get("display"));
        if (stationIcon == null) stationIcon = "minecraft:crafting_table";
        CerAddress address = stationAddress(station.get("id"), path + ".id", recipeOwner);
        RecipeItem icon = this.parseItem(stationIcon, path + ".icon");
        Object configuredDisplayIcon = station.get("display-icon");
        RecipeItem displayIcon = configuredDisplayIcon == null ? null
                : this.parseItem(configuredDisplayIcon, path + ".display-icon");
        return new ParsedStation(address.source(), new RecipeWorkstation(address.id(), icon,
                this.string(station.get("name"), path + ".name", false),
                this.localizedText(station.get("name-translations"), path + ".name-translations"),
                displayIcon, this.query(station, QueryPolicy.BOTH, path)));
    }

    private RecipeResult declaredResult(Object configured, String path) throws IOException {
        Map<String, Object> result = this.lowerKeys(this.map(configured, path));
        this.keys(result, path, Set.of("display", "amount", "slot", "note", "query-recipe", "query-usage"));
        Object display = result.get("display");
        if (display == null) throw this.error(path + ".display", "a result display is required");
        int slot = result.containsKey("slot") ? this.integer(result.get("slot"), path + ".slot") : -1;
        int amount = this.intValue(result, "amount", 1, path);
        if (amount < 1) throw this.error(path + ".amount", "must be positive");
        return new RecipeResult(this.parseItem(display, path + ".display"), amount, slot,
                this.string(result.get("note"), path + ".note", false), null, this.query(result, QueryPolicy.BOTH, path));
    }

    private QueryPolicy query(Map<String, Object> fields, QueryPolicy defaults, String path) throws IOException {
        return new QueryPolicy(this.bool(fields, "query-recipe", defaults.recipe(), path + ".query-recipe"),
                this.bool(fields, "query-usage", defaults.usage(), path + ".query-usage"));
    }

    private RecipeItem choiceItem(Object value, String path) throws IOException {
        if (value instanceof String) return this.parseItem(value, path);
        Map<String, Object> choice = this.lowerKeys(this.map(value, path));
        return this.parseItem(choice.getOrDefault("display", choice), path);
    }

    private RecipeItem displayItem(Map<String, Object> icon, String path) throws IOException {
        Object display = icon.get("display");
        return this.parseItem(display == null ? icon : display, path + ".display");
    }

    private RecipeItem parseItem(Object configured, String path) throws IOException {
        if (configured instanceof String value) {
            return this.translate(this.identity(this.materialId(value, path), path));
        }
        Map<String, Object> item = this.lowerKeys(this.map(configured, path));
        this.keys(item, path, Set.of("material", "id", "provider", "name", "lore", "amount", "data",
                "item-model", "hide-tooltip", "lore-translations"));
        String raw = this.string(item.getOrDefault("id", item.get("material")), path + ".material", true);
        Object suppliedProvider = item.get("provider");
        boolean external = suppliedProvider instanceof String providerId
                && !providerId.equals("minecraft") && !providerId.equals("craftengine");
        String id = external ? raw : this.materialId(raw, path);
        RecipeItem identity = this.identity(id, item, path);
        id = identity.id();
        String provider = identity.provider();
        ItemStack icon = null;
        if (item.get("data") instanceof byte[] bytes) {
            try {
                icon = ItemStack.deserializeBytes(bytes);
            } catch (RuntimeException error) {
                throw this.error(path + ".data", "invalid serialized item", error);
            }
        } else if (item.get("data") instanceof String base64 && !base64.isBlank()) {
            try {
                icon = ItemStack.deserializeBytes(java.util.Base64.getDecoder().decode(base64));
            } catch (IllegalArgumentException error) {
                throw this.error(path + ".data", "invalid base64 item data", error);
            }
        }
        Object configuredModel = item.get("item-model");
        boolean airItem = id.equals("minecraft:air");
        boolean customModel = configuredModel instanceof String model && !model.isBlank()
                && !model.equalsIgnoreCase("minecraft:air");
        boolean airModel = configuredModel instanceof String model && model.equalsIgnoreCase("minecraft:air");
        if (airItem || airModel) {
            ItemStack carrier = icon == null ? new ItemStack(Material.PAPER) : icon;
            NamespacedKey model = airItem && customModel
                    ? NamespacedKey.fromString((String) configuredModel)
                    : NamespacedKey.minecraft("air");
            if (model == null) throw this.error(path + ".item-model", "invalid item model key");
            carrier = Platform.current().items().apply(carrier, model.toString());
            ItemMeta meta = carrier.getItemMeta();
            if (meta != null && Boolean.TRUE.equals(item.get("hide-tooltip"))) {
                meta.setHideTooltip(true);
                carrier.setItemMeta(meta);
            }
            icon = carrier;
        }
        LocalizedName name = this.localizedName(item.get("name"), path + ".name");
        List<String> lore = !item.containsKey("lore") || item.get("lore") == null
                ? null : this.strings(item.get("lore"), path + ".lore");
        List<LocalizedText> localizedLore = new ArrayList<>();
        List<?> translations = this.list(item.get("lore-translations"), path + ".lore-translations");
        for (int index = 0; index < translations.size(); index++) {
            LocalizedText line = this.localizedText(translations.get(index),
                    path + ".lore-translations[" + index + "]");
            if (line == null) throw this.error(path + ".lore-translations[" + index + "]", "expected a translation map");
            localizedLore.add(line);
        }
        try {
            return this.translate(new RecipeItem(provider, id, icon, name.value(), lore, name.localized(), localizedLore));
        } catch (IllegalArgumentException error) {
            throw this.error(path, error.getMessage(), error);
        }
    }

    private RecipeItem identity(String raw, String path) throws IOException {
        try { return CerItemId.isAddress(raw) ? CerItemId.parse(raw) : RecipeItem.of(raw); }
        catch (IllegalArgumentException e) { throw this.error(path, e.getMessage(), e); }
    }

    private RecipeItem identity(String raw, Map<String,Object> item, String path) throws IOException {
        if (!item.containsKey("provider")) return this.identity(raw, path);
        try { return RecipeItem.of(this.string(item.get("provider"), path + ".provider", true), raw); }
        catch (IllegalArgumentException error) { throw this.error(path, error.getMessage(), error); }
    }

    private String materialId(String raw, String path) throws IOException {
        if (raw.contains(":")) return raw;
        Material material = Material.matchMaterial(raw);
        if (material == null) {
            String normalized = raw.trim().replace(' ', '_').replace('-', '_');
            material = Material.matchMaterial(normalized);
        }
        if (material == null) {
            material = Material.matchMaterial(raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_'));
        }
        if (material == null) throw this.error(path, "unknown material or item id: " + raw);
        return material.getKey().toString();
    }

    private Object markerValue(Object configured) {
        if (configured instanceof Map<?, ?> map) {
            for (var entry : map.entrySet()) {
                if (String.valueOf(entry.getKey()).equalsIgnoreCase("lore")
                        || String.valueOf(entry.getKey()).equalsIgnoreCase("text")
                        || String.valueOf(entry.getKey()).equalsIgnoreCase("lines")) return entry.getValue();
            }
        }
        return configured;
    }

    private List<String> textLines(Object configured, String path) throws IOException {
        Object value = this.markerValue(configured);
        if (value == null || Boolean.TRUE.equals(value)) return List.of();
        if (value instanceof String text) return text.isBlank() ? List.of() : List.of(text);
        return this.strings(value, path);
    }

    private int iconSlot(Map<String, Object> icon, String path) throws IOException {
        Object configured = icon.containsKey("slot") ? icon.get("slot") : icon.get("slots");
        if (configured == null) return -1;
        if (configured instanceof List<?> list) {
            if (list.isEmpty()) return -1;
            configured = list.getFirst();
            if (configured instanceof List<?> nested) {
                if (nested.isEmpty()) return -1;
                configured = nested.getFirst();
            }
        }
        int slot = this.integer(configured, path + ".slot");
        if (slot < -1 || slot >= 54) throw this.error(path + ".slot", "must be -1 or between 0 and 53");
        return slot;
    }

    private int displayAmount(Map<String, Object> icon, String path) throws IOException {
        Object display = icon.get("display");
        if (display instanceof Map<?, ?>) {
            Map<String, Object> values = this.lowerKeys(this.map(display, path + ".display"));
            return this.intValue(values, "amount", 1, path + ".display");
        }
        return this.intValue(icon, "amount", 1, path);
    }

    private String title(Object configured, String path) throws IOException {
        if (configured == null) return null;
        if (configured instanceof String text) return text;
        List<?> values = this.list(configured, path);
        if (values.isEmpty() || !(values.getFirst() instanceof String text)) {
            throw this.error(path, "expected a string or a nonempty list of strings");
        }
        return text;
    }

    private Map<String, Object> lowerKeys(Map<String, Object> input) {
        Map<String, Object> result = new LinkedHashMap<>();
        input.forEach((key, value) -> result.put(key.toLowerCase(Locale.ROOT), value));
        return result;
    }

    private Map<String, Object> preserveKeyMap(Object value, String path) throws IOException {
        return this.map(value, path);
    }

    private Object localTemplate(Map<String, Object> templates, String reference,
                                 String owner, String path) throws IOException {
        Object exact = templates.get(reference);
        try {
            String alternate;
            if (reference.startsWith("cer-layout:")) {
                CerAddress address = CerAddress.parse(reference, CerAddress.Kind.LAYOUT);
                alternate = owner.equals(address.source()) ? address.id() : null;
            } else if (!reference.isBlank() && reference.chars().noneMatch(Character::isWhitespace)) {
                alternate = CerAddress.layout(owner, reference).toString();
            } else {
                alternate = null;
            }
            Object other = alternate == null ? null : templates.get(alternate);
            if (exact != null && other != null)
                throw this.error(path, "duplicate layout template: " + reference + " and " + alternate);
            if (exact != null || other != null) return exact != null ? exact : other;
        } catch (IllegalArgumentException error) {
            throw this.error(path, error.getMessage(), error);
        }
        throw this.error(path, "unknown template " + reference);
    }

    LoadedRecipe recipe(String key, Map<String, Object> values, Map<String, Object> templates, String path) throws IOException {
        CerAddress address = this.recipeAddress(key, path);
        this.keys(values, path, Set.of("enabled", "workstation", "layout", "ingredients", "results", "description", "permission", "decorations"));
        Map<String, Object> station = this.map(values.get("workstation"), path + ".workstation");
        this.keys(station, path + ".workstation", Set.of("id", "icon", "display-icon", "name", "slot", "query-recipe", "query-usage"));
        CerAddress stationAddress = stationAddress(station.get("id"), path + ".workstation.id", address.source());
        RecipeWorkstation workstation;
        try {
            workstation = new RecipeWorkstation(stationAddress.id(),
                    this.item(station.get("icon"), path + ".workstation.icon"),
                    this.string(station.get("name"), path + ".workstation.name", false),
                    null,
                    station.get("display-icon") == null ? null
                            : this.item(station.get("display-icon"), path + ".workstation.display-icon"),
                    this.query(station, QueryPolicy.BOTH, path + ".workstation"));
        } catch (IllegalArgumentException | NullPointerException error) {
            throw this.error(path + ".workstation", error.getMessage(), error);
        }
        Object configuredLayout = values.get("layout");
        Map<String, Object> layoutValues;
        String templateId = null;
        if (configuredLayout instanceof String text) {
            templateId = text;
            layoutValues = Map.of();
        } else {
            layoutValues = configuredLayout == null ? Map.of() : this.map(configuredLayout, path + ".layout");
            if (layoutValues.containsKey("template")) templateId = this.string(layoutValues.get("template"), path + ".layout.template", true);
        }
        this.keys(layoutValues, path + ".layout", RecipeDocumentSchema.LAYOUT_KEYS);
        Map<String, Object> merged = new LinkedHashMap<>();
        if (templateId != null) {
            Object template = this.localTemplate(templates, templateId, address.source(), path + ".layout.template");
            merged.putAll(this.map(template, "layouts." + templateId));
        }
        merged.putAll(layoutValues);
        Integer stationSlot = station.containsKey("slot") ? this.integer(station.get("slot"), path + ".workstation.slot") : null;
        RecipeLayout layout = this.layout(merged, stationSlot, path + ".layout");
        List<RecipeIngredient> ingredients = new ArrayList<>();
        this.ingredients(values.get("ingredients"), ingredients, path + ".ingredients", false, layout.rows());
        int decorationStart = ingredients.size();
        this.ingredients(values.get("decorations"), ingredients, path + ".decorations", true, layout.rows());
        List<RecipeResult> results = new ArrayList<>();
        List<?> configuredResults = this.list(values.get("results"), path + ".results");
        if (configuredResults.isEmpty()) throw this.error(path + ".results", "at least one result is required");
        for (int i = 0; i < configuredResults.size(); i++) {
            String resultPath = path + ".results[" + i + "]";
            Map<String, Object> result = this.map(configuredResults.get(i), resultPath);
            this.keys(result, resultPath, RecipeDocumentSchema.RESULT_KEYS);
            results.add(new RecipeResult(this.entryItem(result, resultPath), this.amount(result, resultPath),
                    this.contentSlot(result, resultPath, layout.rows()), this.string(result.get("note"), resultPath + ".note", false),
                    null, this.query(result, QueryPolicy.BOTH, resultPath)));
        }
        if (templateId == null && layoutValues.keySet().stream().allMatch("title"::equals)
                && simpleTitle(layout.title(), null) && stationSlot == null
                && ingredients.stream().allMatch(i -> i.slot() < 0) && results.stream().allMatch(r -> r.slot() < 0)) {
            layout = layout.asAutomatic();
        }
        this.validateSlots(layout, ingredients, decorationStart, results, path);
        try {
            return new LoadedRecipe(address.source(), stationAddress.source(),
                    new DisplayRecipe(address.id(), workstation, layout, ingredients, results,
                            this.strings(values.get("description"), path + ".description"),
                            this.string(values.get("permission"), path + ".permission", false), null));
        } catch (IllegalArgumentException | NullPointerException error) {
            throw this.error(path, error.getMessage(), error);
        }
    }

    private void ingredients(Object value, List<RecipeIngredient> output, String path, boolean decoration, int rows) throws IOException {
        List<?> entries = this.list(value, path);
        for (int i = 0; i < entries.size(); i++) {
            String entryPath = path + "[" + i + "]";
            Map<String, Object> entry = this.map(entries.get(i), entryPath);
            this.keys(entry, entryPath, RecipeDocumentSchema.INGREDIENT_KEYS);
            RecipeIngredient.Role role = decoration ? RecipeIngredient.Role.INFO : RecipeIngredient.Role.INGREDIENT;
            if (entry.containsKey("role")) {
                try { role = RecipeIngredient.Role.valueOf(this.string(entry.get("role"), entryPath + ".role", true).toUpperCase(Locale.ROOT)); }
                catch (IllegalArgumentException error) { throw this.error(entryPath + ".role", "expected INGREDIENT, TOOL, CONTAINER, FUEL or INFO", error); }
                if (decoration && role != RecipeIngredient.Role.INFO) throw this.error(entryPath + ".role", "decorations must use INFO");
            }
            List<RecipeItem> choices = new ArrayList<>();
            if (entry.containsKey("choices")) {
                if (entry.containsKey("item") || entry.containsKey("id") || entry.containsKey("provider")) {
                    throw this.error(entryPath, "use choices or a single item, not both; put provider inside each choice");
                }
                List<?> configured = this.list(entry.get("choices"), entryPath + ".choices");
                if (configured.isEmpty()) throw this.error(entryPath + ".choices", "at least one item is required");
                for (int choice = 0; choice < configured.size(); choice++) {
                    RecipeItem item = this.item(configured.get(choice), entryPath + ".choices[" + choice + "]");
                    choices.add(overrideDisplay(item, entry, entryPath));
                }
            } else choices.add(this.entryItem(entry, entryPath));
            output.add(new RecipeIngredient(choices, this.amount(entry, entryPath), this.contentSlot(entry, entryPath, rows), role,
                    this.query(entry, role == RecipeIngredient.Role.INFO ? QueryPolicy.NONE : QueryPolicy.BOTH, entryPath)));
        }
    }

    private RecipeItem entryItem(Map<String, Object> entry, String path) throws IOException {
        if (entry.containsKey("item")) {
            if (entry.containsKey("id") || entry.containsKey("provider")) throw this.error(path, "use item or provider/id, not both");
            RecipeItem item = this.item(entry.get("item"), path + ".item");
            return overrideDisplay(item, entry, path);
        }
        Map<String, Object> item = new LinkedHashMap<>();
        for (String key : RecipeDocumentSchema.ITEM_KEYS) {
            if (entry.containsKey(key)) item.put(key, entry.get(key));
        }
        return this.item(item, path);
    }

    private RecipeItem item(Object value, String path) throws IOException {
        if (value instanceof String id) {
            try { return this.translate(this.identity(id, path)); }
            catch (IllegalArgumentException error) { throw this.error(path, error.getMessage(), error); }
        }
        Map<String, Object> item = this.map(value, path);
        this.keys(item, path, RecipeDocumentSchema.ITEM_KEYS);
        String id = this.string(item.get("id"), path + ".id", true);
        RecipeItem identity = this.identity(id, item, path);
        String provider = identity.provider();
        LocalizedName name = this.localizedName(item.get("name"), path + ".name");
        try {
            return this.translate(new RecipeItem(provider, identity.id(), null, name.value(), this.optionalLore(item, path),
                    name.localized()));
        } catch (IllegalArgumentException error) { throw this.error(path, error.getMessage(), error); }
    }

    private RecipeItem overrideDisplay(RecipeItem item, Map<String, Object> entry, String path) throws IOException {
        LocalizedName name = entry.containsKey("name")
                ? this.localizedName(entry.get("name"), path + ".name")
                : new LocalizedName(item.name(), item.localizedNames());
        List<String> lore = entry.containsKey("lore") ? this.optionalLore(entry, path) : item.lore();
        return new RecipeItem(item.provider(), item.id(), item.icon(), name.value(), lore, name.localized(),
                entry.containsKey("lore") ? List.of() : item.localizedLore());
    }

    private List<String> optionalLore(Map<String, Object> item, String path) throws IOException {
        return !item.containsKey("lore") || item.get("lore") == null ? null : this.strings(item.get("lore"), path + ".lore");
    }

    private LocalizedName localizedName(Object configured, String path) throws IOException {
        if (configured == null) return new LocalizedName(null, Map.of());
        if (configured instanceof String text) return new LocalizedName(text, Map.of());
        Map<String, Object> values = this.map(configured, path);
        Map<String, String> localized = new LinkedHashMap<>();
        for (var entry : values.entrySet()) {
            String locale = LanguageManager.normalizeSupportedLocale(entry.getKey());
            if (locale == null) {
                locale = entry.getKey().trim().replace('-', '_');
                if (locale.isBlank()) throw this.error(path, "translation locale must not be blank");
            }
            localized.put(locale, this.string(entry.getValue(), path + "." + entry.getKey(), false));
        }
        if (localized.isEmpty()) throw this.error(path, "expected a string or locale-to-string map");
        String fallback = localized.get("en_US");
        if (fallback == null || fallback.isBlank()) fallback = localized.values().iterator().next();
        return new LocalizedName(fallback, localized);
    }

    private LocalizedText localizedText(Object configured, String path) throws IOException {
        if (configured == null) return null;
        Map<String, Object> values = this.map(configured, path);
        Map<String, String> translations = new LinkedHashMap<>();
        for (var entry : values.entrySet()) {
            if (entry.getKey().isBlank()) throw this.error(path, "translation locale must not be blank");
            translations.put(entry.getKey(), this.string(entry.getValue(), path + "." + entry.getKey(), false));
        }
        return LocalizedText.of(translations);
    }

    private record LocalizedName(String value, Map<String, String> localized) {
        private LocalizedName {
            localized = localized == null ? Map.of() : Map.copyOf(localized);
        }
    }

    RecipeLayout layout(Map<String, Object> values, Integer stationSlot, String path) throws IOException {
        String type = values.containsKey("type") ? this.string(values.get("type"), path + ".type", true) : "chest";
        if (!type.equalsIgnoreCase("chest")) throw this.error(path + ".type", "only chest is supported");
        int rows = this.intValue(values, "rows", 6, path);
        if (rows < 1 || rows > 6) throw this.error(path + ".rows", "must be between 1 and 6");
        int bottom = (rows - 1) * 9;
        int station = stationSlot == null ? this.intValue(values, "workstation-slot", rows == 1 ? -1 : 4, path) : stationSlot;
        int information = this.intValue(values, "information-slot", bottom + 4, path);
        int previous = this.intValue(values, "previous-slot", bottom, path);
        int back = this.intValue(values, "back-slot", bottom + 3, path);
        int next = this.intValue(values, "next-slot", bottom + 8, path);
        try { return new RecipeLayout(rows, this.string(values.get("title"), path + ".title", false), station, information, previous, back, next); }
        catch (IllegalArgumentException error) { throw this.error(path, error.getMessage(), error); }
    }

    private void validateSlots(RecipeLayout layout, List<RecipeIngredient> ingredients, int decorationStart, List<RecipeResult> results, String path) throws IOException {
        Map<Integer, String> occupied = new HashMap<>();
        occupied.put(layout.workstationSlot(), path + ".workstation.slot");
        occupied.put(layout.informationSlot(), path + ".layout.information-slot");
        occupied.put(layout.previousSlot(), path + ".layout.previous-slot");
        occupied.put(layout.backSlot(), path + ".layout.back-slot");
        occupied.put(layout.nextSlot(), path + ".layout.next-slot");
        for (int i = 0; i < ingredients.size(); i++) {
            String entryPath = i < decorationStart ? path + ".ingredients[" + i + "]" : path + ".decorations[" + (i - decorationStart) + "]";
            this.reserve(occupied, ingredients.get(i).slot(), entryPath + ".slot");
        }
        for (int i = 0; i < results.size(); i++) this.reserve(occupied, results.get(i).slot(), path + ".results[" + i + "].slot");
    }

    private void reserve(Map<Integer, String> occupied, int slot, String path) throws IOException {
        if (slot < 0) return;
        String previous = occupied.putIfAbsent(slot, path);
        if (previous != null) throw this.error(path, "slot " + slot + " overlaps " + previous);
    }

    private int amount(Map<String, Object> value, String path) throws IOException {
        int amount = this.intValue(value, "amount", 1, path);
        if (amount < 1) throw this.error(path + ".amount", "must be positive");
        return amount;
    }

    private int contentSlot(Map<String, Object> value, String path, int rows) throws IOException {
        int slot = this.intValue(value, "slot", -1, path);
        if (slot < -1 || slot >= rows * 9) throw this.error(path + ".slot", "must be -1 or between 0 and " + (rows * 9 - 1));
        return slot;
    }

    private int intValue(Map<String, Object> values, String key, int fallback, String path) throws IOException {
        return values.containsKey(key) ? this.integer(values.get(key), path + "." + key) : fallback;
    }

    private int integer(Object value, String path) throws IOException {
        if (!(value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long)) throw this.error(path, "expected an integer");
        long number = ((Number) value).longValue();
        if (number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) throw this.error(path, "integer is out of range");
        return (int) number;
    }

    boolean bool(Map<String, Object> values, String key, boolean fallback, String path) throws IOException {
        if (!values.containsKey(key)) return fallback;
        if (!(values.get(key) instanceof Boolean value)) throw this.error(path, "expected true or false");
        return value;
    }

    private String string(Object value, String path, boolean required) throws IOException {
        if (value == null && !required) return null;
        if (!(value instanceof String text) || required && text.isBlank()) throw this.error(path, "expected " + (required ? "a nonempty string" : "a string"));
        return text;
    }

    private List<?> list(Object value, String path) throws IOException {
        if (value == null) return List.of();
        if (!(value instanceof List<?> list)) throw this.error(path, "expected a list");
        return list;
    }

    private List<String> strings(Object value, String path) throws IOException {
        List<?> configured = this.list(value, path);
        List<String> strings = new ArrayList<>(configured.size());
        for (int i = 0; i < configured.size(); i++) {
            if (!(configured.get(i) instanceof String text)) throw this.error(path + "[" + i + "]", "expected a string");
            strings.add(text);
        }
        return List.copyOf(strings);
    }

    Map<String, Object> map(Object value, String path) throws IOException {
        if (!(value instanceof Map<?, ?> map)) throw this.error(path, "expected a mapping");
        Map<String, Object> result = new LinkedHashMap<>();
        for (var entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) throw this.error(path, "mapping keys must be strings");
            result.put(key, entry.getValue());
        }
        return result;
    }

    void keys(Map<String, Object> values, String path, Set<String> allowed) throws IOException {
        for (String key : values.keySet()) if (!allowed.contains(key)) throw this.error(path.isEmpty() ? key : path + "." + key, "unknown setting");
    }

    IOException error(String path, String message) { return new IOException(this.file + ": " + path + ": " + message); }
    IOException error(String path, String message, Throwable cause) { return new IOException(this.file + ": " + path + ": " + message, cause); }
}
