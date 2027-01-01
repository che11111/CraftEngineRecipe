package dev.che1s.craftenginerecipe.integration.craftorithm;

import dev.che1s.craftenginerecipe.api.CerItemId;
import dev.che1s.craftenginerecipe.api.RecipeIngredient;
import dev.che1s.craftenginerecipe.api.RecipeItem;
import dev.che1s.craftenginerecipe.api.RecipeResult;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/** Resolves choices through the same item providers as the loaded Craftorithm recipes. */
final class CraftorithmItems {
    private static final String ROOT = "pers.yufiria.craftorithm.";
    private final Object manager;
    private final Method matchItemId;
    private final Method matchItem;
    private final Method itemId;
    private final Method bukkitChoice;
    private final Method stackedChoices;
    private final Method useAmount;

    CraftorithmItems(ClassLoader loader) {
        try {
            Class<?> managerType = loader.loadClass(ROOT + "item.ItemManager");
            Class<?> idType = loader.loadClass(ROOT + "item.NamespacedItemId");
            Class<?> stackType = loader.loadClass(ROOT + "item.NamespacedItemIdStack");
            Class<?> wrapper = loader.loadClass(ROOT + "recipe.ingredient.CustomRecipeChoice");
            Class<?> stacked = loader.loadClass(ROOT + "recipe.ingredient.ItemIdStackRecipeChoice");
            manager = managerType.getField("INSTANCE").get(null);
            matchItemId = managerType.getMethod("matchItemId", ItemStack.class, boolean.class);
            matchItem = managerType.getMethod("matchItem", idType);
            itemId = stackType.getMethod("itemId");
            bukkitChoice = wrapper.getMethod("bukkitChoice");
            stackedChoices = stacked.getMethod("itemIds");
            useAmount = stacked.getMethod("getUseAmount");
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Incompatible Craftorithm item API", error);
        }
    }

    RecipeIngredient ingredient(RecipeChoice choice, int slot, RecipeIngredient.Role role) {
        List<RecipeItem> choices = new ArrayList<>();
        int amount = 1;
        if (stackedChoices.getDeclaringClass().isInstance(choice)) {
            // getItemStack() can be a random candidate or a display-only item pack icon.
            amount = (int) read(useAmount, choice);
            for (Object id : (Collection<?>) read(stackedChoices, choice)) {
                choices.add(fromItemId(id));
            }
        } else {
            while (bukkitChoice.getDeclaringClass().isInstance(choice)) {
                choice = (RecipeChoice) read(bukkitChoice, choice);
            }
            if (choice instanceof RecipeChoice.MaterialChoice materials) {
                for (Material material : materials.getChoices()) {
                    if (material.isItem() && !material.isAir()) choices.add(RecipeItem.of(material.getKey().toString()));
                }
            } else if (choice instanceof RecipeChoice.ExactChoice exact) {
                for (ItemStack stack : exact.getChoices()) choices.add(item(stack));
            } else {
                throw new IllegalArgumentException("Unsupported Craftorithm ingredient " + choice);
            }
        }
        if (choices.isEmpty()) throw new IllegalArgumentException("Craftorithm ingredient has no item choices");
        // Tag and item pack membership can be supplied as an unordered set.
        var ordered = new TreeMap<String, RecipeItem>();
        for (RecipeItem candidate : choices) ordered.putIfAbsent(CerItemId.format(candidate), candidate);
        return new RecipeIngredient(List.copyOf(ordered.values()), amount, slot, role);
    }

    RecipeResult result(ItemStack stack, int slot) {
        return new RecipeResult(item(stack), stack.getAmount(), slot, null);
    }

    RecipeItem item(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getAmount() < 1) {
            throw new IllegalArgumentException("Craftorithm supplied an empty item");
        }
        String material = stack.getType().getKey().toString();
        if (!stack.hasItemMeta()) return RecipeItem.of(material);
        // matchItemIdOrCreate would persist unrecognized stacks to Craftorithm's items directory.
        Optional<?> match = (Optional<?>) read(matchItemId, manager, stack, true);
        if (match.isPresent()) return identified(read(itemId, match.get()).toString(), stack);
        RecipeItem vanilla = RecipeItem.stack("minecraft", material, stack);
        if (!vanilla.id().equals(material)) return vanilla;
        // Keep independent, unregistered exact stacks searchable even when their base material is identical.
        UUID digest = UUID.nameUUIDFromBytes(stack.asOne().serializeAsBytes());
        return RecipeItem.stack("craftorithm", "exact:" + digest, stack);
    }

    private RecipeItem fromItemId(Object id) {
        String key = id.toString();
        if (key.startsWith("minecraft:")) return RecipeItem.of(key);
        Optional<?> match = (Optional<?>) read(matchItem, manager, id);
        return identified(key, (ItemStack) match.orElse(null));
    }

    private RecipeItem identified(String key, ItemStack icon) {
        int split = key.indexOf(':');
        if (split <= 0) throw new IllegalArgumentException("Invalid Craftorithm item ID " + key);
        String namespace = key.substring(0, split);
        String path = key.substring(split + 1);
        String provider = namespace;
        String id = key;
        switch (namespace) {
            case "craft_engine" -> {
                provider = "craftengine";
                id = path;
            }
            case "items" -> provider = "craftorithm";
            case "custom_fishing" -> {
                provider = "customfishing";
                id = path.contains(":") ? path : "customfishing:" + path;
            }
        }
        return new RecipeItem(provider, id, icon, null, null);
    }

    private static Object read(Method method, Object receiver, Object... args) {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException error) {
            throw new IllegalStateException("Craftorithm " + method.getName() + " failed", error.getCause());
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot read Craftorithm " + method.getName(), error);
        }
    }
}
