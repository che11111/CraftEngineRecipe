package dev.che1s.cerweb;

import dev.che1s.craftenginerecipe.CraftEngineRecipePlugin;
import dev.che1s.craftenginerecipe.api.*;
import dev.che1s.craftenginerecipe.api.extension.TreeGrowthRecipe;
import dev.che1s.craftenginerecipe.gui.RecipeSlotMap;
import dev.che1s.craftenginerecipe.gui.VanillaStationPage;
import dev.che1s.craftenginerecipe.i18n.LanguageManager;
import dev.che1s.craftenginerecipe.platform.Platform;
import dev.che1s.craftenginerecipe.config.NavigationFolders;
import dev.che1s.craftenginerecipe.recipe.presentation.RecipePresentation;
import dev.che1s.craftenginerecipe.recipe.presentation.StationNames;
import dev.che1s.craftenginerecipe.recipe.PublicRecipeCatalog;
import dev.che1s.craftenginerecipe.util.DisplayNames;
import dev.che1s.craftenginerecipe.util.ItemBridge;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.momirealms.craftengine.core.plugin.CraftEngine;


import java.util.*;
import java.util.regex.Pattern;

/** 所有运行中游戏对象的访问都由全局调度器执行。 */
final class Catalog {
    record BannerLayer(String texture, int colour) {}

    record Icon(
            String model,
            String material,
            int modelData,
            String sourceId,
            String skin,
            int canvas,
            Integer potionColour,
            List<BannerLayer> bannerPatterns, List<String> modelStrings) {
        Icon(String model, String material, int modelData, String sourceId) {
            this(model, material, modelData, sourceId, null, 16, null);
        }

        Icon(String model, String material, int modelData, String sourceId,
                String skin, int canvas, Integer potionColour) {
            this(model, material, modelData, sourceId, skin, canvas, potionColour, List.of());
        }

        Icon(String model, String material, int modelData, String sourceId,
                String skin, int canvas, Integer potionColour, List<BannerLayer> bannerPatterns) {
            this(model, material, modelData, sourceId, skin, canvas, potionColour, bannerPatterns, List.of());
        }

        Icon {
            modelStrings = List.copyOf(modelStrings);
            bannerPatterns = bannerPatterns == null ? List.of() : List.copyOf(bannerPatterns);
        }
    }

    record Variant(RecipeItem item, int canvas) {}

    record Item(String id, Icon icon, Map<String, String> names, Map<String, List<String>> lore,
                int summaryLines, ItemDetails details, Map<String, Object> decodedData) {}

    record Slot(
            int x,
            int y,
            int size,
            String role,
            List<Integer> items,
            int amount,
            String target,
            boolean recipe,
            boolean usage) {}

    record Input(List<String> choices, int amount) {}

    record Recipe(
            String id,
            String address,
            String station,
            Map<String, String> titles,
            String gui,
            int rows,
            TitleArtwork background,
            List<List<Slot>> pages,
            List<String> outputs,
            List<String> uses,
            List<Input> inputs,
            Map<String, Long> yields,
            Map<String, List<String>> notes) {}

    record Station(String id, String folder, int icon) {}

    Map<String, String> itemAliases = Map.of();
    final Map<String, Station> stations = new LinkedHashMap<>();
    final Map<String, Map<String, String>> stationLabels = new LinkedHashMap<>();
    final Map<String, Map<String, String>> folderLabels = new LinkedHashMap<>();
    final List<Item> items = new ArrayList<>();
    final List<Recipe> recipes = new ArrayList<>();
    final List<String> locales = LanguageManager.supportedLocales();
    final Map<Variant, Integer> registered = new HashMap<>();
    private final Map<String, TooltipText> tooltips = new HashMap<>();
    final CraftEngineRecipePlugin core;
    private final Map<String, Optional<TitleArtwork>> artwork = new HashMap<>();
    private final Map<Integer, Integer> fontAdvances =
            TitleArtwork.advances(CraftEngine.instance().fontManager().offsetFont());
    private final Map<String, String> storedItemData;
    private static final Pattern TAG =
            Pattern.compile("<[^<>]+>|[§][a-fk-or0-9x]", Pattern.CASE_INSENSITIVE);

