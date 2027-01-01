package dev.che1s.craftenginerecipe.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Built-in chest textures and their matching input, result and information slots. */
public enum DefaultRecipePage {
    GRID_3X3_1X1("3x3-1x1", 32,
            "####T####", "#########", "##◀◀◀####", "##◀◀◀I▶##", "##◀◀◀####", "#########"),
    GRID_1X1_3X3("1x1-3x3", 30,
            "####T####", "#########", "####▶▶▶##", "##◀I▶▶▶##", "####▶▶▶##", "#########"),
    GRID_2X2_2X2("2x2-2x2", 31,
            "####T####", "#########", "##◀◀#▶▶##", "##◀◀I▶▶##", "#########", "#########"),
    GRID_3X3_3X3("3x3-3x3", 31,
            "####T####", "#########", "#◀◀◀#▶▶▶#", "#◀◀◀I▶▶▶#", "#◀◀◀#▶▶▶#", "#########"),
    GRID_4X4_4X2("4x4-4x2", 41,
            "####T####", "#########", "#◀◀◀◀#▶▶#", "#◀◀◀◀#▶▶#", "#◀◀◀◀I▶▶#", "#◀◀◀◀#▶▶#"),
    GRID_6X6_1X1("6x6-1x1", 33,
            "◀◀◀◀◀◀#T#", "◀◀◀◀◀◀###", "◀◀◀◀◀◀###", "◀◀◀◀◀◀I▶#", "◀◀◀◀◀◀###", "◀◀◀◀◀◀###"),
    GRID_6X6_2X4("6x6-2x4", 42,
            "◀◀◀◀◀◀##T", "◀◀◀◀◀◀###", "◀◀◀◀◀◀#▶▶", "◀◀◀◀◀◀#▶▶", "◀◀◀◀◀◀I▶▶", "◀◀◀◀◀◀#▶▶");

    public static final String INFORMATION_ITEM_MODEL = "cer_api_gui:recipe_info";

    private final String id;
    private final String background;
    private final int noteSlot;
    private final int inputCapacity;
    private final int resultCapacity;
    private final RecipeLayout withInformation;
    private final RecipeLayout withoutInformation;

    DefaultRecipePage(String id, int noteSlot, String... rows) {
        this.id = id;
        this.background = "cer_api_gui:recipe_default_" + id.replace('-', '_');
        this.noteSlot = noteSlot;
        this.withInformation = RecipeLayout.patterned(List.of(rows), null);
        this.withoutInformation = RecipeLayout.patterned(withInformation.pattern().stream()
                .map(row -> row.replace('I', '#')).toList(), null);
        String cells = String.join("", rows);
        this.inputCapacity = (int) cells.chars().filter(c -> c == RecipeLayout.INGREDIENT_MARKER).count();
        this.resultCapacity = (int) cells.chars().filter(c -> c == RecipeLayout.RESULT_MARKER).count();
    }

    public String id() { return id; }
    public String background() { return background; }
    public int noteSlot() { return noteSlot; }
    public int inputCapacity() { return inputCapacity; }
    public int resultCapacity() { return resultCapacity; }

    public static DefaultRecipePage byId(String id) {
        for (var page : values()) if (page.id.equals(id)) return page;
        return null;
    }

    /** Matches the full slot pattern and its controls, including layouts read back from disk. */
    public static DefaultRecipePage fromLayout(RecipeLayout layout) {
        if (layout == null || layout.nativeUi() || layout.page() != null || layout.pattern().isEmpty()) return null;
        for (var page : values()) {
            RecipeLayout base = layout.informationSlot() < 0 ? page.withoutInformation : page.withInformation;
            if (base.pattern().equals(layout.pattern()) && base.workstationSlot() == layout.workstationSlot()
                    && base.informationSlot() == layout.informationSlot() && base.previousSlot() == layout.previousSlot()
                    && base.backSlot() == layout.backSlot() && base.nextSlot() == layout.nextSlot()) return page;
        }
        return null;
    }

    public RecipeLayout layout(String title, LocalizedText translations, boolean showInformation) {
        RecipeLayout base = showInformation ? withInformation : withoutInformation;
        if (title == null && translations == null) return base;
        return new RecipeLayout(base.rows(), title, base.workstationSlot(), base.informationSlot(),
                base.previousSlot(), base.backSlot(), base.nextSlot(), base.pattern(), false, null, translations);
    }

