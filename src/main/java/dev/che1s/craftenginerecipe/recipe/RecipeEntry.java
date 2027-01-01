package dev.che1s.craftenginerecipe.recipe;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.CerAddress;
import net.momirealms.craftengine.core.item.recipe.Recipe;
import net.momirealms.craftengine.core.util.Key;
import org.bukkit.entity.Player;
import java.util.List;
import java.util.function.BooleanSupplier;

/** 原生 CE 配方或来源插件提供的箱子展示；保留 CE 查询中的成员关系。 */
public record RecipeEntry(String source, Recipe nativeRecipe, DisplayRecipe display, BooleanSupplier active,
                          String stationOwner) {
    public RecipeEntry(String source, Recipe nativeRecipe, DisplayRecipe display, BooleanSupplier active) {
        this(source, nativeRecipe, display, active, display == null ? source
                : CerAddress.stationOwner(source.startsWith("api:") ? source.substring(4) : source,
                        display.workstation().id()));
    }

    public static RecipeEntry nativeEntry(Recipe recipe) {
        return new RecipeEntry("craftengine", recipe, null, () -> true);
    }

    public boolean canView(Player player) {
        return this.active.getAsBoolean() && (this.display == null || this.display.canView(player));
    }

    public String recipeAddress() {
        if (display == null) return CerAddress.recipe(source, nativeRecipe.id().toString()).toString();
        if (source.startsWith("api:")) {
            String owner = source.substring(4);
            String prefix = "cer_api:" + owner + "/";
            String localId = display.id().startsWith(prefix) ? display.id().substring(prefix.length()) : display.id();
            return CerAddress.recipe(owner, localId).toString();
        }
        return CerAddress.recipe(source, display.id()).toString();
    }

    public String stationAddress() {
        String id = display == null ? RecipeIndex.stationId(nativeRecipe.type()) : display.workstation().id();
        return CerAddress.station(stationOwner, id).toString();
    }

    public record Output(Key result, List<RecipeEntry> recipes) {
        public Output { recipes = List.copyOf(recipes); }
    }
}
