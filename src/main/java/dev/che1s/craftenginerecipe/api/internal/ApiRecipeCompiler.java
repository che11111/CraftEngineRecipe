package dev.che1s.craftenginerecipe.api.internal;

import dev.che1s.craftenginerecipe.api.ApiItem;
import dev.che1s.craftenginerecipe.api.ApiNote;
import dev.che1s.craftenginerecipe.api.ApiRecipe;
import dev.che1s.craftenginerecipe.api.DefaultRecipePage;
import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.LocalizedText;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.recipe.ExternalRecipeSnapshot;

import java.util.ArrayList;
import java.util.List;

/** 把公开的简易 API 数据编译为 CER 的展示模型。 */
public final class ApiRecipeCompiler {
    public static final String RECIPE_NAMESPACE = "cer_api";
    public static final String NOTE_PROVIDER = "cer_api";
    public static final String NOTE_ID = "note";
    private ApiRecipeCompiler() {
    }

    public static CompiledRecipe compile(String namespace, ApiRecipe source, String locale) {
        ApiItem station = source.workstation();
        RecipeItem stationIcon = item(station, locale);
        String stationName = resolve(station.name(), locale);
        // 第三方可以使用无命名空间或包含大写字母的物品 ID，目录键使用已有的可逆编码。
        String stationId = stationIcon.id().matches("[a-z0-9_.-]+:[a-z0-9/._-]+") ? stationIcon.id()
                : ExternalRecipeSnapshot.key(stationIcon).toString();
        RecipeWorkstation workstation = new RecipeWorkstation(stationId, stationIcon,
                stationName == null || stationName.isBlank() ? stationIcon.id() : stationName, station.name());

        RecipeLayout layout = source.layout();
        DefaultRecipePage template = DefaultRecipePage.fromLayout(layout);
        if (layout == null) {
            template = DefaultRecipePage.select(source.ingredients().size(), source.results().size());
            layout = template.layout(null, null, false).asAutomatic();
        }
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (ApiItem ingredient : source.ingredients()) {
            // 保留独立条目，分页时由当前图案的原料槽分配。
            ingredients.add(new RecipeIngredient(List.of(item(ingredient, locale)), ingredient.amount(), -1,
                    RecipeIngredient.Role.INGREDIENT));
        }
        if (source.note() != null && !source.note().isEmpty()) {
            int noteSlot = template == null ? layout.informationSlot() : template.noteSlot();
            if (template == null && noteSlot >= 0) {
                // 自定义图案的 I 优先放可本地化的备注物品，释放对应的公共说明控件。
                layout = new RecipeLayout(layout.rows(), layout.title(), layout.workstationSlot(), -1,
                        layout.previousSlot(), layout.backSlot(), layout.nextSlot(), layout.pattern(),
                        layout.nativeUi(), layout.page(), layout.titleTranslations());
            }
            ingredients.add(new RecipeIngredient(List.of(note(source.note(), locale)), 1, noteSlot,
                    RecipeIngredient.Role.INFO));
        }

        List<RecipeResult> results = source.results().stream()
                .map(item -> new RecipeResult(item(item, locale), item.amount(), -1, null))
                .toList();
        String internalId = RECIPE_NAMESPACE + ":" + namespace + "/" + source.id();
        DisplayRecipe display = new DisplayRecipe(internalId, workstation, layout,
                ingredients, results, List.of(), null, null);
        return new CompiledRecipe(namespace, display);
    }

    private static RecipeItem item(ApiItem source, String locale) {
        RecipeItem identity = source.identity();
        String name = resolve(source.name(), locale);
        List<String> lore = resolve(source.lore(), locale);
        return new RecipeItem(identity.provider(), identity.id(), null,
                name == null || name.isBlank() ? null : name,
                lore == null || lore.isEmpty() ? null : lore,
                source.name() == null ? java.util.Map.of() : source.name().translations(), source.lore());
    }

    private static RecipeItem note(ApiNote note, String locale) {
        String name = resolve(note.name(), locale);
        List<String> lore = resolve(note.lore(), locale);
        // 仅提供 Lore 时显式使用空名称，避免透明 PAPER 载体在悬浮提示中显示“纸”。
        return new RecipeItem(NOTE_PROVIDER, NOTE_ID, null,
                name == null || name.isBlank() ? "" : name,
                lore == null || lore.isEmpty() ? null : lore,
                note.name() == null ? java.util.Map.of() : note.name().translations(), note.lore());
    }

    private static String resolve(LocalizedText text, String locale) {
        return text == null || text.isEmpty() ? null : text.resolve(locale);
    }

    private static List<String> resolve(List<LocalizedText> lines, String locale) {
        if (lines == null || lines.isEmpty()) return null;
        List<String> resolved = lines.stream()
                .map(line -> resolve(line, locale))
                .filter(line -> line != null && !line.isBlank())
                .toList();
        return resolved.isEmpty() ? null : resolved;
    }

    public record CompiledRecipe(String source, DisplayRecipe display) {
    }
}