    Catalog(CraftEngineRecipePlugin core) {
        this.core = core;
        this.storedItemData = ItemDataPayloads.read(
                core.getDataFolder().toPath().resolve("item"), core.getLogger());
    }

    boolean advance(PublicRecipeCatalog entries) {
        return entries.advanceEntry(entry -> add(entry.display(), entry.recipeAddress(), entry.stationAddress()));
    }

    private void add(DisplayRecipe source, String recipeAddress, String stationAddress) {
        String gui = Objects.requireNonNullElse(RecipePresentation.nativePage(source), "chest");
        DisplayRecipe display = source;
        String themeBackground = null;
        String themeInformationItemModel = null;
        if (gui.equals("chest")) {
            var theme = core.extensions().chestPresentation(source);
            if (theme != null) {
                display = theme.recipe();
                themeBackground = theme.background();
                themeInformationItemModel = theme.informationItemModel();
            }
        }
        var l = display.layout();
        var pages = new ArrayList<List<Slot>>();
        if (gui.equals("chest")) {
            for (var page : RecipeSlotMap.chestPages(display)) {
                var slots = new ArrayList<Slot>();
                for (var p : page)
                    slots.add(
                            slot(
                                    display,
                                    p.result(),
                                    p.index(),
                                    8 + p.slot() % 9 * 18,
                                    18 + p.slot() / 9 * 18));
                if (l.workstationSlot() >= 0) {
                    int s = l.workstationSlot();
                    var station = display.workstation();
                    var icon = station.recipeIcon();
                    int size = station.displayIcon() == null ? 16 : 32;
                    slots.add(
                            new Slot(
                                    8 + s % 9 * 18,
                                    18 + s / 9 * 18,
                                    size,
                                    "station",
                                    List.of(register(icon, size)),
                                    1,
                                    CerItemId.format(station.icon()),
                                    station.query().recipe(),
                                    station.query().usage()));
                }
                control(slots, l.previousSlot(), "previous", core.config().prevPage());
                control(slots, l.nextSlot(), "next", core.config().nextPage());
                control(slots, l.backSlot(), "back", core.config().back());
                if (!display.description().isEmpty()) {
                    String infoModel = themeInformationItemModel;
                    if (infoModel == null && DefaultRecipePage.fromLayout(l) != null) {
                        infoModel = DefaultRecipePage.INFORMATION_ITEM_MODEL;
                    }
                    control(slots, l.informationSlot(), "info", core.config().info(), infoModel);
                }
                pages.add(slots);
            }
        } else {
            var stationPage = VanillaStationPage.from(gui);
            if (stationPage == null) {
                pages.add(nativeSlots(gui, display));
            } else {
                pages.add(standardSlots(stationPage, display));
                gui = "chest";
                themeBackground = stationPage.image();
            }
        }
        var station = source.workstation();
        Map<String, String> titles = new LinkedHashMap<>();
        Map<String, List<String>> notes = new LinkedHashMap<>();
        String title = l.localizedTitle(core.lang().locale());
        for (String locale : locales) {
            String label = l.localizedTitle(locale);
            String stationLabel =
                    StationNames.resolve(display.workstation(), core.lang().view(locale));
            if (label == null
                    || label.isBlank()
                    || label.startsWith(RecipeLayout.JSON_TITLE_PREFIX)) {
                label = stationLabel;
            } else {
                label = replaceWorkstationTitle(
                        label, display.workstation().name(), stationLabel);
            }
            titles.put(locale, text(label == null ? station.id() : label, locale));
            if (!display.description().isEmpty())
                notes.put(
                        locale, display.description().stream().map(line -> text(line, locale)).toList());
        }
        Products products = products(source);
        var inputs = new ArrayList<Input>();
        var uses = new LinkedHashSet<String>();
        for (var ing : source.ingredients()) {
            if (ing.role() == RecipeIngredient.Role.INFO) continue;
            var choices = ing.choices().stream().map(CerItemId::format).distinct().toList();
            uses.addAll(choices);
            if (isCraftingInput(source, ing)) inputs.add(new Input(choices, ing.amount()));
        }
        uses.add(CerItemId.format(station.icon()));
        recipes.add(
                new Recipe(
                        source.id(),
                        recipeAddress,
                        stationAddress,
                        titles,
                        gui,
                        themeBackground != null && RecipePresentation.nativePage(source) != null ? 6 : l.rows(),
                        background(display, title, themeBackground),
                        pages,
                        products.outputs(),
                        List.copyOf(uses),
                        List.copyOf(inputs),
                        products.yields(),
                        notes));
    }

