package dev.che1s.craftenginerecipe.integration.craftorithm;

import dev.che1s.craftenginerecipe.api.DisplayRecipe;
import dev.che1s.craftenginerecipe.api.extension.RecipeSource;
import dev.che1s.craftenginerecipe.api.extension.SourceContext;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Recipe;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

final class CraftorithmSource implements RecipeSource {
    private final SourceContext context;
    private final Object recipeApi;
    private final Object manager;
    private final Method getRecipes;
    private final Method disabledKeys;
    private final Method reloadCompletion;
    private final CraftorithmRecipeMapper mapper;

    CraftorithmSource(SourceContext context) throws ReflectiveOperationException {
        this.context = context;
        // CER and Craftorithm have separate plugin class loaders. Only Bukkit types cross the boundary.
        ClassLoader loader = context.sourcePlugin().getClass().getClassLoader();
        Class<?> apiType = loader.loadClass("pers.yufiria.craftorithm.api.RecipeApi");
        recipeApi = apiType.getField("INSTANCE").get(null);
        getRecipes = apiType.getMethod("getCraftorithmRecipes");
        Class<?> managerType = loader.loadClass("pers.yufiria.craftorithm.recipe.RecipeManager");
        manager = managerType.getField("INSTANCE").get(null);
        disabledKeys = managerType.getMethod("disableRecipeKeys");
        reloadCompletion = managerType.getMethod("getReloadCompletion");
        mapper = new CraftorithmRecipeMapper(context, new CraftorithmItems(loader));
    }

    @Override public String id() { return CraftorithmProvider.ID; }
    @Override public long revision() { return context.translationRevision(); }

    @Override
    public boolean ready() {
        return context.sourcePlugin().isEnabled() && complete(currentReload());
    }

    private CompletableFuture<?> currentReload() {
        try {
            return (CompletableFuture<?>) reloadCompletion.invoke(manager);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot read Craftorithm reload state", ex);
        }
    }

    private static boolean complete(CompletableFuture<?> reload) {
        return reload != null && reload.isDone() && !reload.isCompletedExceptionally();
    }

    @Override
    public List<DisplayRecipe> capture() {
        CompletableFuture<?> reload = currentReload();
        if (!complete(reload)) throw new IllegalStateException("Craftorithm is still loading recipes");
        try {
            Map<?, ?> recipes = (Map<?, ?>) getRecipes.invoke(recipeApi);
            Set<?> disabled = Set.copyOf((Set<?>) disabledKeys.invoke(manager));
            List<DisplayRecipe> pages = new ArrayList<>();
            for (var entry : recipes.entrySet()) {
                NamespacedKey key = (NamespacedKey) entry.getKey();
                if (disabled.contains(key)) continue;
                Recipe recipe = (Recipe) entry.getValue();
                try {
                    DisplayRecipe page = mapper.map(key, recipe);
                    if (page != null) pages.add(page);
                    else context.logger().warning("Skipping unsupported Craftorithm recipe " + key
                            + " (" + recipe.getClass().getName() + ")");
                } catch (IllegalArgumentException ex) {
                    context.logger().warning("Skipping Craftorithm recipe " + key + ": " + ex.getMessage());
                }
            }
            if (reload != currentReload()) {
                throw new IllegalStateException("Craftorithm started another reload during export");
            }
            pages.sort(Comparator.comparing(DisplayRecipe::id));
            return List.copyOf(pages);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot read the Craftorithm recipe registry", ex);
        }
    }
}
