package dev.che1s.craftenginerecipe.platform.internal;

import dev.che1s.craftenginerecipe.platform.RecipeAccess;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.SmithingTrimRecipe;

import java.lang.reflect.Method;

/** 可选类型和字段均通过公开 API 缓存一次，避免访问第三方实现类的可见性限制。 */
public final class DefaultRecipeAccess implements RecipeAccess {
    private static final Class<?> TRANSMUTE = RuntimeApi.optionalClass(
            "org.bukkit.inventory.TransmuteRecipe", Recipe.class.getClassLoader());
    private static final Method TRANSMUTE_INPUT = RuntimeApi.optionalMethod(TRANSMUTE, "getInput");
    private static final Method TRANSMUTE_MATERIAL = RuntimeApi.optionalMethod(TRANSMUTE, "getMaterial");
    private static final Method TRIM_PATTERN = RuntimeApi.optionalMethod(SmithingTrimRecipe.class, "getTrimPattern");

    @Override
    public boolean isTransmute(Recipe recipe) {
        return TRANSMUTE != null && TRANSMUTE.isInstance(recipe);
    }

    @Override
    public RecipeChoice transmuteInput(Recipe recipe) {
        return this.isTransmute(recipe) && RuntimeApi.invoke(TRANSMUTE_INPUT, recipe) instanceof RecipeChoice input
                ? input : null;
    }

    @Override
    public RecipeChoice transmuteMaterial(Recipe recipe) {
        return this.isTransmute(recipe) && RuntimeApi.invoke(TRANSMUTE_MATERIAL, recipe) instanceof RecipeChoice material
                ? material : null;
    }

    @Override
    public NamespacedKey trimPattern(SmithingTrimRecipe recipe) {
        if (recipe == null) return null;
        Object pattern = RuntimeApi.invoke(TRIM_PATTERN, recipe);
        return pattern instanceof Keyed keyed ? keyed.getKey() : null;
    }
}