    record Products(List<String> outputs, Map<String, Long> yields) {}

    static Products products(DisplayRecipe recipe) {
        Map<String, Long> amounts = new LinkedHashMap<>();
        for (var result : recipe.results()) {
            amounts.merge(CerItemId.format(result.item()), (long) result.amount(), Long::sum);
        }
        // 树木结果标识生成的方块种类，图标数量不代表采收量。
        Map<String, Long> yields = TreeGrowthRecipe.STATION_ID.equals(recipe.workstation().id())
                ? Map.of() : Collections.unmodifiableMap(amounts);
        return new Products(List.copyOf(amounts.keySet()), yields);
    }

    static String replaceWorkstationTitle(String title, String sourceName, String localizedName) {
        if (title == null || sourceName == null || sourceName.isBlank()
                || localizedName == null || localizedName.isBlank()) return title;
        return title.contains(sourceName) ? title.replace(sourceName, localizedName) : title;
    }

    private static final int WORLDGEN_BLOCK_SLOT = 6;
    private static final Set<String> WORLDGEN_STATIONS = Set.of(
            "minecraft_worldgen:natural_generation", "craftengine_worldgen:natural_generation");

    static boolean isCraftingInput(DisplayRecipe recipe, RecipeIngredient ingredient) {
        // 自然生成页把野外待采集的方块放在此槽供用途查询，不计作制作原料。
        if (ingredient.slot() == WORLDGEN_BLOCK_SLOT && WORLDGEN_STATIONS.contains(recipe.workstation().id())) {
            return false;
        }
        if (ingredient.role() == RecipeIngredient.Role.INGREDIENT) return true;
        if (ingredient.role() != RecipeIngredient.Role.CONTAINER) return false;
        return recipe.consumes(ingredient);
    }

    void finish(PublicRecipeCatalog entries) {
        for (var station : entries.workstations()) {
            String id = core.recipeIndex().stationAddress(station.id());
            String path = core.folders().folder(NavigationFolders.Kind.WORKSTATION, station.id());
            stations.put(id, new Station(id, path, register(station.icon())));
            for (String locale : locales) {
                var language = core.lang().view(locale);
                stationLabels.computeIfAbsent(locale, key -> new LinkedHashMap<>())
                        .put(id, text(StationNames.resolve(station, language), locale));
                if (path.isEmpty()) continue;
                var names = folderLabels.computeIfAbsent(locale, key -> new LinkedHashMap<>());
                String prefix = "";
                for (String part : path.split("/")) {
                    prefix = prefix.isEmpty() ? part : prefix + "/" + part;
                    String folderPath = prefix;
                    names.computeIfAbsent(prefix, key -> text(
                            core.folders().label(NavigationFolders.Kind.WORKSTATION, folderPath, language), locale));
                }
            }
        }
        itemAliases = entries.itemAliases();
    }

    CatalogSnapshot snapshot() {
        return new CatalogSnapshot(
                stations,
                stationLabels,
                folderLabels,
                items,
                recipes,
                locales,
                itemAliases);
    }