    /** Prefer the fewest pages, then the least unused space across those pages. */
    public static DefaultRecipePage select(int inputs, int results) {
        if (inputs < 0 || results < 0) throw new IllegalArgumentException("Recipe counts must be non-negative");
        DefaultRecipePage best = null;
        long bestPages = Long.MAX_VALUE;
        long bestSlots = Long.MAX_VALUE;
        for (var page : values()) {
            long pages = Math.max(1, Math.max(Math.ceilDiv((long) inputs, page.inputCapacity),
                    Math.ceilDiv((long) results, page.resultCapacity)));
            long slots = pages * (page.inputCapacity + page.resultCapacity);
            // When two templates waste equally many slots, prefer the one whose larger side is needed.
            boolean betterSide = best != null && (inputs > results ? page.inputCapacity > best.inputCapacity
                    : results > inputs && page.resultCapacity > best.resultCapacity);
            if (pages < bestPages || pages == bestPages && (slots < bestSlots || slots == bestSlots && betterSide)) {
                best = page;
                bestPages = pages;
                bestSlots = slots;
            }
        }
        return best;
    }

    public static DefaultRecipePage select(DisplayRecipe recipe) {
        return select(inputCount(recipe), recipe.results().size());
    }

    public boolean fits(DisplayRecipe recipe) {
        return inputCount(recipe) <= inputCapacity && recipe.results().size() <= resultCapacity;
    }

    private static int inputCount(DisplayRecipe recipe) {
        return recipe.ingredients().size() - (noteIndex(recipe) >= 0 ? 1 : 0);
    }

    private static int noteIndex(DisplayRecipe recipe) {
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            RecipeIngredient ingredient = recipe.ingredients().get(i);
            if (ingredient.role() == RecipeIngredient.Role.INFO && ingredient.choices().size() == 1) {
                RecipeItem item = ingredient.choices().getFirst();
                if ("cer_api".equals(item.provider()) && "note".equals(item.id())) return i;
            }
        }
        return -1;
    }

    /** Moves each logical item to the matching region and keeps the API note visible on every page. */
    public DisplayRecipe apply(DisplayRecipe source) {
        int note = noteIndex(source);
        var ingredients = new ArrayList<RecipeIngredient>(source.ingredients().size());
        for (int i = 0; i < source.ingredients().size(); i++) {
            RecipeIngredient ingredient = source.ingredients().get(i);
            int slot = i == note ? noteSlot : -1;
            ingredients.add(ingredient.slot() == slot ? ingredient : new RecipeIngredient(
                    ingredient.choices(), ingredient.amount(), slot, ingredient.role(), ingredient.query()));
        }
        var results = source.results().stream().map(result -> result.slot() < 0 ? result : new RecipeResult(
                result.item(), result.amount(), -1, result.note(), result.viewerLore(), result.query())).toList();
        RecipeWorkstation station = source.workstation();
        if (station.displayIcon() != null) {
            station = new RecipeWorkstation(station.id(), station.icon(), station.name(), station.localizedText(), null, station.query());
        }
        RecipeLayout original = source.layout();
        String title = graphicalTitle(original.title()) ? null : original.title();
        LocalizedText translations = original.titleTranslations();
        if (translations != null && translations.translations().values().stream().anyMatch(DefaultRecipePage::graphicalTitle)) {
            var clean = new LinkedHashMap<String, String>();
            for (var entry : translations.translations().entrySet()) {
                String value = entry.getValue();
                clean.put(entry.getKey(), graphicalTitle(value) ? station.localizedName(entry.getKey()) : value);
            }
            translations = LocalizedText.of(clean);
        }
        RecipeLayout layout = layout(title, translations, note < 0 && !source.description().isEmpty()).asAutomatic();
        return new DisplayRecipe(source.id(), station, layout, ingredients, results, source.description(),
                source.permission(), source.visibility());
    }

    private static boolean graphicalTitle(String title) {
        if (title == null) return false;
        String lower = title.toLowerCase(Locale.ROOT);
        return title.startsWith(RecipeLayout.JSON_TITLE_PREFIX) || lower.contains("<image:") || lower.contains("<shift:");
    }
}
