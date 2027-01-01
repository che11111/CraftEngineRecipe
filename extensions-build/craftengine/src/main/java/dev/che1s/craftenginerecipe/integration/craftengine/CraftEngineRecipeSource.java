package dev.che1s.craftenginerecipe.integration.craftengine;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeLayout;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import dev.che1s.craftenginerecipe.api.RecipeWorkstation;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.CraftEngineIngredients;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import dev.che1s.craftenginerecipe.api.extension.SourceText;
import net.momirealms.craftengine.core.plugin.CraftEngine;
import net.momirealms.craftengine.core.item.recipe.FixedResultRecipe;
import net.momirealms.craftengine.core.item.recipe.Recipe;
import net.momirealms.craftengine.core.item.recipe.RecipeType;
import net.momirealms.craftengine.core.item.recipe.result.CustomRecipeResult;
import net.momirealms.craftengine.core.util.Key;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 将 CraftEngine 固定产物配方一次性转换为可编辑 CER YAML 的桥接器。 */
public final class CraftEngineRecipeSource implements RecipeSource {
    public static final String SOURCE_ID = "craftengine";
    private static final Key RECIPE_BOOK_ITEM = Key.of("cer_recipe_book:recipe_book");
    private final SourceContext context;
    private final SourceText text;

    public CraftEngineRecipeSource(SourceContext context) {
        this.context = context;
        this.text = context.text("craftengine");
    }

    @Override public String id() { return SOURCE_ID; }
    @Override public boolean ready() { return this.context.craftEngineDataReady(); }
    @Override public long revision() { return this.context.craftEngineDataGeneration(); }

    @Override
    public List<DisplayRecipe> capture() {
        List<DisplayRecipe> out = new ArrayList<>();
        for (RecipeType type : RecipeType.values()) {
            Page page = page(type);
            if (page == null) continue;
            for (Recipe recipe : CraftEngine.instance().recipeManager().recipesByType(type)) {
                try {
                    // 配方发现与 CER 是否支持展示应分别判断。
                    if (!(recipe instanceof FixedResultRecipe fixed)) continue;
                    CustomRecipeResult result = fixed.result();
                    if (result == null || result.item() == null || result.item().id() == null) continue;
                    // 配方书由核心维护独立的查询展示文件，避免查询页重复。
                    if (RECIPE_BOOK_ITEM.equals(result.item().id())) continue;
                    List<RecipeIngredient> ingredients = CraftEngineIngredients.read(recipe);
                    if (ingredients.isEmpty()) continue;
                    String stationName = this.text.deferred("station." + page.langKey(),
                            this.context.coreText().apply("ui.workstations.categories." + page.langKey()));
                    String recipeId = "craftengine:" + page.id() + "/"
                            + recipe.id().toString().replace(':', '/').toLowerCase(Locale.ROOT);
                    RecipeWorkstation station = new RecipeWorkstation(
                            "minecraft:" + page.id(),
                            RecipeItem.of("minecraft:" + page.icon()), stationName);
                    RecipeLayout layout = RecipeLayout.page(stationName, page.page());
                    out.add(new DisplayRecipe(recipeId, station, layout, ingredients,
                            List.of(new RecipeResult(resultItem(result), Math.max(1, result.count()), 24, null)),
                            List.of(), null, player -> true));
                } catch (RuntimeException | LinkageError ignored) {
                    // 含非标准字段的自定义序列化器无法安全地展平。
                }
            }
        }
        return List.copyOf(out);
    }

    private static RecipeItem resultItem(CustomRecipeResult result) {
        try {
            return CraftEngineIngredients.resultItem(result);
        } catch (NoSuchMethodError olderCore) {
            // 单独升级扩展时，旧核心仍可读取其原本支持的物品标识。
            return RecipeItem.of(result.item().id().toString());
        }
    }

    private static Page page(RecipeType type) {
        return switch (type) {
            case CRAFTING -> new Page("crafting", "crafting", "crafting_table", "crafting");
            case SMELTING -> new Page("smelting", "smelting", "furnace", "smelting");
            case BLASTING -> new Page("blasting", "blasting", "blast_furnace", "blasting");
            case SMOKING -> new Page("smoking", "smoking", "smoker", "smoking");
            case CAMPFIRE_COOKING -> new Page("campfire_cooking", "campfire", "campfire", "campfire_cooking");
            case STONECUTTING -> new Page("stonecutting", "stonecutting", "stonecutter", "stonecutting");
            case SMITHING -> new Page("smithing", "smithing", "smithing_table", "smithing");
            case BREWING -> new Page("brewing", "brewing", "brewing_stand", "brewing");
        };
    }

    private record Page(String id, String page, String icon, String langKey) {}
}