    private TitleArtwork background(DisplayRecipe recipe, String title, String themeBackground) {
        String raw = title;
        if (raw == null || !(raw.startsWith(RecipeLayout.JSON_TITLE_PREFIX) || raw.contains("<image:"))) {
            String image = themeBackground != null ? themeBackground : RecipePresentation.backgroundImage(
                    recipe.id(), recipe.workstation().id(), recipe.layout().workstationSlot());
            if (image == null) return null;
            raw = RecipePresentation.title(image, "");
        }
        return artwork.computeIfAbsent(raw, this::parseArtwork).orElse(null);
    }

    private Optional<TitleArtwork> parseArtwork(String raw) {
        try {
            var title = raw.startsWith(RecipeLayout.JSON_TITLE_PREFIX)
                    ? net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson()
                            .deserialize(raw.substring(RecipeLayout.JSON_TITLE_PREFIX.length()))
                    : core.config().mm(raw);
            var fonts = CraftEngine.instance().fontManager();
            String offsetFont = fonts.offsetFont() == null ? null : fonts.offsetFont().font().toString();
            return Optional.ofNullable(TitleArtwork.read(title, offsetFont, fontAdvances, fonts::bitmapImageByCodepoint));
        } catch (com.google.gson.JsonParseException malformedTitle) {
            return Optional.empty();
        }
    }

    private List<Slot> standardSlots(VanillaStationPage station, DisplayRecipe recipe) {
        var slots = new ArrayList<Slot>();
        boolean hasFuel = false;
        for (var placement : station.slots(recipe)) {
            int cell = placement.slot();
            hasFuel |= cell == station.fuelSlot();
            slots.add(slot(recipe, placement.result(), placement.index(),
                    8 + cell % 9 * 18, 18 + cell / 9 * 18));
        }
        int fuel = station.fuelSlot();
        if (fuel >= 0 && !hasFuel) {
            slots.add(fixed(station.defaultFuel(), 8 + fuel % 9 * 18, 18 + fuel / 9 * 18));
        }
        return slots;
    }

    private List<Slot> nativeSlots(String gui, DisplayRecipe r) {
        var slots = new ArrayList<Slot>();
        if (r.results().isEmpty() || r.ingredients().isEmpty()) return slots;
        switch (gui) {
            case "crafting" -> {
                for (int i = 0; i < r.ingredients().size(); i++) {
                    int s = r.ingredients().get(i).slot(), col = s % 9 - 1, row = s / 9 - 1;
                    if (col >= 0 && col < 3 && row >= 0 && row < 3)
                        slots.add(slot(r, false, i, 30 + col * 18, 17 + row * 18));
                }
                slots.add(slot(r, true, 0, 124, 35));
            }
            case "smithing" -> {
                for (int i = 0; i < Math.min(3, r.ingredients().size()); i++)
                    slots.add(slot(r, false, i, 8 + 18 * i, 48));
                slots.add(slot(r, true, 0, 98, 48));
            }
            case "stonecutting" -> {
                slots.add(slot(r, false, 0, 20, 33));
                slots.add(slot(r, true, 0, 53, 15));
            }
            case "brewing" -> {
                var brewing = RecipeSlotMap.brewing(r);
                if (brewing.reagent() >= 0) slots.add(slot(r, false, brewing.reagent(), 79, 17));
                if (brewing.bottle() >= 0) slots.add(slot(r, false, brewing.bottle(), 56, 51));
                slots.add(slot(r, true, 0, 102, 51));
                slots.add(brewing.fuel() < 0 ? fixed("minecraft:blaze_powder", 17, 17)
                        : slot(r, false, brewing.fuel(), 17, 17));
            }
            case "smelting", "blasting", "smoking", "campfire", "campfire_cooking" -> {
                slots.add(slot(r, false, 0, 56, 17));
                slots.add(slot(r, true, 0, 116, 35));
                if (!gui.startsWith("campfire")) slots.add(fixed("minecraft:coal", 56, 53));
            }
            default -> {}
        }
        return slots;
    }

    private Slot fixed(String id, int x, int y) {
        return new Slot(
                x, y, 16, "fuel", List.of(register(RecipeItem.of(id))), 1, null, false, false);
    }

