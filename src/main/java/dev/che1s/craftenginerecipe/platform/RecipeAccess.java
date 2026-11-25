package dev.che1s.craftenginerecipe.platform;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.SmithingTrimRecipe;

/** 读取不同服务端版本中可选的配方类型与字段。 */
public interface RecipeAccess {
    boolean isTransmute(Recipe recipe);

    RecipeChoice transmuteInput(Recipe recipe);

    RecipeChoice transmuteMaterial(Recipe recipe);

    NamespacedKey trimPattern(SmithingTrimRecipe recipe);
}