    private Slot slot(DisplayRecipe r, boolean result, int i, int x, int y) {
        if (result) {
            var o = r.results().get(i);
            return new Slot(
                    x,
                    y,
                    16,
                    "result",
                    List.of(register(o.item())),
                    o.amount(),
                    null,
                    o.query().recipe(),
                    o.query().usage());
        }
        var in = r.ingredients().get(i);
        String descriptionModel = RecipePresentation.descriptionModel(r, in);
        if (descriptionModel != null) {
            var icon = ItemBridge.icon(descriptionModel, org.bukkit.Material.PAPER, Component.empty(), null);
            return new Slot(x, y, 16, "info", List.of(register(RecipeItem.stack("cer", "info", icon))),
                    1, null, false, false);
        }
        boolean defaultPage = DefaultRecipePage.fromLayout(r.layout()) != null;
        return new Slot(
                x,
                y,
                16,
                in.role().name().toLowerCase(Locale.ROOT),
                in.choices().stream().map(item -> register(defaultPage && isApiNote(item)
                        ? withItemModel(item, DefaultRecipePage.INFORMATION_ITEM_MODEL) : item)).toList(),
                in.amount(),
                null,
                in.query().recipe(),
                in.query().usage());
    }

    private void control(
            List<Slot> slots,
            int s,
            String role,
            dev.che1s.craftenginerecipe.config.CerConfig.ButtonDef def) {
        control(slots, s, role, def, null);
    }

    private void control(
            List<Slot> slots,
            int s,
            String role,
            dev.che1s.craftenginerecipe.config.CerConfig.ButtonDef def,
            String modelOverride) {
        if (s < 0) return;
        RecipeItem icon =
                RecipeItem.stack(
                        "cer", role, ItemBridge.icon(
                                modelOverride == null ? def.itemModel() : modelOverride,
                                def.material(), null, null));
        slots.add(
                new Slot(
                        8 + s % 9 * 18,
                        18 + s / 9 * 18,
                        16,
                        role,
                        List.of(register(icon)),
                        1,
                        null,
                        false,
                        false));
    }

    private static boolean isApiNote(RecipeItem item) {
        return "cer_api".equals(item.provider()) && "note".equals(item.id());
    }

    private static RecipeItem withItemModel(RecipeItem item, String model) {
        var icon = ItemBridge.icon(model, org.bukkit.Material.PAPER, Component.empty(), null);
        return new RecipeItem(item.provider(), item.id(), icon, item.name(), item.lore(),
                item.localizedNames(), item.localizedLore());
    }

    private int register(RecipeItem item) {
        return register(item, 16);
    }

    private int register(RecipeItem item, int canvas) {
        Variant variant = new Variant(item, canvas);
        Integer prior = registered.get(variant);
        if (prior != null) return prior;
        var stack = ItemBridge.build(item, null, 1);
        var meta = stack.getItemMeta();
        List<BannerLayer> bannerPatterns = meta instanceof org.bukkit.inventory.meta.BannerMeta bannerMeta
                ? bannerMeta.getPatterns().stream()
                        .map(pattern -> {
                            String key = pattern.getPattern().key().asString();
                            int separator = key.indexOf(':');
                            String texture = key.substring(0, separator + 1)
                                    + "entity/banner/" + key.substring(separator + 1);
                            return new BannerLayer(texture, pattern.getColor().getColor().asRGB());
                        })
                        .toList()
                : List.of();
        String material = stack.getType().getKey().toString();
        String model = meta == null ? null : Platform.current().items().get(meta);
        Component stackName = meta != null && meta.hasDisplayName() ? meta.displayName() : null;
        if (stackName == null && meta != null && meta.hasItemName()) stackName = meta.itemName();
        List<Component> stackLore = meta == null ? null : meta.lore();
        var potion = PotionAppearance.read(stack, meta);
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, List<String>> lore = new LinkedHashMap<>();
        boolean nativeId = item.provider().equals("minecraft") || item.provider().equals("craftengine");
        boolean texturedHead = item.id().startsWith(VanillaHead.PREFIX);
        String fallbackId = texturedHead ? material : item.id();
        for (String locale : locales) {
            var tooltip = tooltips.computeIfAbsent(locale, this::tooltip);
            String name = item.localizedName(locale);
            String sourceName = stackName == null ? null : tooltip.write(stackName);
            if (name == null && nativeId && !(item.hasIcon() && meta != null && meta.hasDisplayName()))
                name = core.data().itemDisplayName(locale, item.id());
            // 没有自定义名称的物品在游戏中显示其材质的本地化名称，
            // 仅包含附魔或耐久损耗的外部掉落物也遵循该规则。
            if (name == null && sourceName == null && (item.hasIcon() || texturedHead))
                name = core.data().vanillaItemName(locale, material);
            if (name == null && sourceName != null) names.put(locale, sourceName);
            else {
                String caption = name == null ? DisplayNames.humanizeItemId(fallbackId) : name;
                String formatted = richText(caption, locale, tooltip);
                // 本地化定义的文本可能与原生样式组件的文本相同。
                names.put(locale, sourceName != null && plainLegacy(sourceName).equals(formatted)
                        ? sourceName : formatted);
            }
            List<String> lines = item.localizedLore(locale);
            if (lines != null) {
                if (!lines.isEmpty()) lore.put(locale,
                        lines.stream().map(line -> richText(line, locale, tooltip)).toList());
            } else if (stackLore != null && !stackLore.isEmpty()) {
                lore.put(locale, stackLore.stream().map(tooltip::write).toList());
            }
            if (!potion.effects().isEmpty()) {
                var combined = new ArrayList<String>();
                for (var effect : potion.effects()) combined.add(tooltip.write(effect));
                combined.addAll(lore.getOrDefault(locale, List.of()));
                lore.put(locale, combined);
            }
        }
        int cmd = meta != null && meta.hasCustomModelData() ? meta.getCustomModelData() : 0;
        var modelStrings = meta != null && meta.hasCustomModelDataComponent()
                ? meta.getCustomModelDataComponent().getStrings() : List.<String>of();
        int index = items.size();
        items.add(
                new Item(
                        CerItemId.format(item),
                        new Icon(
                                model, material, cmd, item.id(), VanillaHead.itemId(stack), canvas,
                                potion.colour(), bannerPatterns, modelStrings),
                        names,
                        lore,
                        potion.effects().size(),
                        ItemDetails.from(item, stack, meta, model),
                        ItemDetails.decodedData(item, stack, storedItemData.get(CerItemId.format(item)))));
        registered.put(variant, index);
        return index;
    }

    private static final Pattern LEGACY = Pattern.compile("§(?:#[0-9a-f]{6}|[0-9a-fk-or])", Pattern.CASE_INSENSITIVE);

    private static String plainLegacy(String value) {
        return value.indexOf('§') < 0 ? value : LEGACY.matcher(value).replaceAll("");
    }

    private TooltipText tooltip(String locale) {
        var translations = core.data().resourcePackTranslations(locale);
        return new TooltipText(java.util.Locale.forLanguageTag(locale.replace('_', '-')), key -> {
            String text = translations.get(key);
            if (text == null && (key.startsWith("item.minecraft.") || key.startsWith("block.minecraft.")))
                text = core.data().vanillaItemName(locale, "minecraft:" + key.substring(key.indexOf('.', key.indexOf('.') + 1) + 1));
            return text;
        });
    }

    private String richText(String raw, String locale, TooltipText tooltip) {
        String translated = DisplayNames.expandTranslationsForLocale(raw, core.data().resourcePackTranslations(locale), locale);
        if (translated.indexOf('§') >= 0)
            return tooltip.write(LegacyComponentSerializer.legacySection().deserialize(translated));
        if (translated.indexOf('<') < 0) return translated;
        return tooltip.write(core.config().mm(translated));
    }

    private String text(String raw, String locale) {
        String translated =
                DisplayNames.expandTranslationsForLocale(
                        raw, core.data().resourcePackTranslations(locale), locale);
        return translated == null ? "" : TAG.matcher(translated).replaceAll("").trim();
    }
}
